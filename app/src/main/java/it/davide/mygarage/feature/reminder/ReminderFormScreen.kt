package it.davide.mygarage.feature.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.data.nowMillis
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.DropdownField
import it.davide.mygarage.core.designsystem.FormAction
import it.davide.mygarage.core.designsystem.FormScaffold
import it.davide.mygarage.core.designsystem.FormSection
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.SwitchRow
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.domain.catalog.CatalogKeys
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.ReminderFormRoute
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.core.settings.parseOffsets
import it.davide.mygarage.feature.event.TypePickerSheet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/** Preavvisi proposti, in giorni. */
val OffsetChoices = listOf(60, 30, 15, 7, 3, 1, 0)

data class ReminderFormState(
    val loading: Boolean = true,
    val existing: Reminder? = null,
    val vehicles: List<Vehicle> = emptyList(),
    val vehicle: Vehicle? = null,
    val lastKm: Int? = null,
    val template: ReminderTemplate = ReminderTemplate.ASSICURAZIONE,
    val title: String = "",
    val type: InterventionInfo? = null,
    val kind: ReminderKind = ReminderKind.DATA,
    val dueDate: LocalDate? = null,
    val dueKm: String = "",
    val dueDateTouched: Boolean = false,
    val dueKmTouched: Boolean = false,
    val base: RecurrenceBase = RecurrenceBase.DA_SCADENZA,
    val months: String = "",
    val everyKm: String = "",
    val offsets: Set<Int> = emptySet(),
    val repeat: Boolean = true,
    val notes: String = "",
    val titleError: Boolean = false,
    val dueError: Boolean = false,
    val intervalError: Boolean = false,
    val vehicleError: Boolean = false,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    val isNew: Boolean get() = existing == null
}

@HiltViewModel
class ReminderFormViewModel @Inject constructor(
    savedState: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val vehicles: VehicleRepository,
    private val reminders: ReminderRepository,
    private val events: EventRepository,
    private val odometer: OdometerRepository,
    private val catalog: CatalogRepository,
    private val settings: SettingsRepository,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<ReminderFormRoute>()
    private val _state = MutableStateFlow(ReminderFormState())
    val state = _state.asStateFlow()
    val types = catalog.types.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val existing = if (route.reminderId != 0L) reminders.get(route.reminderId) else null
            val all = vehicles.all().filter { !it.archived }
            val vehicle = vehicles.get(existing?.vehicleId ?: route.vehicleId) ?: all.singleOrNull()
            val lastKm = vehicle?.let { odometer.last(it.id)?.km }
            if (existing != null) {
                _state.value = ReminderFormState(
                    loading = false, existing = existing, vehicles = all, vehicle = vehicle, lastKm = lastKm,
                    template = existing.template, title = existing.title,
                    type = existing.interventionTypeId?.let { catalog.get(it) }, kind = existing.kind,
                    dueDate = existing.dueDate, dueKm = existing.dueKm?.toString().orEmpty(), dueDateTouched = true,
                    dueKmTouched = true, base = existing.recurrenceBase,
                    months = existing.intervalMonths?.toString().orEmpty(),
                    everyKm = existing.intervalKm?.toString().orEmpty(),
                    offsets = parseOffsets(existing.notifyOffsets).toSet(), repeat = existing.repeatAfterDue,
                    notes = existing.notes.orEmpty(),
                )
            } else {
                val s = settings.current()
                val date = route.date?.let(LocalDate::parse)
                _state.value = ReminderFormState(
                    loading = false, vehicles = all, vehicle = vehicle, lastKm = lastKm, dueDate = date,
                    dueDateTouched = date != null, offsets = s.defaultOffsets.toSet(), repeat = s.repeatAfterDue,
                )
                applyTemplate(route.template?.let(ReminderTemplate::valueOf) ?: ReminderTemplate.ASSICURAZIONE)
            }
        }
    }

    fun edit(transform: (ReminderFormState) -> ReminderFormState) = _state.update {
        transform(it).copy(
            dirty = true, titleError = false, dueError = false, intervalError = false, vehicleError = false,
        )
    }

    fun chooseTemplate(template: ReminderTemplate) {
        viewModelScope.launch {
            applyTemplate(template)
            _state.update { it.copy(dirty = true) }
        }
    }

    fun chooseVehicle(vehicle: Vehicle?) {
        viewModelScope.launch {
            val lastKm = vehicle?.let { odometer.last(it.id)?.km }
            edit { it.copy(vehicle = vehicle, lastKm = lastKm, type = it.type?.takeIf { t -> vehicle == null || t.fits(vehicle.type) }) }
            if (_state.value.template == ReminderTemplate.REVISIONE) applyTemplate(ReminderTemplate.REVISIONE)
        }
    }

    /** Il modello precompila il form; una data già scelta a mano (per esempio dal calendario) non si tocca. */
    private suspend fun applyTemplate(template: ReminderTemplate) {
        val titleRes = when (template) {
            ReminderTemplate.ASSICURAZIONE -> R.string.template_assicurazione
            ReminderTemplate.BOLLO -> R.string.template_bollo
            ReminderTemplate.REVISIONE -> R.string.template_revisione
            ReminderTemplate.TAGLIANDO -> R.string.template_tagliando
            ReminderTemplate.PERSONALIZZATA -> null
        }
        val key = when (template) {
            ReminderTemplate.ASSICURAZIONE -> CatalogKeys.INSURANCE
            ReminderTemplate.BOLLO -> CatalogKeys.ROAD_TAX
            ReminderTemplate.REVISIONE -> CatalogKeys.INSPECTION
            ReminderTemplate.TAGLIANDO -> CatalogKeys.SERVICE
            ReminderTemplate.PERSONALIZZATA -> null
        }
        val type = key?.let { catalog.byKey(it) }
        val inspectionDue = if (template == ReminderTemplate.REVISIONE) inspectionDue() else null
        _state.update { s ->
            s.copy(
                template = template,
                title = titleRes?.let { context.getString(it) }.orEmpty(),
                type = type,
                kind = if (template == ReminderTemplate.TAGLIANDO) ReminderKind.DATA_O_KM else ReminderKind.DATA,
                base = when (template) {
                    ReminderTemplate.ASSICURAZIONE, ReminderTemplate.BOLLO -> RecurrenceBase.DA_SCADENZA
                    ReminderTemplate.REVISIONE, ReminderTemplate.TAGLIANDO -> RecurrenceBase.DA_COMPLETAMENTO
                    ReminderTemplate.PERSONALIZZATA -> RecurrenceBase.NESSUNA
                },
                months = when (template) {
                    ReminderTemplate.ASSICURAZIONE, ReminderTemplate.BOLLO -> "12"
                    ReminderTemplate.REVISIONE -> ReminderRules.INSPECTION_NEXT_MONTHS.toString()
                    else -> ""
                },
                everyKm = "",
                dueDate = if (s.dueDateTouched) s.dueDate else inspectionDue,
                dueKm = if (s.dueKmTouched) s.dueKm else "",
            )
        }
    }

    private suspend fun inspectionDue(): LocalDate? {
        val v = _state.value.vehicle ?: return null
        val last = catalog.byKey(CatalogKeys.INSPECTION)?.let { events.lastDateOfType(v.id, it.id) }
        val plan = ReminderRules.planInspection(v.firstRegistrationDate, last, clock.today())
        return (plan as? ReminderRules.InspectionPlan.Create)?.dueDate
    }

    /** Scrivendo l'intervallo si propone il primo limite a partire da oggi e dall'ultimo km noto. */
    fun setMonths(text: String) = edit { s ->
        val value = text.filter(Char::isDigit).take(3)
        val months = value.toIntOrNull()
        val due = if (!s.dueDateTouched && s.template != ReminderTemplate.REVISIONE && s.template.suggestsDue && months != null) {
            ReminderRules.addMonths(clock.today(), months)
        } else {
            s.dueDate
        }
        s.copy(months = value, dueDate = due)
    }

    fun setEveryKm(text: String) = edit { s ->
        val every = Parse.km(text)
        val due = if (!s.dueKmTouched && every != null && s.lastKm != null) (s.lastKm + every).toString() else s.dueKm
        s.copy(everyKm = text, dueKm = due)
    }

    private val ReminderTemplate.suggestsDue: Boolean
        get() = this == ReminderTemplate.TAGLIANDO || this == ReminderTemplate.PERSONALIZZATA

    suspend fun createCustom(name: String, category: Category): InterventionInfo = catalog.addCustom(name, category)

    fun save() {
        val s = _state.value
        val vehicle = s.vehicle
        val dueDate = s.dueDate.takeIf { s.kind.hasDate }?.let {
            if (s.template == ReminderTemplate.REVISIONE) it.with(TemporalAdjusters.lastDayOfMonth()) else it
        }
        val dueKm = Parse.km(s.dueKm).takeIf { s.kind.hasKm }
        val months = s.months.toIntOrNull()?.takeIf { it > 0 && s.kind.hasDate }
        val everyKm = Parse.km(s.everyKm)?.takeIf { it > 0 && s.kind.hasKm }
        val recurring = s.base != RecurrenceBase.NESSUNA
        val titleError = s.title.isBlank()
        val dueError = dueDate == null && dueKm == null
        val intervalError = recurring && months == null && everyKm == null
        if (vehicle == null || titleError || dueError || intervalError) {
            _state.update {
                it.copy(
                    vehicleError = vehicle == null, titleError = titleError, dueError = dueError,
                    intervalError = intervalError,
                )
            }
            return
        }
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val now = clock.nowMillis()
            val base = s.existing ?: Reminder(
                vehicleId = vehicle.id, template = s.template, title = "", kind = s.kind, createdAt = now, updatedAt = now,
            )
            reminders.save(
                base.copy(
                    vehicleId = vehicle.id, template = s.template, title = s.title.trim(), interventionTypeId = s.type?.id,
                    kind = s.kind, dueDate = dueDate, dueKm = dueKm, intervalMonths = months.takeIf { recurring },
                    intervalKm = everyKm.takeIf { recurring }, recurrenceBase = s.base,
                    notifyOffsets = s.offsets.sortedDescending().joinToString(","), repeatAfterDue = s.repeat,
                    notes = s.notes.trim().ifEmpty { null },
                ),
            )
            messages.show(if (s.isNew) R.string.reminder_added else R.string.reminder_saved)
            _state.update { it.copy(done = true, dirty = false) }
        }
    }
}

@Composable
fun ReminderFormScreen(viewModel: ReminderFormViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    val types by viewModel.types.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.done) { if (s.done) nav.close() }
    FormScaffold(
        title = stringResource(if (s.isNew) R.string.reminder_new else R.string.reminder_edit),
        saveLabel = stringResource(if (s.isNew) R.string.reminder_add else R.string.reminder_save),
        onSave = viewModel::save,
        onClose = nav::back,
        dirty = s.dirty,
        saveEnabled = !s.loading && !s.saving,
    ) {
        if (s.loading) return@FormScaffold
        if (s.isNew) {
            if (s.vehicles.size > 1) {
                DropdownField(
                    s.vehicle, s.vehicles, { it.name }, viewModel::chooseVehicle, stringResource(R.string.field_vehicle),
                    error = if (s.vehicleError) stringResource(R.string.vehicle_required) else null,
                )
            }
            ChoiceChips(
                ReminderTemplate.entries, s.template, { stringResource(it.label) },
                { if (it != null) viewModel.chooseTemplate(it) },
            )
        }
        AppTextField(
            s.title, { v -> viewModel.edit { it.copy(title = v) } }, stringResource(R.string.reminder_title),
            error = if (s.titleError) stringResource(R.string.reminder_title_error) else null,
        )
        TypeRow(s, { picking = true }) { viewModel.edit { it.copy(type = null) } }
        DueSection(s, viewModel)
        RecurrenceSection(s, viewModel)
        if (s.kind.hasDate) NotifySection(s, viewModel)
        FormSection(stringResource(R.string.vehicle_section_notes))
        AppTextField(
            s.notes, { v -> viewModel.edit { it.copy(notes = v) } }, stringResource(R.string.field_notes), singleLine = false,
        )
    }
    val vehicle = s.vehicle
    if (picking && vehicle != null) {
        TypePickerSheet(
            types, vehicle.type, emptySet(), viewModel::createCustom,
            onDone = { list ->
                picking = false
                viewModel.edit { f ->
                    val type = list.first()
                    f.copy(type = type, title = f.title.ifBlank { type.name })
                }
            },
            onDismiss = { picking = false },
            single = true,
        )
    }
}

val ReminderTemplate.label: Int
    get() = when (this) {
        ReminderTemplate.ASSICURAZIONE -> R.string.template_assicurazione
        ReminderTemplate.BOLLO -> R.string.template_bollo
        ReminderTemplate.REVISIONE -> R.string.template_revisione
        ReminderTemplate.TAGLIANDO -> R.string.template_tagliando
        ReminderTemplate.PERSONALIZZATA -> R.string.template_personalizzata
    }

val ReminderKind.label: Int
    get() = when (this) {
        ReminderKind.DATA -> R.string.kind_date
        ReminderKind.KM -> R.string.kind_km
        ReminderKind.DATA_O_KM -> R.string.kind_date_or_km
    }

val RecurrenceBase.label: Int
    get() = when (this) {
        RecurrenceBase.NESSUNA -> R.string.base_none
        RecurrenceBase.DA_SCADENZA -> R.string.base_due
        RecurrenceBase.DA_COMPLETAMENTO -> R.string.base_completion
    }

@Composable
private fun TypeRow(s: ReminderFormState, onPick: () -> Unit, onClear: () -> Unit) {
    val type = s.type
    if (type == null) {
        FormAction(stringResource(R.string.reminder_link_type), R.drawable.ic_link, onPick)
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FormAction(
                stringResource(R.string.reminder_linked_type, type.name), R.drawable.ic_link, onPick, Modifier.weight(1f),
            )
            AppIconButton(R.drawable.ic_close, stringResource(R.string.clear_value), onClear)
        }
    }
}

@Composable
private fun DueSection(s: ReminderFormState, viewModel: ReminderFormViewModel) {
    FormSection(stringResource(R.string.reminder_section_due))
    ChoiceChips(
        ReminderKind.entries, s.kind, { stringResource(it.label) }, { v -> if (v != null) viewModel.edit { it.copy(kind = v) } },
    )
    val error = when {
        !s.dueError -> null
        s.kind == ReminderKind.KM -> stringResource(R.string.reminder_due_km_error)
        s.kind == ReminderKind.DATA -> stringResource(R.string.reminder_due_date_error)
        else -> stringResource(R.string.reminder_due_both_error)
    }
    if (s.kind.hasDate) {
        DateField(
            s.dueDate, { v -> viewModel.edit { it.copy(dueDate = v, dueDateTouched = true) } },
            stringResource(R.string.reminder_due_date), error = error,
            supporting = if (s.template == ReminderTemplate.REVISIONE) stringResource(R.string.inspection_end_of_month) else null,
        )
    }
    if (s.kind.hasKm) {
        KmField(
            s.dueKm, { v -> viewModel.edit { it.copy(dueKm = v, dueKmTouched = true) } },
            label = stringResource(R.string.reminder_due_km), error = error.takeIf { s.kind == ReminderKind.KM },
            supporting = s.lastKm?.let { stringResource(R.string.reminder_last_km, Format.integer(it)) },
        )
    }
}

@Composable
private fun RecurrenceSection(s: ReminderFormState, viewModel: ReminderFormViewModel) {
    FormSection(stringResource(R.string.reminder_section_repeat))
    ChoiceChips(
        RecurrenceBase.entries, s.base, { stringResource(it.label) },
        { v -> if (v != null) viewModel.edit { it.copy(base = v) } },
    )
    if (s.base == RecurrenceBase.NESSUNA) return
    val hint = if (s.base == RecurrenceBase.DA_SCADENZA) R.string.base_due_hint else R.string.base_completion_hint
    Text(
        stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val error = if (s.intervalError) stringResource(R.string.reminder_interval_error) else null
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.kind.hasDate) {
            AppTextField(
                s.months, viewModel::setMonths, stringResource(R.string.reminder_every_months), Modifier.weight(1f),
                keyboardType = KeyboardType.Number, suffix = stringResource(R.string.months_suffix), error = error,
            )
        }
        if (s.kind.hasKm) {
            KmField(
                s.everyKm, viewModel::setEveryKm, Modifier.weight(1f), label = stringResource(R.string.reminder_every_km),
                error = error.takeIf { s.kind == ReminderKind.KM },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotifySection(s: ReminderFormState, viewModel: ReminderFormViewModel) {
    FormSection(stringResource(R.string.reminder_section_notify))
    OffsetChips(s.offsets) { v -> viewModel.edit { it.copy(offsets = v) } }
    SwitchRow(
        stringResource(R.string.reminder_repeat_after), s.repeat, { v -> viewModel.edit { it.copy(repeat = v) } },
        supporting = stringResource(R.string.reminder_repeat_after_hint), horizontalPadding = 0.dp,
    )
}

/** Preavvisi a scelta multipla. Un valore insolito già salvato resta visibile. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OffsetChips(selected: Set<Int>, modifier: Modifier = Modifier, onChange: (Set<Int>) -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (OffsetChoices + selected).distinct().sortedDescending().forEach { days ->
            FilterChip(
                selected = days in selected,
                onClick = { onChange(if (days in selected) selected - days else selected + days) },
                label = { Text(offsetLabel(days)) },
                shape = controlShape,
            )
        }
    }
}

@Composable
fun offsetLabel(days: Int): String =
    if (days == 0) stringResource(R.string.offset_same_day) else pluralStringResource(R.plurals.offset_days, days, days)
