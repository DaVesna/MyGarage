package it.davide.mygarage.core.backup

import it.davide.mygarage.core.database.Attachment
import it.davide.mygarage.core.database.ComponentPeriod
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.InterventionType
import it.davide.mygarage.core.database.MaintenanceEvent
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.database.VehicleComponent
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.ThemeMode
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.parseOffsets
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Errore di importazione: dice cosa non va, in quale file e riga. */
sealed class BackupError(val file: String? = null, val line: Int? = null) {
    data object NotABackup : BackupError()
    data class UnsupportedVersion(val version: String) : BackupError()
    data class MissingFile(val name: String) : BackupError(name)
    data class MissingColumn(val name: String, val column: String) : BackupError(name, 1)
    data class BadValue(val name: String, val row: Int, val column: String, val value: String) : BackupError(name, row)
    data class BadReference(val name: String, val row: Int, val column: String, val value: String) : BackupError(name, row)
    data class DuplicateId(val name: String, val row: Int, val value: String) : BackupError(name, row)
    data class MissingAttachment(val name: String, val row: Int, val value: String) : BackupError(name, row)
    data object Unreadable : BackupError()
}

class BackupException(val error: BackupError) : Exception(error.toString())

/** Tipo di intervento nel CSV: la chiave stabile del catalogo, oppure l'id di un tipo personalizzato. */
data class TypeRef(val key: String?, val customId: Long?)

data class ItemRow(val item: EventItem, val type: TypeRef)

data class ReminderRow(val reminder: Reminder, val type: TypeRef?)

/** Tutti i dati dell'app, indipendenti dagli id dei tipi del catalogo. */
data class BackupData(
    val vehicles: List<Vehicle> = emptyList(),
    val readings: List<OdometerReading> = emptyList(),
    val customTypes: List<InterventionType> = emptyList(),
    val events: List<MaintenanceEvent> = emptyList(),
    val items: List<ItemRow> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val components: List<VehicleComponent> = emptyList(),
    val periods: List<ComponentPeriod> = emptyList(),
    val reminders: List<ReminderRow> = emptyList(),
    val refuels: List<Refuel> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val exportedAt: Instant? = null,
)

/** Nomi leggibili per le colonne di comodo, che l'import ignora. */
class ExportNames(
    private val vehicles: Map<Long, String>,
    private val types: (TypeRef) -> String,
    private val km: Map<Long, Int>,
    private val eventDates: Map<Long, LocalDate>,
    private val eventVehicles: Map<Long, Long>,
) {
    fun vehicle(id: Long): String = vehicles[id].orEmpty()
    fun type(ref: TypeRef?): String = ref?.let(types).orEmpty()
    fun km(readingId: Long?): String = readingId?.let { km[it] }?.toString().orEmpty()
    fun eventDate(id: Long): String = eventDates[id]?.toString().orEmpty()
    fun eventVehicle(id: Long): String = eventVehicles[id]?.let { vehicle(it) }.orEmpty()
}

/** Riga di un CSV con la lettura tipizzata dei campi. */
class CsvRow(val file: String, val line: Int, private val values: Map<String, String>) {
    private fun bad(column: String): Nothing =
        throw BackupException(BackupError.BadValue(file, line, column, values[column].orEmpty()))

    fun text(column: String): String? = values[column]?.takeIf { it.isNotEmpty() }

    fun required(column: String): String = text(column) ?: bad(column)

    private inline fun <T : Any> parse(column: String, convert: (String) -> T?): T? {
        val raw = text(column)?.trim() ?: return null
        return runCatching { convert(raw) }.getOrNull() ?: bad(column)
    }

    fun long(column: String): Long? = parse(column) { it.toLongOrNull() }

    fun requiredLong(column: String): Long = long(column) ?: bad(column)

    fun int(column: String): Int? = parse(column) { it.toIntOrNull() }

    fun requiredInt(column: String): Int = int(column) ?: bad(column)

    /** AAAA-MM-GG; si accetta anche GG/MM/AAAA, perché Excel può riscriverla così. */
    fun date(column: String): LocalDate? = parse(column) { raw ->
        val parts = raw.split('/')
        if (parts.size == 3) LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt()) else LocalDate.parse(raw)
    }

    fun requiredDate(column: String): LocalDate = date(column) ?: bad(column)

    fun instant(column: String): Instant? = parse(column) { Instant.parse(it) }

    fun requiredInstant(column: String): Instant = instant(column) ?: bad(column)

    fun bool(column: String): Boolean = when (required(column).trim().lowercase()) {
        "sì", "si" -> true
        "no" -> false
        else -> bad(column)
    }

    /** Numero con la virgola, riportato all'intero nella scala indicata (2 = centesimi, 3 = millesimi). */
    fun scaled(column: String, decimals: Int): Long? = parse(column) { raw ->
        raw.replace(".", "").replace(',', '.').toBigDecimal()
            .setScale(decimals, RoundingMode.HALF_UP).movePointRight(decimals).longValueExact()
    }

    fun requiredScaled(column: String, decimals: Int): Long = scaled(column, decimals) ?: bad(column)

    fun <E : Enum<E>> enum(column: String, values: List<E>): E? = parse(column) { raw -> values.firstOrNull { it.name == raw } }

    fun <E : Enum<E>> requiredEnum(column: String, values: List<E>): E = enum(column, values) ?: bad(column)
}

/** Colonna di una tabella. Quelle di comodo si scrivono ma non si leggono. */
class Column<T>(val name: String, val readable: Boolean = false, val value: (T, ExportNames) -> String)

class Table<T>(val file: String, val columns: List<Column<T>>, val read: (CsvRow) -> T) {
    fun write(rows: List<T>, names: ExportNames): String =
        Csv.write(listOf(columns.map { it.name }) + rows.map { row -> columns.map { it.value(row, names) } })

    fun parse(text: String): List<Pair<CsvRow, T>> = rows(text).map { it to read(it) }

    private fun rows(text: String): List<CsvRow> {
        val records = Csv.parse(text)
        val header = records.firstOrNull()?.fields?.map { it.trim().lowercase() } ?: emptyList()
        columns.filter { !it.readable }.forEach { c ->
            if (c.name !in header) throw BackupException(BackupError.MissingColumn(file, c.name))
        }
        return records.drop(1).map { r ->
            CsvRow(file, r.line, header.mapIndexed { i, name -> name to r.fields.getOrElse(i) { "" } }.toMap())
        }
    }
}

/** Definizione di tutti i file del backup: un solo posto per scrittura e lettura. */
object BackupFormat {
    const val VERSION = "1"
    const val INFO = "info.csv"
    const val SETTINGS = "impostazioni.csv"
    const val ATTACHMENTS_DIR = "allegati/"

    private fun decimal(value: Long?, decimals: Int, min: Int = decimals): String {
        if (value == null) return ""
        var bd = BigDecimal.valueOf(value, decimals).stripTrailingZeros()
        if (bd.scale() < min) bd = bd.setScale(min)
        return bd.toPlainString().replace('.', ',')
    }

    private fun money(cents: Long?) = decimal(cents, 2)

    private fun bool(value: Boolean) = if (value) "sì" else "no"

    private fun Any?.text(): String = this?.toString().orEmpty()

    private class Columns<T> {
        val list = mutableListOf<Column<T>>()

        fun col(name: String, value: (T) -> Any?) {
            list += Column(name) { row, _ -> value(row).let { if (it is Boolean) bool(it) else it.text() } }
        }

        /** Colonna di comodo, solo da leggere in Excel. */
        fun extra(name: String, value: ExportNames.(T) -> String) {
            list += Column(name, readable = true) { row, names -> names.value(row) }
        }
    }

    private fun <T> table(file: String, define: Columns<T>.() -> Unit, read: (CsvRow) -> T): Table<T> =
        Table(file, Columns<T>().apply(define).list, read)

    val vehicles = table<Vehicle>(
        "veicoli.csv",
        {
            col("id") { it.id }
            col("nome") { it.name }
            col("tipo") { it.type }
            col("marca") { it.brand }
            col("modello") { it.model }
            col("versione") { it.version }
            col("anno") { it.year }
            col("targa") { it.plate }
            col("telaio") { it.vin }
            col("alimentazione") { it.fuelType }
            col("cilindrata") { it.displacementCc }
            col("prima_immatricolazione") { it.firstRegistrationDate }
            col("data_acquisto") { it.purchaseDate }
            col("km_acquisto") { it.purchaseKm }
            col("illustrazione") { it.illustrationId }
            col("colore_carrozzeria") { it.bodyColor }
            col("colore_etichetta") { it.labelColor }
            col("note") { it.notes }
            col("archiviato") { it.archived }
            col("archiviato_il") { it.archivedAt }
            col("richiesta_km") { it.askKmEnabled }
            col("creato_il") { it.createdAt }
            col("modificato_il") { it.updatedAt }
        },
    ) { r ->
        Vehicle(
            id = r.requiredLong("id"), name = r.required("nome"), type = r.requiredEnum("tipo", enumEntries()),
            brand = r.text("marca"), model = r.text("modello"), version = r.text("versione"), year = r.int("anno"),
            plate = r.text("targa"), vin = r.text("telaio"), fuelType = r.enum("alimentazione", enumEntries()),
            displacementCc = r.int("cilindrata"), firstRegistrationDate = r.date("prima_immatricolazione"),
            purchaseDate = r.date("data_acquisto"), purchaseKm = r.int("km_acquisto"),
            illustrationId = r.required("illustrazione"), bodyColor = r.required("colore_carrozzeria"),
            labelColor = r.required("colore_etichetta"), notes = r.text("note"), archived = r.bool("archiviato"),
            archivedAt = r.instant("archiviato_il"), askKmEnabled = r.bool("richiesta_km"),
            createdAt = r.requiredInstant("creato_il"), updatedAt = r.requiredInstant("modificato_il"),
        )
    }

    val readings = table<OdometerReading>(
        "letture_km.csv",
        {
            col("id") { it.id }
            col("veicolo_id") { it.vehicleId }
            extra("veicolo_nome") { vehicle(it.vehicleId) }
            col("data") { it.date }
            col("km") { it.km }
            col("origine") { it.source }
            col("nota") { it.note }
        },
    ) { r ->
        OdometerReading(
            r.requiredLong("id"), r.requiredLong("veicolo_id"), r.requiredDate("data"), r.requiredInt("km"),
            r.requiredEnum("origine", enumEntries()), r.text("nota"),
        )
    }

    val customTypes = table<InterventionType>(
        "tipi_intervento_personalizzati.csv",
        {
            col("id") { it.id }
            col("nome") { it.customName }
            col("categoria") { it.categoryCode }
            col("mezzi") { it.vehicleTypes }
            col("componente") { it.componentKind }
            col("posizione") { it.componentSlot }
            col("nascosto") { it.hidden }
        },
    ) { r ->
        InterventionType(
            id = r.requiredLong("id"), customName = r.required("nome"),
            categoryCode = r.requiredEnum("categoria", enumEntries()), vehicleTypes = r.required("mezzi"),
            componentKind = r.enum("componente", enumEntries()), componentSlot = r.enum("posizione", enumEntries()),
            hidden = r.bool("nascosto"),
        )
    }

    val events = table<MaintenanceEvent>(
        "interventi.csv",
        {
            col("id") { it.id }
            col("veicolo_id") { it.vehicleId }
            extra("veicolo_nome") { vehicle(it.vehicleId) }
            col("data") { it.date }
            col("lettura_id") { it.odometerReadingId }
            extra("km") { km(it.odometerReadingId) }
            col("titolo") { it.title }
            col("costo_totale") { money(it.totalCostCents) }
            col("esecuzione") { it.execution }
            col("officina") { it.workshopName }
            col("note") { it.notes }
            col("creato_il") { it.createdAt }
            col("modificato_il") { it.updatedAt }
        },
    ) { r ->
        MaintenanceEvent(
            id = r.requiredLong("id"), vehicleId = r.requiredLong("veicolo_id"), date = r.requiredDate("data"),
            odometerReadingId = r.long("lettura_id"), title = r.text("titolo"), totalCostCents = r.scaled("costo_totale", 2),
            execution = r.enum("esecuzione", enumEntries()), workshopName = r.text("officina"), notes = r.text("note"),
            createdAt = r.requiredInstant("creato_il"), updatedAt = r.requiredInstant("modificato_il"),
        )
    }

    val items = table<ItemRow>(
        "voci_intervento.csv",
        {
            col("id") { it.item.id }
            col("intervento_id") { it.item.eventId }
            extra("intervento_data") { eventDate(it.item.eventId) }
            extra("veicolo_nome") { eventVehicle(it.item.eventId) }
            col("tipo_intervento_chiave") { it.type.key }
            col("tipo_intervento_personalizzato_id") { it.type.customId }
            extra("tipo_intervento_nome") { type(it.type) }
            col("costo") { money(it.item.costCents) }
            col("ricambio_marca") { it.item.partBrand }
            col("ricambio_modello") { it.item.partModel }
            col("ricambio_specifica") { it.item.partSpec }
            col("quantita") { decimal(it.item.quantity, 3, 0) }
            col("unita") { it.item.quantityUnit }
            col("note") { it.item.notes }
            col("ordine") { it.item.sort }
        },
    ) { r ->
        ItemRow(
            EventItem(
                id = r.requiredLong("id"), eventId = r.requiredLong("intervento_id"), interventionTypeId = 0,
                costCents = r.scaled("costo", 2), partBrand = r.text("ricambio_marca"), partModel = r.text("ricambio_modello"),
                partSpec = r.text("ricambio_specifica"), quantity = r.scaled("quantita", 3), quantityUnit = r.text("unita"),
                notes = r.text("note"), sort = r.requiredInt("ordine"),
            ),
            typeRef(r) ?: throw BackupException(
                BackupError.BadValue(r.file, r.line, "tipo_intervento_chiave", ""),
            ),
        )
    }

    private fun typeRef(r: CsvRow): TypeRef? {
        val key = r.text("tipo_intervento_chiave")
        val custom = r.long("tipo_intervento_personalizzato_id")
        return if (key == null && custom == null) null else TypeRef(key, custom)
    }

    val attachments = table<Attachment>(
        "allegati.csv",
        {
            col("id") { it.id }
            col("intervento_id") { it.eventId }
            col("file") { it.fileName }
            col("nome_originale") { it.originalName }
            col("tipo_mime") { it.mimeType }
            col("dimensione_byte") { it.sizeBytes }
            col("creato_il") { it.createdAt }
        },
    ) { r ->
        Attachment(
            r.requiredLong("id"), r.requiredLong("intervento_id"), r.required("file"), r.required("nome_originale"),
            r.required("tipo_mime"), r.requiredLong("dimensione_byte"), r.requiredInstant("creato_il"),
        )
    }

    val components = table<VehicleComponent>(
        "componenti.csv",
        {
            col("id") { it.id }
            col("veicolo_id") { it.vehicleId }
            extra("veicolo_nome") { vehicle(it.vehicleId) }
            col("tipo") { it.kind }
            col("posizione") { it.slot }
            col("stagione") { it.season }
            col("marca") { it.brand }
            col("modello") { it.model }
            col("specifica") { it.spec }
            col("info_produzione") { it.productionInfo }
            col("stato") { it.status }
            col("note") { it.notes }
            col("creato_da_voce_id") { it.createdByItemId }
            col("chiuso_da_voce_id") { it.closedByItemId }
        },
    ) { r ->
        VehicleComponent(
            id = r.requiredLong("id"), vehicleId = r.requiredLong("veicolo_id"), kind = r.requiredEnum("tipo", enumEntries()),
            slot = r.requiredEnum("posizione", enumEntries()), season = r.enum("stagione", enumEntries()),
            brand = r.text("marca"), model = r.text("modello"), spec = r.text("specifica"),
            productionInfo = r.text("info_produzione"), status = r.requiredEnum("stato", enumEntries()),
            notes = r.text("note"), createdByItemId = r.long("creato_da_voce_id"), closedByItemId = r.long("chiuso_da_voce_id"),
        )
    }

    val periods = table<ComponentPeriod>(
        "periodi_montaggio.csv",
        {
            col("id") { it.id }
            col("componente_id") { it.componentId }
            col("inizio_data") { it.startDate }
            col("inizio_km") { it.startKm }
            col("inizio_voce_id") { it.startItemId }
            col("fine_data") { it.endDate }
            col("fine_km") { it.endKm }
            col("fine_voce_id") { it.endItemId }
        },
    ) { r ->
        ComponentPeriod(
            r.requiredLong("id"), r.requiredLong("componente_id"), r.date("inizio_data"), r.int("inizio_km"),
            r.long("inizio_voce_id"), r.date("fine_data"), r.int("fine_km"), r.long("fine_voce_id"),
        )
    }

    val reminders = table<ReminderRow>(
        "scadenze.csv",
        {
            col("id") { it.reminder.id }
            col("veicolo_id") { it.reminder.vehicleId }
            extra("veicolo_nome") { vehicle(it.reminder.vehicleId) }
            col("serie_id") { it.reminder.seriesId }
            col("modello") { it.reminder.template }
            col("titolo") { it.reminder.title }
            col("tipo_intervento_chiave") { it.type?.key }
            col("tipo_intervento_personalizzato_id") { it.type?.customId }
            extra("tipo_intervento_nome") { type(it.type) }
            col("tipo") { it.reminder.kind }
            col("data_scadenza") { it.reminder.dueDate }
            col("km_scadenza") { it.reminder.dueKm }
            col("intervallo_mesi") { it.reminder.intervalMonths }
            col("intervallo_km") { it.reminder.intervalKm }
            col("ricorrenza") { it.reminder.recurrenceBase }
            col("preavvisi") { it.reminder.notifyOffsets }
            col("ripetizione") { it.reminder.repeatAfterDue }
            col("stato") { it.reminder.status }
            col("completata_il") { it.reminder.completedDate }
            col("completata_km") { it.reminder.completedKm }
            col("completata_intervento_id") { it.reminder.completedEventId }
            col("rinviata_al") { it.reminder.snoozedUntil }
            col("note") { it.reminder.notes }
            col("creato_il") { it.reminder.createdAt }
            col("modificato_il") { it.reminder.updatedAt }
        },
    ) { r ->
        ReminderRow(
            Reminder(
                id = r.requiredLong("id"), vehicleId = r.requiredLong("veicolo_id"), seriesId = r.requiredLong("serie_id"),
                template = r.requiredEnum("modello", enumEntries()), title = r.required("titolo"),
                kind = r.requiredEnum("tipo", enumEntries()), dueDate = r.date("data_scadenza"), dueKm = r.int("km_scadenza"),
                intervalMonths = r.int("intervallo_mesi"), intervalKm = r.int("intervallo_km"),
                recurrenceBase = r.requiredEnum("ricorrenza", enumEntries()), notifyOffsets = r.text("preavvisi").orEmpty(),
                repeatAfterDue = r.bool("ripetizione"), status = r.requiredEnum("stato", enumEntries()),
                completedDate = r.date("completata_il"), completedKm = r.int("completata_km"),
                completedEventId = r.long("completata_intervento_id"), snoozedUntil = r.date("rinviata_al"),
                notes = r.text("note"), createdAt = r.requiredInstant("creato_il"),
                updatedAt = r.requiredInstant("modificato_il"),
            ),
            typeRef(r),
        )
    }

    val refuels = table<Refuel>(
        "rifornimenti.csv",
        {
            col("id") { it.id }
            col("veicolo_id") { it.vehicleId }
            extra("veicolo_nome") { vehicle(it.vehicleId) }
            col("data") { it.date }
            col("lettura_id") { it.odometerReadingId }
            extra("km") { km(it.odometerReadingId) }
            col("carburante") { it.fuel }
            col("quantita") { decimal(it.quantityMilli, 3, 0) }
            col("unita") { it.unit }
            col("prezzo_unitario") { decimal(it.unitPriceMilli, 3) }
            col("totale") { money(it.totalCents) }
            col("pieno") { it.isFull }
            col("precedente_non_registrato") { it.missedPrevious }
            col("distributore") { it.station }
            col("note") { it.notes }
        },
    ) { r ->
        Refuel(
            id = r.requiredLong("id"), vehicleId = r.requiredLong("veicolo_id"), date = r.requiredDate("data"),
            odometerReadingId = r.long("lettura_id"), fuel = r.requiredEnum("carburante", enumEntries()),
            quantityMilli = r.requiredScaled("quantita", 3), unit = r.requiredEnum("unita", enumEntries()),
            unitPriceMilli = r.requiredScaled("prezzo_unitario", 3), totalCents = r.requiredScaled("totale", 2),
            isFull = r.bool("pieno"), missedPrevious = r.bool("precedente_non_registrato"), station = r.text("distributore"),
            notes = r.text("note"),
        )
    }

    /** Coppie chiave/valore: info e impostazioni. */
    val keyValue = { file: String ->
        table<Pair<String, String>>(
            file,
            {
                col("chiave") { it.first }
                col("valore") { it.second }
            },
        ) { r -> r.required("chiave") to r.text("valore").orEmpty() }
    }

    fun settingsRows(s: AppSettings): List<Pair<String, String>> = listOf(
        "tema" to s.theme.name,
        "stile" to s.style.name,
        "orario_notifiche" to s.notificationTime.toString(),
        "preavvisi_predefiniti" to s.defaultOffsets.joinToString(","),
        "ripetizione_dopo_scadenza" to bool(s.repeatAfterDue),
        "soglia_km" to s.nearKmThreshold.toString(),
        "unita_consumi" to s.consumptionUnit.name,
        "richiesta_km" to bool(s.askKmEnabled),
        "richiesta_km_giorni" to s.askKmDays.toString(),
    )

    /** Le chiavi sconosciute o mancanti lasciano il valore predefinito: le impostazioni non bloccano un import. */
    fun readSettings(rows: List<Pair<String, String>>): AppSettings {
        val map = rows.toMap()
        val d = AppSettings()
        return AppSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == map["tema"] } ?: d.theme,
            style = AppStyle.entries.firstOrNull { it.name == map["stile"] } ?: d.style,
            notificationTime = map["orario_notifiche"]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                ?: d.notificationTime,
            defaultOffsets = map["preavvisi_predefiniti"]?.let(::parseOffsets) ?: d.defaultOffsets,
            repeatAfterDue = map["ripetizione_dopo_scadenza"]?.let { it != "no" } ?: d.repeatAfterDue,
            nearKmThreshold = map["soglia_km"]?.toIntOrNull() ?: d.nearKmThreshold,
            consumptionUnit = ConsumptionUnit.entries.firstOrNull { it.name == map["unita_consumi"] } ?: d.consumptionUnit,
            askKmEnabled = map["richiesta_km"]?.let { it != "no" } ?: d.askKmEnabled,
            askKmDays = map["richiesta_km_giorni"]?.toIntOrNull() ?: d.askKmDays,
        )
    }

    private inline fun <reified E : Enum<E>> enumEntries(): List<E> = enumValues<E>().toList()
}
