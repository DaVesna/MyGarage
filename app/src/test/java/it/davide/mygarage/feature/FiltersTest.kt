package it.davide.mygarage.feature

import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.MaintenanceEvent
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.VehicleType
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.feature.calendar.CalendarFilter
import it.davide.mygarage.feature.calendar.CalendarItem
import it.davide.mygarage.feature.calendar.CalendarItems
import it.davide.mygarage.feature.garage.BackupBanner
import it.davide.mygarage.feature.vehicle.HistoryEntry
import it.davide.mygarage.feature.vehicle.HistoryFilter
import it.davide.mygarage.feature.vehicle.HistoryFilters
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class FiltersTest {
    private fun d(text: String) = LocalDate.parse(text)

    private val types = listOf(
        InterventionInfo(1, "oil", "Cambio olio motore", Category.MOTORE, "AMSF"),
        InterventionInfo(2, "pads", "Pastiglie freno anteriori", Category.FRENI, "AMSF"),
    ).associateBy { it.id }

    private fun event(
        id: Long,
        date: String,
        type: Long,
        workshop: String? = null,
        part: String? = null,
        notes: String? = null,
        execution: Execution? = null,
    ) = EventWithDetails(
        MaintenanceEvent(
            id, 1, d(date), workshopName = workshop, notes = notes, execution = execution,
            createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        ),
        null, listOf(EventItem(id, id, type, partBrand = part)), emptyList(),
    )

    private val events = listOf(
        event(1, "2026-11-10", 1, workshop = "Officina Città", part = "Motul", execution = Execution.OFFICINA),
        event(2, "2026-11-02", 2, notes = "Rumore in frenata", execution = Execution.FAI_DA_TE),
        event(3, "2025-03-02", 1),
    )
    private val refuel = RefuelWithKm(Refuel(9, 1, d("2026-11-05"), null, Fuel.BENZINA, 1000, FuelUnit.L, 1800, 180), null)

    private fun ids(f: HistoryFilter) = HistoryFilters.entries(events, listOf(refuel), types, f)
        .filterIsInstance<HistoryEntry.Event>().map { it.event.event.id }

    @Test
    fun `la ricerca nello storico copre voci, ricambi, officina e note`() {
        assertThat(ids(HistoryFilter("OLIO"))).containsExactly(1L, 3L).inOrder()
        assertThat(ids(HistoryFilter("motul"))).containsExactly(1L)
        assertThat(ids(HistoryFilter("citta"))).containsExactly(1L)
        assertThat(ids(HistoryFilter("frenata"))).containsExactly(2L)
        assertThat(ids(HistoryFilter("olio motul"))).containsExactly(1L)
        assertThat(ids(HistoryFilter("inesistente"))).isEmpty()
    }

    @Test
    fun `filtri per categoria, anno ed esecuzione`() {
        assertThat(ids(HistoryFilter(category = Category.FRENI))).containsExactly(2L)
        assertThat(ids(HistoryFilter(year = 2025))).containsExactly(3L)
        assertThat(ids(HistoryFilter(execution = Execution.OFFICINA))).containsExactly(1L)
        assertThat(ids(HistoryFilter(category = Category.MOTORE, year = 2026))).containsExactly(1L)
    }

    @Test
    fun `timeline per anno e mese, con i rifornimenti solo a richiesta`() {
        val plain = HistoryFilters.entries(events, listOf(refuel), types, HistoryFilter())
        assertThat(plain.map { it.key }).containsExactly("y2026", "m2026-11", "e1", "e2", "y2025", "m2025-3", "e3").inOrder()
        val withFuel = HistoryFilters.entries(events, listOf(refuel), types, HistoryFilter(showRefuels = true))
        assertThat(withFuel.map { it.key }).containsExactly("y2026", "m2026-11", "e1", "f9", "e2", "y2025", "m2025-3", "e3").inOrder()
    }

    private fun vehicle(id: Long, archived: Boolean = false) = Vehicle(
        id = id, name = "V$id", type = VehicleType.AUTO, illustrationId = "x", bodyColor = "#000000", labelColor = "#1E88E5",
        archived = archived, createdAt = Instant.parse("2026-01-01T00:00:00Z"), updatedAt = Instant.EPOCH,
    )

    @Test
    fun `filtri del calendario`() {
        val items = listOf(
            CalendarItem.Event(d("2026-11-10"), vehicle(1), events[0]),
            CalendarItem.Event(d("2026-11-11"), vehicle(2), events[1]),
            CalendarItem.Event(d("2026-11-12"), vehicle(3, archived = true), events[2]),
            CalendarItem.Fuel(d("2026-11-13"), vehicle(1), refuel),
        )
        fun keys(f: CalendarFilter) = CalendarItems.apply(items, f).map { it.key }
        // Di default niente rifornimenti né archiviati.
        assertThat(keys(CalendarFilter())).containsExactly("e1", "e2").inOrder()
        assertThat(keys(CalendarFilter(vehicles = setOf(2)))).containsExactly("e2")
        assertThat(keys(CalendarFilter(refuels = true))).containsExactly("e1", "e2", "f9").inOrder()
        assertThat(keys(CalendarFilter(archived = true))).containsExactly("e1", "e2", "e3").inOrder()
        assertThat(keys(CalendarFilter(events = false))).isEmpty()
    }

    @Test
    fun `promemoria di backup dopo 60 giorni`() {
        val today = d("2026-11-25")
        fun banner(s: AppSettings, vehicles: List<Vehicle> = listOf(vehicle(1))) =
            BackupBanner.compute(s, vehicles, today, ZoneOffset.UTC)
        fun exported(date: String) = AppSettings(lastExportAt = Instant.parse("${date}T10:00:00Z"))

        assertThat(banner(AppSettings(), emptyList())).isEqualTo(BackupBanner.NONE)
        assertThat(banner(AppSettings())).isEqualTo(BackupBanner.NEVER)
        assertThat(banner(exported("2026-09-26"))).isEqualTo(BackupBanner.NONE)
        assertThat(banner(exported("2026-09-25"))).isEqualTo(BackupBanner.OLD)
        assertThat(banner(exported("2026-09-25").copy(backupBannerHiddenUntil = d("2026-11-26")))).isEqualTo(BackupBanner.NONE)
        assertThat(banner(exported("2026-09-25").copy(backupBannerHiddenUntil = today))).isEqualTo(BackupBanner.OLD)
    }
}
