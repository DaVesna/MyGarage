package it.davide.mygarage.core.backup

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.BuildConfig
import it.davide.mygarage.core.data.AttachmentStorage
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.nowMillis
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.database.NotificationLog
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.core.settings.parseOffsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Backup già letto e controllato, in attesa di conferma. Gli allegati sono in una cartella temporanea. */
class PreparedImport(val data: BackupData, val attachmentsDir: File)

data class SafetyBackup(val file: File, val createdAt: Instant)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MyGarageDatabase,
    private val catalog: CatalogRepository,
    private val storage: AttachmentStorage,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    private val safetyDir: File get() = File(context.filesDir, "backups").apply { mkdirs() }
    private val workDir: File get() = File(context.cacheDir, "import")

    fun suggestedFileName(): String = "MyGarage_backup_${LocalDateTime.now(clock).format(FILE_STAMP)}.zip"

    // --- Export ---

    /** Esporta su uno stream scelto dall'utente e ricorda la data. */
    suspend fun exportTo(output: OutputStream) = withContext(Dispatchers.IO) {
        val now = clock.nowMillis()
        writeZip(snapshot(), output, now)
        settings.update { it.copy(lastExportAt = now) }
    }

    /** Legge tutto in una transazione, così i file sono coerenti tra loro. */
    suspend fun snapshot(): BackupData {
        catalog.ensureSeeded()
        val s = settings.current()
        return db.withTransaction {
            val types = db.interventionTypeDao().all().associateBy { it.id }
            fun ref(id: Long): TypeRef = types.getValue(id).let { t ->
                if (t.catalogKey != null) TypeRef(t.catalogKey, null) else TypeRef(null, t.id)
            }
            BackupData(
                vehicles = db.vehicleDao().all(),
                readings = db.odometerDao().all(),
                customTypes = types.values.filter { it.catalogKey == null },
                events = db.eventDao().allEvents(),
                items = db.eventDao().allItems().map { ItemRow(it.copy(interventionTypeId = 0), ref(it.interventionTypeId)) },
                // Un allegato senza file renderebbe il backup non importabile.
                attachments = db.eventDao().allAttachments().filter { storage.file(it.fileName).exists() },
                components = db.componentDao().all(),
                periods = db.componentDao().allPeriods(),
                reminders = db.reminderDao().all().map { r ->
                    ReminderRow(r.copy(interventionTypeId = null), r.interventionTypeId?.let(::ref))
                },
                refuels = db.refuelDao().all(),
                settings = s,
            )
        }
    }

    private suspend fun writeZip(data: BackupData, output: OutputStream, now: Instant) {
        val typeNames = mutableMapOf<TypeRef, String>()
        (data.items.map { it.type } + data.reminders.mapNotNull { it.type }).distinct().forEach { ref ->
            val type = ref.key?.let { catalog.byKey(it) } ?: ref.customId?.let { catalog.get(it) }
            typeNames[ref] = type?.name.orEmpty()
        }
        val names = ExportNames(
            vehicles = data.vehicles.associate { it.id to it.name },
            types = { typeNames[it].orEmpty() },
            km = data.readings.associate { it.id to it.km },
            eventDates = data.events.associate { it.id to it.date },
            eventVehicles = data.events.associate { it.id to it.vehicleId },
        )
        fun <T> Table<T>.rendered(rows: List<T>) = Triple(file, rows.size, write(rows, names))
        val tables = listOf(
            BackupFormat.vehicles.rendered(data.vehicles),
            BackupFormat.readings.rendered(data.readings),
            BackupFormat.events.rendered(data.events),
            BackupFormat.items.rendered(data.items),
            BackupFormat.customTypes.rendered(data.customTypes),
            BackupFormat.components.rendered(data.components),
            BackupFormat.periods.rendered(data.periods),
            BackupFormat.reminders.rendered(data.reminders),
            BackupFormat.refuels.rendered(data.refuels),
            BackupFormat.attachments.rendered(data.attachments),
            BackupFormat.keyValue(BackupFormat.SETTINGS).rendered(BackupFormat.settingsRows(data.settings)),
        )
        val info = listOf(
            "formato_versione" to BackupFormat.VERSION,
            "versione_app" to BuildConfig.VERSION_NAME,
            "data_export" to now.toString(),
        ) + tables.map { (file, count, _) -> file to count.toString() }

        ZipOutputStream(output.buffered()).use { zip ->
            fun entry(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry(BackupFormat.INFO, BackupFormat.keyValue(BackupFormat.INFO).write(info, names))
            tables.forEach { (file, _, text) -> entry(file, text) }
            data.attachments.distinctBy { it.fileName }.forEach { a ->
                zip.putNextEntry(ZipEntry(BackupFormat.ATTACHMENTS_DIR + a.fileName))
                storage.file(a.fileName).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    // --- Import ---

    /** Legge e controlla il backup senza toccare i dati. Lancia [BackupException] se qualcosa non va. */
    suspend fun prepare(input: InputStream): PreparedImport = withContext(Dispatchers.IO) {
        val dir = workDir.apply {
            deleteRecursively()
            mkdirs()
        }
        val texts = mutableMapOf<String, String>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    if (!entry.isDirectory) {
                        if (name.startsWith(BackupFormat.ATTACHMENTS_DIR)) {
                            val file = name.removePrefix(BackupFormat.ATTACHMENTS_DIR)
                            // Solo nomi semplici: un percorso potrebbe scrivere fuori dalla cartella.
                            if (isSafeName(file)) File(dir, file).outputStream().use { zip.copyTo(it) }
                        } else if ('/' !in name) {
                            texts[name] = zip.readBytes().toString(Charsets.UTF_8)
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (_: Exception) {
            throw BackupException(BackupError.Unreadable)
        }
        catalog.ensureSeeded()
        val keys = db.interventionTypeDao().all().mapNotNull { it.catalogKey }.toSet()
        PreparedImport(BackupReader.read(texts, keys) { isSafeName(it) && File(dir, it).exists() }, dir)
    }

    private fun isSafeName(name: String) = name.isNotEmpty() && name != "." && name != ".." && name.none { it in "/\\:" }

    /** Sostituisce tutti i dati. Prima salva quelli attuali; se la transazione fallisce non cambia nulla. */
    suspend fun apply(prepared: PreparedImport) = withContext(Dispatchers.IO) {
        createSafetyBackup()
        val names = prepared.data.attachments.map { it.fileName }.distinct()
        // I file nuovi si copiano prima: se lo spazio non basta ci si ferma con i dati ancora intatti.
        val (present, missing) = names.partition { storage.file(it).exists() }
        missing.forEach { File(prepared.attachmentsDir, it).copyTo(storage.file(it), overwrite = true) }
        replaceAll(prepared.data)
        present.forEach { File(prepared.attachmentsDir, it).copyTo(storage.file(it), overwrite = true) }
        val inUse = names.toSet()
        storage.dir.listFiles().orEmpty().filter { it.name !in inUse }.forEach { it.delete() }
        prepared.attachmentsDir.deleteRecursively()
        settings.update { old -> mergeSettings(old, prepared.data) }
    }

    private fun mergeSettings(old: AppSettings, data: BackupData): AppSettings = data.settings.copy(
        onboardingDone = old.onboardingDone,
        lastExportAt = data.exportedAt ?: old.lastExportAt,
        backupBannerHiddenUntil = null,
    )

    private suspend fun replaceAll(data: BackupData) = db.withTransaction {
        db.wipeDao().vehicles()
        db.wipeDao().notificationLog()
        db.wipeDao().customTypes()
        val dao = db.backupDao()

        val catalogIds = db.interventionTypeDao().all().mapNotNull { t -> t.catalogKey?.let { it to t.id } }.toMap()
        val usedIds = catalogIds.values.toSet()
        // L'id di un tipo personalizzato si conserva, a meno che nel nuovo catalogo sia già preso.
        val customIds = data.customTypes.associate { t ->
            val row = if (t.id in usedIds) t.copy(id = 0) else t
            t.id to db.interventionTypeDao().insert(row)
        }
        fun id(ref: TypeRef): Long = ref.key?.let { catalogIds.getValue(it) } ?: customIds.getValue(ref.customId!!)

        dao.vehicles(data.vehicles)
        dao.readings(data.readings)
        dao.events(data.events)
        dao.items(data.items.map { it.item.copy(interventionTypeId = id(it.type)) })
        dao.attachments(data.attachments)
        dao.components(data.components)
        dao.periods(data.periods)
        dao.reminders(data.reminders.map { r -> r.reminder.copy(interventionTypeId = r.type?.let(::id)) })
        dao.refuels(data.refuels)
        db.interventionTypeDao().refreshUsage()
        db.notificationLogDao().insertAll(pastNotices(data))
    }

    /** Il registro non si esporta: i preavvisi dei giorni passati si danno per già mandati. */
    private fun pastNotices(data: BackupData): List<NotificationLog> {
        val today = clock.instant().atZone(clock.zone).toLocalDate()
        return data.reminders.map { it.reminder }
            .filter { it.status == ReminderStatus.ATTIVA && it.dueDate != null }
            .flatMap { r ->
                parseOffsets(r.notifyOffsets)
                    .filter { r.dueDate!!.minusDays(it.toLong()) < today }
                    .map { NotificationLog(0, r.id, null, "pre:$it:${r.dueDate}", today) }
            }
    }

    // --- Backup di sicurezza ---

    suspend fun createSafetyBackup(): File = withContext(Dispatchers.IO) {
        val now = clock.nowMillis()
        val file = File(safetyDir, "sicurezza_${LocalDateTime.now(clock).format(SAFETY_STAMP)}.zip")
        file.outputStream().use { writeZip(snapshot(), it, now) }
        safetyBackups().drop(KEEP).forEach { it.file.delete() }
        file
    }

    /** Dal più recente. */
    fun safetyBackups(): List<SafetyBackup> = safetyDir.listFiles().orEmpty()
        .filter { it.extension == "zip" }
        .sortedByDescending { it.name }
        .map { SafetyBackup(it, Instant.ofEpochMilli(it.lastModified())) }

    private companion object {
        const val KEEP = 3
        val FILE_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")
        val SAFETY_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss_SSS")
    }
}

/** Lettura e controllo dei CSV, senza dipendenze da Android. */
object BackupReader {
    fun read(texts: Map<String, String>, catalogKeys: Set<String>, attachmentExists: (String) -> Boolean): BackupData {
        val info = texts[BackupFormat.INFO]?.let { text ->
            BackupFormat.keyValue(BackupFormat.INFO).parse(text).associate { it.second }
        } ?: throw BackupException(BackupError.NotABackup)
        val version = info["formato_versione"].orEmpty()
        if (version != BackupFormat.VERSION) throw BackupException(BackupError.UnsupportedVersion(version))

        fun <T> load(table: Table<T>): List<Pair<CsvRow, T>> =
            table.parse(texts[table.file] ?: throw BackupException(BackupError.MissingFile(table.file)))

        val vehicles = load(BackupFormat.vehicles)
        val readings = load(BackupFormat.readings)
        val customTypes = load(BackupFormat.customTypes)
        val events = load(BackupFormat.events)
        val items = load(BackupFormat.items)
        val attachments = load(BackupFormat.attachments)
        val components = load(BackupFormat.components)
        val periods = load(BackupFormat.periods)
        val reminders = load(BackupFormat.reminders)
        val refuels = load(BackupFormat.refuels)
        val settings = load(BackupFormat.keyValue(BackupFormat.SETTINGS)).map { it.second }

        val vehicleIds = ids(vehicles) { it.id }
        val readingIds = ids(readings) { it.id }
        val customIds = ids(customTypes) { it.id }
        val eventIds = ids(events) { it.id }
        val itemIds = ids(items) { it.item.id }
        val componentIds = ids(components) { it.id }
        ids(attachments) { it.id }
        ids(periods) { it.id }
        ids(reminders) { it.reminder.id }
        ids(refuels) { it.id }

        fun check(row: CsvRow, column: String, id: Long?, valid: Set<Long>) {
            if (id != null && id !in valid) {
                throw BackupException(BackupError.BadReference(row.file, row.line, column, id.toString()))
            }
        }

        fun check(row: CsvRow, ref: TypeRef?) {
            if (ref?.key != null && ref.key !in catalogKeys) {
                throw BackupException(BackupError.BadReference(row.file, row.line, "tipo_intervento_chiave", ref.key))
            }
            if (ref?.key == null) check(row, "tipo_intervento_personalizzato_id", ref?.customId, customIds)
        }

        readings.forEach { (row, r) -> check(row, "veicolo_id", r.vehicleId, vehicleIds) }
        events.forEach { (row, e) ->
            check(row, "veicolo_id", e.vehicleId, vehicleIds)
            check(row, "lettura_id", e.odometerReadingId, readingIds)
        }
        items.forEach { (row, i) ->
            check(row, "intervento_id", i.item.eventId, eventIds)
            check(row, i.type)
        }
        attachments.forEach { (row, a) ->
            check(row, "intervento_id", a.eventId, eventIds)
            if (!attachmentExists(a.fileName)) {
                throw BackupException(BackupError.MissingAttachment(row.file, row.line, a.fileName))
            }
        }
        components.forEach { (row, c) ->
            check(row, "veicolo_id", c.vehicleId, vehicleIds)
            check(row, "creato_da_voce_id", c.createdByItemId, itemIds)
            check(row, "chiuso_da_voce_id", c.closedByItemId, itemIds)
        }
        periods.forEach { (row, p) ->
            check(row, "componente_id", p.componentId, componentIds)
            check(row, "inizio_voce_id", p.startItemId, itemIds)
            check(row, "fine_voce_id", p.endItemId, itemIds)
        }
        reminders.forEach { (row, r) ->
            check(row, "veicolo_id", r.reminder.vehicleId, vehicleIds)
            check(row, "completata_intervento_id", r.reminder.completedEventId, eventIds)
            check(row, r.type)
        }
        refuels.forEach { (row, r) ->
            check(row, "veicolo_id", r.vehicleId, vehicleIds)
            check(row, "lettura_id", r.odometerReadingId, readingIds)
        }
        return BackupData(
            vehicles = vehicles.map { it.second },
            readings = readings.map { it.second },
            customTypes = customTypes.map { it.second },
            events = events.map { it.second },
            items = items.map { it.second },
            attachments = attachments.map { it.second },
            components = components.map { it.second },
            periods = periods.map { it.second },
            reminders = reminders.map { it.second },
            refuels = refuels.map { it.second },
            settings = BackupFormat.readSettings(settings),
            exportedAt = info["data_export"]?.let { runCatching { Instant.parse(it) }.getOrNull() },
        )
    }

    private fun <T> ids(rows: List<Pair<CsvRow, T>>, id: (T) -> Long): Set<Long> {
        val seen = mutableSetOf<Long>()
        rows.forEach { (row, value) ->
            if (!seen.add(id(value))) {
                throw BackupException(BackupError.DuplicateId(row.file, row.line, id(value).toString()))
            }
        }
        return seen
    }
}
