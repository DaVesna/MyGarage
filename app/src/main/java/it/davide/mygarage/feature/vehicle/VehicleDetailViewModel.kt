package it.davide.mygarage.feature.vehicle

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.ComponentRepository
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.RefuelRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.navigation.VehicleRoute
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.feature.reminder.ReminderItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

const val TAB_OVERVIEW = 0
const val TAB_HISTORY = 1
const val TAB_REMINDERS = 2
const val TAB_COMPONENTS = 3
const val TAB_FUEL = 4

data class VehicleDetailState(
    val vehicle: Vehicle,
    val readings: List<OdometerReading>,
    val events: List<EventWithDetails>,
    val reminders: List<Reminder>,
    val components: List<ComponentWithPeriods>,
    val refuels: List<RefuelWithKm>,
    val types: Map<Long, InterventionInfo>,
    val settings: AppSettings,
    val today: LocalDate,
) {
    val last: OdometerReading? = OdometerMath.lastKnown(readings)
    val estimate: Int? = OdometerMath.estimateToday(readings, today)

    /** Scadenze attive, dalla più urgente. */
    val activeReminders: List<ReminderItem> = reminders
        .filter { it.status == ReminderStatus.ATTIVA }
        .map { ReminderItem(it, vehicle, ReminderRules.evaluate(it, today, last?.km, settings.nearKmThreshold)) }
        .sortedWith(compareBy(ReminderRules.urgencyOrder) { it.state })

    val closedReminders: List<Reminder> = reminders
        .filter { it.status != ReminderStatus.ATTIVA }
        .sortedByDescending { it.completedDate ?: it.dueDate ?: LocalDate.MIN }
}

private data class Part1(
    val vehicle: Vehicle?,
    val readings: List<OdometerReading>,
    val events: List<EventWithDetails>,
    val reminders: List<Reminder>,
)

@HiltViewModel
class VehicleDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val vehicles: VehicleRepository,
    odometer: OdometerRepository,
    events: EventRepository,
    reminders: ReminderRepository,
    components: ComponentRepository,
    refuels: RefuelRepository,
    catalog: CatalogRepository,
    settings: SettingsRepository,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<VehicleRoute>()
    val id = route.id
    val initialTab = route.tab
    val openKmDialog = route.openKmDialog

    val state = combine(
        combine(vehicles.observe(id), odometer.observe(id), events.observe(id), reminders.observe(id), ::Part1),
        components.observe(id),
        refuels.observe(id),
        catalog.typesById,
        settings.settings,
    ) { p, comps, refs, types, s ->
        p.vehicle?.let {
            VehicleDetailState(it, p.readings, p.events, p.reminders, comps, refs, types, s, clock.today())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setArchived(archived: Boolean) {
        viewModelScope.launch {
            vehicles.setArchived(id, archived)
            messages.show(if (archived) R.string.vehicle_archived else R.string.vehicle_restored)
        }
    }

    fun setAskKm(enabled: Boolean) {
        viewModelScope.launch {
            vehicles.setAskKm(id, enabled)
            messages.show(if (enabled) R.string.vehicle_ask_km_on else R.string.vehicle_ask_km_off)
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            vehicles.delete(id)
            messages.show(R.string.vehicle_deleted)
            onDone()
        }
    }
}
