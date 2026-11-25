package it.davide.mygarage.core.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.data.ComponentDraft
import it.davide.mygarage.core.data.EventDraft
import it.davide.mygarage.core.data.ItemDraft
import it.davide.mygarage.core.data.StoredFile
import it.davide.mygarage.core.data.TestEnv
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.database.VehicleComponent
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelType
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.model.ThemeMode
import it.davide.mygarage.core.model.VehicleType
import it.davide.mygarage.core.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var env: TestEnv
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupManager
    private val job = Job()

    private fun d(text: String) = LocalDate.parse(text)

    @Before
    fun setUp() {
        env = TestEnv()
        settings = newSettings("a")
        backup = BackupManager(env.context, env.db, env.catalog, env.storage, settings, env.clock)
        env.storage.dir.listFiles().orEmpty().forEach { it.delete() }
    }

    @After
    fun tearDown() {
        env.close()
        job.cancel()
    }

    private fun newSettings(name: String) = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            folder.root.resolve("$name.preferences_pb")
        },
    )

    /** Dati con tutti i casi scomodi: accenti, separatori, a capo, decimali, riferimenti incrociati, allegati. */
    private suspend fun fill() {
        val auto = env.vehicles.save(
            Vehicle(
                name = "Ténéré; \"la moto\"", type = VehicleType.AUTO, brand = "Škoda", model = "Octavia, SW", version = "1.6\nTDI",
                year = 2021, plate = "AB123CD", vin = "TMB0000", fuelType = FuelType.GPL_BENZINA, displacementCc = 1598,
                firstRegistrationDate = d("2021-03-15"), purchaseDate = d("2022-02-28"), purchaseKm = 15000,
                illustrationId = "AUTO_STATION", bodyColor = "#B8BCC0", labelColor = "#1E88E5",
                notes = "Prima riga\nSeconda; riga con \"virgolette\"\r\nTerza € àèìòù", askKmEnabled = false,
                createdAt = env.clock.instant(), updatedAt = env.clock.instant(),
            ),
            15000,
        )
        val moto = env.vehicle(VehicleType.MOTO, "Moto archiviata", km = null)
        env.vehicles.setArchived(moto, true)
        env.clock.advance(3661)
        env.odometer.saveManual(auto, 0, d("2026-05-01"), 98765, "nota; con punto e virgola")

        env.storage.file("foto1.jpg").writeBytes(ByteArray(5000) { (it % 251).toByte() })
        env.storage.file("fattura.pdf").writeText("%PDF finto")
        val custom = env.catalog.addCustom("Lucidatura «speciale»; a mano", Category.CURA)
        val service = env.events.save(
            EventDraft(
                vehicleId = auto, date = d("2026-03-10"), km = 90000, title = "Tagliando 90.000", totalCostCents = 123456,
                execution = Execution.OFFICINA, workshopName = "Da \"Gino\"; gommista", notes = "a\nb",
                items = listOf(
                    ItemDraft(typeId = env.typeId("engine_oil_change"), costCents = 4550, partBrand = "Motul", partSpec = "10W-40", quantity = 3250, quantityUnit = "l"),
                    ItemDraft(typeId = custom.id, notes = "voce; nota"),
                ),
                newAttachments = listOf(
                    StoredFile("foto1.jpg", "Foto; officina.jpg", "image/jpeg", 5000),
                    StoredFile("fattura.pdf", "Fattura n°1.pdf", "application/pdf", 10),
                ),
            ),
        ).eventId
        val set = env.typeId("tyre_set_replacement")
        val change = env.typeId("seasonal_tyre_change")
        env.event(auto, "2025-04-10", 70000, ItemDraft(typeId = set, partBrand = "Michelin", component = ComponentDraft(Season.ESTIVO, "DOT 1124")))
        env.event(auto, "2025-11-10", 80000, ItemDraft(typeId = change, partBrand = "Nokian", component = ComponentDraft(Season.INVERNALE)))
        env.components.saveCurrent(
            VehicleComponent(vehicleId = moto, kind = ComponentKind.BATTERIA, slot = ComponentSlot.UNICO, status = ComponentStatus.MONTATO),
            null, null,
        )
        fun reminder(title: String, typeId: Long?) = Reminder(
            vehicleId = auto, template = ReminderTemplate.PERSONALIZZATA, title = title, interventionTypeId = typeId,
            kind = ReminderKind.DATA_O_KM, dueDate = d("2026-12-20"), dueKm = 100000, intervalMonths = 12, intervalKm = 15000,
            recurrenceBase = RecurrenceBase.DA_COMPLETAMENTO, notifyOffsets = "30,7,0", notes = "x;y",
            createdAt = env.clock.instant(), updatedAt = env.clock.instant(),
        )
        val id = env.reminders.save(reminder("Olio", env.typeId("engine_oil_change")))
        env.clock.advance()
        env.reminders.complete(id, d("2026-03-10"), 90000, service)
        env.reminders.save(reminder("Lucidatura", custom.id))
        val manual = env.reminders.save(reminder("Senza intervento", null).copy(dueDate = null, notifyOffsets = ""))
        env.reminders.snooze(manual, d("2026-12-01"))
        env.refuels.save(
            Refuel(
                vehicleId = auto, date = d("2026-04-01"), fuel = Fuel.GPL, quantityMilli = 41235, unit = FuelUnit.L,
                unitPriceMilli = 719, totalCents = 2965, isFull = false, missedPrevious = true, station = "Q8; tangenziale",
            ),
            91234,
        )
        settings.update {
            it.copy(
                theme = ThemeMode.SCURO, style = AppStyle.SPORTIVO, notificationTime = LocalTime.of(7, 30),
                defaultOffsets = listOf(60, 15), nearKmThreshold = 500, consumptionUnit = ConsumptionUnit.L_100KM,
                askKmEnabled = false, askKmDays = 30, repeatAfterDue = false, onboardingDone = true,
            )
        }
    }

    private suspend fun export(): ByteArray = ByteArrayOutputStream().also { backup.exportTo(it) }.toByteArray()

    private fun entries(zip: ByteArray): Map<String, ByteArray> = buildMap {
        ZipInputStream(ByteArrayInputStream(zip)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                put(e.name, z.readBytes())
                e = z.nextEntry
            }
        }
    }

    private fun zip(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, bytes) ->
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
    }.toByteArray()

    private fun edit(zip: ByteArray, file: String, change: (String) -> String): ByteArray =
        zip(entries(zip).mapValues { (n, b) -> if (n == file) change(b.toString(Charsets.UTF_8)).toByteArray() else b })

    private fun prepare(zip: ByteArray) = runBlocking { backup.prepare(ByteArrayInputStream(zip)) }

    private fun errorOf(zip: ByteArray): BackupError =
        assertThrows(BackupException::class.java) { prepare(zip) }.error

    @Test
    fun `dopo export e import i dati sono identici`() = runBlocking<Unit> {
        fill()
        val before = backup.snapshot()
        val photo = env.storage.file("foto1.jpg").readBytes()
        val zip = export()

        // Si cambia tutto: il ripristino deve cancellare le differenze.
        env.vehicles.delete(before.vehicles.first().id)
        env.vehicle(name = "Intruso")
        assertThat(env.storage.file("foto1.jpg").exists()).isFalse()
        env.storage.file("intruso.jpg").writeText("x")
        settings.update { it.copy(theme = ThemeMode.CHIARO, nearKmThreshold = 1) }

        backup.apply(prepare(zip))

        val after = backup.snapshot()
        assertThat(after.vehicles).isEqualTo(before.vehicles)
        assertThat(after.readings).isEqualTo(before.readings)
        assertThat(after.customTypes).isEqualTo(before.customTypes)
        assertThat(after.events).isEqualTo(before.events)
        assertThat(after.items).isEqualTo(before.items)
        assertThat(after.attachments).isEqualTo(before.attachments)
        assertThat(after.components).isEqualTo(before.components)
        assertThat(after.periods).isEqualTo(before.periods)
        assertThat(after.reminders).isEqualTo(before.reminders)
        assertThat(after.refuels).isEqualTo(before.refuels)
        assertThat(after.settings.copy(lastExportAt = null)).isEqualTo(before.settings.copy(lastExportAt = null))
        assertThat(after.vehicles).hasSize(2)
        assertThat(after.attachments).hasSize(2)
        assertThat(after.reminders).hasSize(4)

        assertThat(env.storage.file("foto1.jpg").readBytes()).isEqualTo(photo)
        assertThat(env.storage.file("fattura.pdf").readText()).isEqualTo("%PDF finto")
        assertThat(env.storage.file("intruso.jpg").exists()).isFalse()
        // I contatori d'uso si ricalcolano.
        assertThat(env.catalog.get(env.typeId("engine_oil_change"))!!.useCount).isEqualTo(1)
    }

    @Test
    fun `contenuto e formato dei file`() = runBlocking<Unit> {
        fill()
        val files = entries(export())
        assertThat(files.keys).containsExactly(
            "info.csv", "veicoli.csv", "letture_km.csv", "interventi.csv", "voci_intervento.csv",
            "tipi_intervento_personalizzati.csv", "componenti.csv", "periodi_montaggio.csv", "scadenze.csv",
            "rifornimenti.csv", "allegati.csv", "impostazioni.csv", "allegati/foto1.jpg", "allegati/fattura.pdf",
        )
        fun text(name: String) = files.getValue(name).toString(Charsets.UTF_8)
        files.keys.filter { it.endsWith(".csv") }.forEach { assertThat(text(it)).startsWith("\uFEFF") }
        assertThat(text("info.csv")).contains("formato_versione;1\r\n")
        assertThat(text("info.csv")).contains("veicoli.csv;2\r\n")
        // Importi con 2 decimali e virgola, senza separatore delle migliaia.
        assertThat(text("interventi.csv")).contains(";1234,56;")
        assertThat(text("voci_intervento.csv")).contains(";45,50;Motul;;10W-40;3,25;l;")
        assertThat(text("voci_intervento.csv")).contains("engine_oil_change;;Cambio olio motore")
        assertThat(text("rifornimenti.csv")).contains(";GPL;41,235;L;0,719;29,65;no;sì;")
        assertThat(text("interventi.csv")).contains(";2026-03-10;")
        assertThat(text("impostazioni.csv")).contains("orario_notifiche;07:30")
        text("veicoli.csv").lines().first().removePrefix("\uFEFF").split(';')
            .forEach { assertThat(it).matches("[a-z_]+") }
    }

    @Test
    fun `le colonne di comodo si ignorano e le date italiane si accettano`() = runBlocking<Unit> {
        fill()
        val before = backup.snapshot()
        var zip = export()
        zip = edit(zip, "letture_km.csv") { it.replace("98765", "98765").replace("2026-05-01", "01/05/2026").replace("Ténéré", "ALTRO") }
        assertThat(prepare(zip).data.readings).isEqualTo(before.readings)
    }

    @Test
    fun `gli errori indicano file e riga e non toccano i dati`() = runBlocking<Unit> {
        fill()
        val before = backup.snapshot()
        val zip = export()

        assertThat(errorOf(zip(entries(zip) - "info.csv"))).isEqualTo(BackupError.NotABackup)
        assertThat(errorOf("non uno zip".toByteArray())).isEqualTo(BackupError.NotABackup)
        assertThat(errorOf(zip(entries(zip) - "scadenze.csv"))).isEqualTo(BackupError.MissingFile("scadenze.csv"))
        assertThat(errorOf(edit(zip, "info.csv") { it.replace("formato_versione;1", "formato_versione;2") }))
            .isEqualTo(BackupError.UnsupportedVersion("2"))
        assertThat(errorOf(edit(zip, "rifornimenti.csv") { it.replace("carburante", "altro") }))
            .isEqualTo(BackupError.MissingColumn("rifornimenti.csv", "carburante"))
        assertThat(errorOf(edit(zip, "rifornimenti.csv") { it.replace(";GPL;", ";ACQUA;") }))
            .isEqualTo(BackupError.BadValue("rifornimenti.csv", 2, "carburante", "ACQUA"))
        assertThat(errorOf(edit(zip, "rifornimenti.csv") { it.replace(";41,235;", ";tanto;") }))
            .isEqualTo(BackupError.BadValue("rifornimenti.csv", 2, "quantita", "tanto"))
        assertThat(errorOf(edit(zip, "voci_intervento.csv") { it.replace("engine_oil_change", "inventato") }))
            .isEqualTo(BackupError.BadReference("voci_intervento.csv", 2, "tipo_intervento_chiave", "inventato"))
        assertThat(errorOf(zip(entries(zip) - "allegati/fattura.pdf")))
            .isEqualTo(BackupError.MissingAttachment("allegati.csv", 3, "fattura.pdf"))
        val vehicleId = before.vehicles.first().id
        val badRef = errorOf(edit(zip, "letture_km.csv") { it.replaceFirst("\r\n1;$vehicleId;", "\r\n1;999;") })
        assertThat(badRef).isEqualTo(BackupError.BadReference("letture_km.csv", 2, "veicolo_id", "999"))
        val duplicate = errorOf(edit(zip, "letture_km.csv") { it.replaceFirst("\r\n2;", "\r\n1;") })
        assertThat(duplicate).isInstanceOf(BackupError.DuplicateId::class.java)

        assertThat(backup.snapshot().copy(settings = before.settings)).isEqualTo(before)
    }

    @Test
    fun `gli allegati con percorsi sospetti si ignorano`() = runBlocking<Unit> {
        fill()
        val zip = zip(entries(export()) + ("allegati/../../fuori.txt" to "x".toByteArray()))
        prepare(zip)
        assertThat(env.context.cacheDir.walk().none { it.name == "fuori.txt" }).isTrue()
        assertThat(env.context.filesDir.walk().none { it.name == "fuori.txt" }).isTrue()
    }

    @Test
    fun `l'import salva una copia di sicurezza e ne conserva tre`() = runBlocking<Unit> {
        fill()
        val zip = export()
        repeat(5) {
            env.clock.advance()
            backup.apply(prepare(zip))
        }
        assertThat(backup.safetyBackups()).hasSize(3)
        // Una copia di sicurezza si ripristina come un backup qualsiasi.
        val before = backup.snapshot()
        env.vehicles.delete(before.vehicles.first().id)
        val prepared = backup.safetyBackups().first().file.inputStream().use { backup.prepare(it) }
        env.clock.advance()
        backup.apply(prepared)
        assertThat(backup.snapshot().events).isEqualTo(before.events)
        assertThat(env.storage.file("foto1.jpg").exists()).isTrue()
    }

    @Test
    fun `i preavvisi passati non ripartono dopo l'import`() = runBlocking<Unit> {
        fill()
        backup.apply(prepare(export()))
        val log = env.db.notificationLogDao().all()
        // Scadenza del 20 dicembre, oggi è il 25 novembre: il preavviso a 30 giorni è già passato.
        assertThat(log.map { it.key }.distinct()).containsExactly("pre:30:2026-12-20")
    }

    @Test
    fun `un allegato senza file non rende il backup inutilizzabile`() = runBlocking<Unit> {
        fill()
        env.storage.file("fattura.pdf").delete()
        assertThat(prepare(export()).data.attachments.map { it.fileName }).containsExactly("foto1.jpg")
    }
}
