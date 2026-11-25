package it.davide.mygarage.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.RefuelRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.domain.ReminderState
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Elemento del calendario: scadenza, intervento o rifornimento. */
sealed interface CalendarItem {
    val date: LocalDate
    val vehicle: Vehicle
    val key: String

    data class Due(override val date: LocalDate, override val vehicle: Vehicle, val reminder: Reminder, val state: ReminderState) :
        CalendarItem {
        override val key get() = "r${reminder.id}"
    }

    data class Event(override val date: LocalDate, override val vehicle: Vehicle, val event: EventWithDetails) : CalendarItem {
        override val key get() = "e${event.event.id}"
    }

    data class Fuel(override val date: LocalDate, override val vehicle: Vehicle, val refuel: RefuelWithKm) : CalendarItem {
        override val key get() = "f${refuel.refuel.id}"
    }
}

data class CalendarFilter(
    /** Vuoto significa tutti i mezzi. */
    val vehicles: Set<Long> = emptySet(),
    val reminders: Boolean = true,
    val events: Boolean = true,
    val refuels: Boolean = false,
    val archived: Boolean = false,
)

object CalendarItems {
    fun apply(items: List<CalendarItem>, f: CalendarFilter): List<CalendarItem> = items.filter { item ->
        (f.archived || !item.vehicle.archived) &&
            (f.vehicles.isEmpty() || item.vehicle.id in f.vehicles) &&
            when (item) {
                is CalendarItem.Due -> f.reminders
                is CalendarItem.Event -> f.events
                is CalendarItem.Fuel -> f.refuels
            }
    }
}

data class CalendarState(
    val today: LocalDate,
    val vehicles: List<Vehicle>,
    val items: List<CalendarItem>,
    val byDate: Map<LocalDate, List<CalendarItem>>,
    val types: Map<Long, InterventionInfo>,
    val hasAny: Boolean,
)

private data class Data(
    val vehicles: List<Vehicle>,
    val events: List<EventWithDetails>,
    val reminders: List<Reminder>,
    val refuels: List<RefuelWithKm>,
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    vehicles: VehicleRepository,
    events: EventRepository,
    reminders: ReminderRepository,
    refuels: RefuelRepository,
    odometer: OdometerRepository,
    catalog: CatalogRepository,
    settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _filter = MutableStateFlow(CalendarFilter())
    val filter = _filter.asStateFlow()

    private val all = combine(
        combine(
            vehicles.observeAll(), events.observeAll(), reminders.observeAll(), refuels.observeAll(), ::Data,
        ),
        odometer.observeAll(), settings.settings,
    ) { d, readings, s ->
        val today = clock.today()
        val byId = d.vehicles.associateBy { it.id }
        val lastKm = readings.groupBy { it.vehicleId }.mapValues { OdometerMath.lastKnown(it.value)?.km }
        val items = buildList {
            d.reminders.forEach { r ->
                val v = byId[r.vehicleId] ?: return@forEach
                // Solo la parte a data; le annullate non interessano più.
                if (r.dueDate != null && r.kind.hasDate && r.status != ReminderStatus.ANNULLATA) {
                    add(CalendarItem.Due(r.dueDate, v, r, ReminderRules.evaluate(r, today, lastKm[v.id], s.nearKmThreshold)))
                }
            }
            d.events.forEach { e -> byId[e.event.vehicleId]?.let { add(CalendarItem.Event(e.event.date, it, e)) } }
            d.refuels.forEach { f -> byId[f.refuel.vehicleId]?.let { add(CalendarItem.Fuel(f.refuel.date, it, f)) } }
        }.sortedWith(compareBy({ it.date }, { it.vehicle.name.lowercase() }))
        Triple(today, d.vehicles, items)
    }

    val state = combine(all, catalog.typesById, _filter) { (today, vs, items), types, f ->
        val visible = CalendarItems.apply(items, f)
        CalendarState(
            today = today,
            vehicles = vs.filter { f.archived || !it.archived },
            items = visible,
            byDate = visible.groupBy { it.date },
            types = types,
            hasAny = items.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setFilter(transform: (CalendarFilter) -> CalendarFilter) = _filter.update(transform)
}
