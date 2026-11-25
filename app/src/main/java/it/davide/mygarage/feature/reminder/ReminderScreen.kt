package it.davide.mygarage.feature.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.DatePickDialog
import it.davide.mygarage.core.designsystem.LabelDot
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.navigation.EventFormRoute
import it.davide.mygarage.core.navigation.EventRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.ReminderFormRoute
import it.davide.mygarage.core.navigation.ReminderRoute
import it.davide.mygarage.core.navigation.VehicleRoute
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.core.settings.parseOffsets
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class ReminderDetailState(val item: ReminderItem, val typeName: String?, val today: LocalDate)

@HiltViewModel
class ReminderViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val reminders: ReminderRepository,
    private val odometer: OdometerRepository,
    private val messages: AppMessages,
    private val clock: Clock,
    vehicles: VehicleRepository,
    catalog: CatalogRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val route = savedState.toRoute<ReminderRoute>()
    val askCompletion = route.complete

    val state = combine(
        reminders.observeOne(route.id), vehicles.observeAll(), odometer.observeAll(), catalog.typesById, settings.settings,
    ) { r, vs, readings, types, s ->
        val v = vs.firstOrNull { it.id == r?.vehicleId }
        if (r == null || v == null) return@combine null
        val today = clock.today()
        val lastKm = OdometerMath.lastKnown(readings.filter { it.vehicleId == v.id })?.km
        ReminderDetailState(
            ReminderItem(r, v, ReminderRules.evaluate(r, today, lastKm, s.nearKmThreshold)),
            r.interventionTypeId?.let { types[it]?.name }, today,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun completeWithoutEvent(reminder: Reminder, date: LocalDate) {
        viewModelScope.launch {
            val km = odometer.last(reminder.vehicleId)?.km
            val next = reminders.complete(reminder.id, date, km, null)
            if (next?.dueDate != null) {
                messages.show(R.string.reminder_completed_next, Format.date(next.dueDate))
            } else {
                messages.show(R.string.reminder_completed)
            }
        }
    }

    fun setCancelled(reminder: Reminder, cancelled: Boolean) {
        viewModelScope.launch {
            if (cancelled) {
                reminders.cancel(reminder.id)
            } else {
                reminders.save(reminder.copy(status = ReminderStatus.ATTIVA))
            }
            messages.show(if (cancelled) R.string.reminder_cancelled else R.string.reminder_reactivated)
        }
    }

    fun delete(reminder: Reminder, onDone: () -> Unit) {
        viewModelScope.launch {
            onDone()
            reminders.delete(reminder.id)
            messages.show(R.string.reminder_deleted)
        }
    }
}

@Composable
fun ReminderScreen(viewModel: ReminderViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(viewModel.askCompletion) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val s = state
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(stringResource(R.string.reminder_detail), onBack = nav::back) {
                if (s != null) {
                    AppIconButton(
                        R.drawable.ic_edit, stringResource(R.string.reminder_edit),
                        { nav.go(ReminderFormRoute(reminderId = s.item.reminder.id)) },
                    )
                    ReminderMenu(s, viewModel)
                }
            }
        },
    ) { padding ->
        if (s == null) return@Scaffold
        val r = s.item.reminder
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            Summary(s) { nav.go(VehicleRoute(s.item.vehicle.id)) }
            if (r.status == ReminderStatus.ATTIVA) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrimaryButton(
                        stringResource(R.string.reminder_done), { nav.go(EventFormRoute(r.vehicleId, reminderId = r.id)) },
                        Modifier.fillMaxWidth(), icon = R.drawable.ic_check,
                    )
                    OutlinedButton(
                        { pickingDate = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = controlShape,
                    ) { Text(stringResource(R.string.reminder_done_without_event)) }
                }
            }
            Details(s) { nav.go(EventRoute(it)) }
        }
    }
    if (s != null && s.item.reminder.status == ReminderStatus.ATTIVA) {
        val r = s.item.reminder
        if (choosing) {
            CompletionDialog(
                r.title,
                onEvent = {
                    choosing = false
                    nav.go(EventFormRoute(r.vehicleId, reminderId = r.id))
                },
                onWithout = {
                    choosing = false
                    pickingDate = true
                },
                onDismiss = { choosing = false },
            )
        }
        if (pickingDate) {
            DatePickDialog(s.today, { viewModel.completeWithoutEvent(r, it) }, { pickingDate = false })
        }
    }
}

@Composable
private fun CompletionDialog(title: String, onEvent: () -> Unit, onWithout: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_complete_title, title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.reminder_complete_text))
                PrimaryButton(stringResource(R.string.event_register), onEvent, Modifier.fillMaxWidth())
                OutlinedButton(onWithout, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = controlShape) {
                    Text(stringResource(R.string.reminder_done_without_event))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ReminderMenu(s: ReminderDetailState, viewModel: ReminderViewModel) {
    val nav = LocalAppNav.current
    val r = s.item.reminder
    var open by remember { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Box {
        AppIconButton(R.drawable.ic_more_vert, stringResource(R.string.more_options), { open = true })
        DropdownMenu(open, { open = false }) {
            if (r.status != ReminderStatus.COMPLETATA) {
                val active = r.status == ReminderStatus.ATTIVA
                DropdownMenuItem(
                    text = { Text(stringResource(if (active) R.string.reminder_cancel else R.string.reminder_reactivate)) },
                    onClick = {
                        open = false
                        viewModel.setCancelled(r, active)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                onClick = {
                    open = false
                    deleting = true
                },
            )
        }
    }
    if (deleting) {
        ConfirmDialog(
            title = stringResource(R.string.reminder_delete_title, r.title),
            text = stringResource(R.string.reminder_delete_text),
            confirmLabel = stringResource(R.string.reminder_delete_confirm),
            destructive = true,
            onConfirm = {
                deleting = false
                viewModel.delete(r, nav::back)
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun Summary(s: ReminderDetailState, onVehicle: () -> Unit) {
    val r = s.item.reminder
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onVehicle, contentPadding = PaddingValues(0.dp)) {
            LabelDot(parseHexColor(s.item.vehicle.labelColor))
            Spacer(Modifier.width(8.dp))
            Text(s.item.vehicle.name, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(r.title, style = MaterialTheme.typography.headlineSmall)
        when (r.status) {
            ReminderStatus.ATTIVA -> {
                val color = statusColor(s.item.state)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(s.item.state.statusIcon, Modifier.size(22.dp), tint = color)
                    Spacer(Modifier.width(8.dp))
                    Text(reminderSummary(s.item, s.today), style = MaterialTheme.typography.bodyLarge, color = color)
                }
            }
            else -> {
                val text = if (r.status == ReminderStatus.COMPLETATA) {
                    r.completedDate?.let { stringResource(R.string.reminder_completed_on, Format.date(it)) }
                        ?: stringResource(R.string.reminder_completed)
                } else {
                    stringResource(R.string.reminder_cancelled)
                }
                Text(
                    text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Details(s: ReminderDetailState, onEvent: (Long) -> Unit) {
    val r = s.item.reminder

    @Composable
    fun row(title: Int, value: String, icon: Int, onClick: (() -> Unit)? = null) {
        ListRow(stringResource(title), supporting = value, icon = icon, onClick = onClick)
        ThinDivider(Modifier.padding(start = 56.dp))
    }
    if (r.kind.hasDate && r.dueDate != null) row(R.string.reminder_due_date, Format.date(r.dueDate), R.drawable.ic_event)
    if (r.kind.hasKm && r.dueKm != null) row(R.string.reminder_due_km, Format.km(r.dueKm), R.drawable.ic_speed)
    row(R.string.reminder_section_repeat, recurrenceText(r), R.drawable.ic_repeat)
    if (r.kind.hasDate) {
        val offsets = parseOffsets(r.notifyOffsets)
        val text = if (offsets.isEmpty()) stringResource(R.string.reminder_no_notice) else offsets.map { offsetLabel(it) }.joinToString(", ").lowercase().replaceFirstChar { it.uppercase() }
        val repeat = if (r.repeatAfterDue) stringResource(R.string.reminder_repeats_after) else null
        row(R.string.reminder_section_notify, listOfNotNull(text, repeat).joinToString("\n"), R.drawable.ic_notifications)
    }
    s.typeName?.let { row(R.string.reminder_type, it, R.drawable.ic_link) }
    r.completedEventId?.let { id ->
        row(R.string.reminder_completed_by, stringResource(R.string.reminder_open_event), R.drawable.ic_build) { onEvent(id) }
    }
    r.notes?.let { row(R.string.field_notes, it, R.drawable.ic_description) }
}

/** "Ogni 12 mesi o 10.000 km, dal completamento". */
@Composable
fun recurrenceText(r: Reminder): String {
    if (r.recurrenceBase == RecurrenceBase.NESSUNA) return stringResource(R.string.recurrence_none)
    val months = r.intervalMonths?.let { pluralStringResource(R.plurals.duration_months, it, it) }
    val km = r.intervalKm?.let { Format.km(it) }
    val interval = when {
        months != null && km != null -> stringResource(R.string.recurrence_or, months, km)
        else -> months ?: km.orEmpty()
    }
    return stringResource(
        if (r.recurrenceBase == RecurrenceBase.DA_SCADENZA) R.string.recurrence_due else R.string.recurrence_completion,
        interval,
    )
}
