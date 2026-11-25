package it.davide.mygarage.feature.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.ComponentRepository
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.database.VehicleComponent
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.FormAction
import it.davide.mygarage.core.designsystem.FormScaffold
import it.davide.mygarage.core.designsystem.FormSection
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.slotLabel
import it.davide.mygarage.core.domain.ComponentMath
import it.davide.mygarage.core.domain.ComponentUsage
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.navigation.ComponentCompareRoute
import it.davide.mygarage.core.navigation.ComponentFormRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class ComponentFormState(
    val loading: Boolean = true,
    val existing: VehicleComponent? = null,
    val kind: ComponentKind = ComponentKind.BATTERIA,
    val slot: ComponentSlot = ComponentSlot.UNICO,
    val brand: String = "",
    val model: String = "",
    val spec: String = "",
    val production: String = "",
    val season: Season? = null,
    val notes: String = "",
    val startDate: LocalDate? = null,
    val startKm: String = "",
    /** Il periodo iniziale si può modificare solo se non arriva da un intervento. */
    val startEditable: Boolean = true,
    val dirty: Boolean = false,
    val done: Boolean = false,
)

@HiltViewModel
class ComponentFormViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val components: ComponentRepository,
    private val odometer: OdometerRepository,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<ComponentFormRoute>()
    private val _state = MutableStateFlow(ComponentFormState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val c = if (route.componentId != 0L) components.get(route.componentId) else null
            _state.value = if (c == null) {
                ComponentFormState(
                    loading = false,
                    kind = route.kind?.let(ComponentKind::valueOf) ?: ComponentKind.BATTERIA,
                    slot = route.slot?.let(ComponentSlot::valueOf) ?: ComponentSlot.UNICO,
                )
            } else {
                val first = c.periods.minByOrNull { it.id }
                val free = c.periods.firstOrNull { it.startItemId == null && it.id == first?.id }
                ComponentFormState(
                    loading = false, existing = c.component, kind = c.component.kind, slot = c.component.slot,
                    brand = c.component.brand.orEmpty(), model = c.component.model.orEmpty(),
                    spec = c.component.spec.orEmpty(), production = c.component.productionInfo.orEmpty(),
                    season = c.component.season, notes = c.component.notes.orEmpty(), startDate = free?.startDate,
                    startKm = free?.startKm?.toString().orEmpty(), startEditable = free != null,
                )
            }
        }
    }

    fun edit(transform: (ComponentFormState) -> ComponentFormState) = _state.update { transform(it).copy(dirty = true) }

    fun save() {
        val s = _state.value
        fun String.clean() = trim().ifEmpty { null }
        viewModelScope.launch {
            val base = s.existing ?: VehicleComponent(
                vehicleId = route.vehicleId, kind = s.kind, slot = s.slot, status = ComponentStatus.MONTATO,
            )
            components.saveCurrent(
                base.copy(
                    brand = s.brand.clean(), model = s.model.clean(), spec = s.spec.clean(),
                    productionInfo = s.production.clean(), season = s.season, notes = s.notes.clean(),
                ),
                s.startDate, Parse.km(s.startKm),
            )
            messages.show(R.string.component_saved)
            _state.update { it.copy(done = true, dirty = false) }
        }
    }

    fun dismiss() {
        val c = _state.value.existing ?: return
        viewModelScope.launch {
            components.dismiss(c.id, clock.today(), odometer.last(c.vehicleId)?.km)
            messages.show(R.string.component_dismissed)
            _state.update { it.copy(done = true, dirty = false) }
        }
    }

    fun delete() {
        val c = _state.value.existing ?: return
        viewModelScope.launch {
            components.delete(c.id)
            messages.show(R.string.component_deleted)
            _state.update { it.copy(done = true, dirty = false) }
        }
    }
}

@Composable
fun ComponentFormScreen(viewModel: ComponentFormViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(s.done) { if (s.done) nav.close() }
    FormScaffold(
        title = stringResource(if (s.existing == null) R.string.component_add else R.string.component_edit),
        saveLabel = stringResource(R.string.component_save),
        onSave = viewModel::save,
        onClose = nav::back,
        dirty = s.dirty,
        saveEnabled = !s.loading && !s.done,
    ) {
        if (s.loading) return@FormScaffold
        Text(slotLabel(s.kind, s.slot), style = MaterialTheme.typography.titleMedium)
        AppTextField(s.brand, { v -> viewModel.edit { it.copy(brand = v) } }, stringResource(R.string.part_brand))
        AppTextField(s.model, { v -> viewModel.edit { it.copy(model = v) } }, stringResource(R.string.part_model))
        AppTextField(
            s.spec, { v -> viewModel.edit { it.copy(spec = v) } }, stringResource(R.string.part_spec),
            supporting = stringResource(R.string.part_spec_hint),
        )
        AppTextField(
            s.production, { v -> viewModel.edit { it.copy(production = v) } },
            stringResource(R.string.component_production), supporting = stringResource(R.string.component_production_hint),
        )
        if (s.slot == ComponentSlot.TRENO) {
            Text(stringResource(R.string.component_season), style = MaterialTheme.typography.labelLarge)
            ChoiceChips(
                Season.entries, s.season, { stringResource(it.label) }, { v -> viewModel.edit { it.copy(season = v) } },
                allowNone = true,
            )
        }
        FormSection(stringResource(R.string.component_mounted_section))
        if (s.startEditable) {
            DateField(
                s.startDate, { v -> viewModel.edit { it.copy(startDate = v) } },
                stringResource(R.string.component_mounted_on), clearable = true,
            )
            KmField(
                s.startKm, { v -> viewModel.edit { it.copy(startKm = v) } },
                label = stringResource(R.string.component_mounted_km),
                supporting = stringResource(R.string.component_mounted_km_hint),
            )
        } else {
            Text(
                stringResource(R.string.component_from_event),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AppTextField(
            s.notes, { v -> viewModel.edit { it.copy(notes = v) } }, stringResource(R.string.field_notes), singleLine = false,
        )
        val existing = s.existing
        if (existing != null) {
            if (existing.status != ComponentStatus.DISMESSO) {
                FormAction(stringResource(R.string.component_dismiss), R.drawable.ic_inventory_2, { dialog = "dismiss" })
            }
            FormAction(stringResource(R.string.component_delete), R.drawable.ic_delete, { dialog = "delete" })
        }
    }
    when (dialog) {
        "dismiss" -> ConfirmDialog(
            title = stringResource(R.string.component_dismiss_title),
            text = stringResource(R.string.component_dismiss_text),
            confirmLabel = stringResource(R.string.component_dismiss_confirm),
            onConfirm = {
                dialog = ""
                viewModel.dismiss()
            },
            onDismiss = { dialog = "" },
        )
        "delete" -> ConfirmDialog(
            title = stringResource(R.string.component_delete_title),
            text = stringResource(R.string.component_delete_text),
            confirmLabel = stringResource(R.string.component_delete),
            destructive = true,
            onConfirm = {
                dialog = ""
                viewModel.delete()
            },
            onDismiss = { dialog = "" },
        )
    }
}

@HiltViewModel
class ComponentCompareViewModel @Inject constructor(
    savedState: SavedStateHandle,
    components: ComponentRepository,
    clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<ComponentCompareRoute>()
    val kind = ComponentKind.valueOf(route.kind)
    val slot = ComponentSlot.valueOf(route.slot)

    /** Dismessi della stessa posizione, dal più al meno duraturo; quelli senza km in fondo. */
    val rows = components.observe(route.vehicleId).map { list ->
        list.filter { it.component.kind == kind && it.component.slot == slot && it.component.status == ComponentStatus.DISMESSO }
            .map { it to ComponentMath.usage(it.periods, null, clock.today()) }
            .sortedByDescending { it.second.km ?: -1 }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun ComponentCompareScreen(viewModel: ComponentCompareViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.component_compare), onBack = nav::back) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(slotLabel(viewModel.kind, viewModel.slot), style = MaterialTheme.typography.titleMedium)
            Notice(stringResource(R.string.component_compare_hint))
            val max = rows.maxOfOrNull { it.second.km ?: 0 } ?: 0
            rows.forEach { (c, usage) -> CompareRow(c, usage, max) }
        }
    }
}

@Composable
private fun CompareRow(c: ComponentWithPeriods, usage: ComponentUsage, max: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(componentName(c), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
        val fraction = if (max > 0) (usage.km ?: 0).toFloat() / max else 0f
        Box(
            Modifier.fillMaxWidth().height(10.dp).clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).height(10.dp).clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            usageText(usage),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
