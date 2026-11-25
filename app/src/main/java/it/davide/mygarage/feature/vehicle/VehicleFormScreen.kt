package it.davide.mygarage.feature.vehicle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.data.InspectionService
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.data.nowMillis
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.BodyColors
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.DropdownField
import it.davide.mygarage.core.designsystem.FormScaffold
import it.davide.mygarage.core.designsystem.FormSection
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.LabelPalette
import it.davide.mygarage.core.designsystem.SwitchRow
import it.davide.mygarage.core.designsystem.VehicleArt
import it.davide.mygarage.core.designsystem.VehicleIllustration
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.model.FuelType
import it.davide.mygarage.core.model.VehicleType
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.VehicleFormRoute
import it.davide.mygarage.core.navigation.VehicleRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class VehicleFormState(
    val loading: Boolean = true,
    val original: Vehicle? = null,
    val type: VehicleType = VehicleType.AUTO,
    val illustrationId: String = VehicleArt.defaultFor(VehicleType.AUTO),
    val bodyColor: String = BodyColors.first { it.second == R.string.color_rosso }.first,
    val labelColor: String = LabelPalette.first(),
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val version: String = "",
    val year: String = "",
    val plate: String = "",
    val vin: String = "",
    val fuel: FuelType? = null,
    val displacement: String = "",
    val firstRegistration: LocalDate? = null,
    val purchaseDate: LocalDate? = null,
    val purchaseKm: String = "",
    val currentKm: String = "",
    val notes: String = "",
    val addComponents: Boolean = false,
    val nameError: Boolean = false,
    val yearError: Boolean = false,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val savedId: Long? = null,
    /** Il mezzo è salvato, ma va chiesta la data dell'ultima revisione. */
    val askInspection: Boolean = false,
    val done: Boolean = false,
) {
    val isNew: Boolean get() = original == null
}

@HiltViewModel
class VehicleFormViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val vehicles: VehicleRepository,
    private val inspections: InspectionService,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val id = savedState.toRoute<VehicleFormRoute>().id
    private val _state = MutableStateFlow(VehicleFormState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val v = if (id != 0L) vehicles.get(id) else null
            _state.value = if (v == null) {
                VehicleFormState(loading = false, labelColor = vehicles.nextLabelColor())
            } else {
                VehicleFormState(
                    loading = false, original = v, type = v.type, illustrationId = v.illustrationId,
                    bodyColor = v.bodyColor, labelColor = v.labelColor, name = v.name, brand = v.brand.orEmpty(),
                    model = v.model.orEmpty(), version = v.version.orEmpty(), year = v.year?.toString().orEmpty(),
                    plate = v.plate.orEmpty(), vin = v.vin.orEmpty(), fuel = v.fuelType,
                    displacement = v.displacementCc?.toString().orEmpty(), firstRegistration = v.firstRegistrationDate,
                    purchaseDate = v.purchaseDate, purchaseKm = v.purchaseKm?.toString().orEmpty(),
                    notes = v.notes.orEmpty(),
                )
            }
        }
    }

    fun edit(transform: (VehicleFormState) -> VehicleFormState) =
        _state.update { transform(it).copy(dirty = true, nameError = false, yearError = false) }

    fun setType(type: VehicleType) = edit {
        if (it.type == type) it else it.copy(type = type, illustrationId = VehicleArt.defaultFor(type))
    }

    fun save() {
        val s = _state.value
        val year = s.year.toIntOrNull()
        val yearError = s.year.isNotBlank() && (year == null || year !in 1900..2100)
        if (s.name.isBlank() || yearError) {
            _state.update { it.copy(nameError = s.name.isBlank(), yearError = yearError) }
            return
        }
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        fun String.clean() = trim().ifEmpty { null }
        viewModelScope.launch {
            val now = clock.nowMillis()
            val base = s.original ?: Vehicle(
                name = "", type = s.type, illustrationId = "", bodyColor = "", labelColor = "", createdAt = now, updatedAt = now,
            )
            val vehicle = base.copy(
                name = s.name.trim(), type = s.type, brand = s.brand.clean(), model = s.model.clean(),
                version = s.version.clean(), year = year, plate = s.plate.clean()?.uppercase(),
                vin = s.vin.clean()?.uppercase(), fuelType = s.fuel, displacementCc = s.displacement.toIntOrNull(),
                firstRegistrationDate = s.firstRegistration, purchaseDate = s.purchaseDate,
                purchaseKm = Parse.km(s.purchaseKm), illustrationId = s.illustrationId, bodyColor = s.bodyColor,
                labelColor = s.labelColor, notes = s.notes.clean(),
            )
            val savedId = vehicles.save(vehicle, Parse.km(s.currentKm))
            val plan = inspections.ensure(savedId)
            if (plan is ReminderRules.InspectionPlan.Create) {
                messages.show(R.string.inspection_created, Format.date(plan.dueDate))
            } else {
                messages.show(if (s.isNew) R.string.vehicle_added else R.string.vehicle_saved)
            }
            val ask = plan == ReminderRules.InspectionPlan.AskLast
            _state.update { it.copy(savedId = savedId, askInspection = ask, done = !ask) }
        }
    }

    /** [lastInspection] null significa "Non lo so": la scadenza nasce senza data, da completare a mano. */
    fun answerInspection(lastInspection: LocalDate?) {
        val vehicleId = _state.value.savedId ?: return
        viewModelScope.launch {
            if (lastInspection != null) {
                inspections.createAfter(vehicleId, lastInspection)
            } else {
                inspections.create(vehicleId, null)
            }
            _state.update { it.copy(askInspection = false, done = true) }
        }
    }
}

@Composable
fun VehicleFormScreen(viewModel: VehicleFormViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) {
        val id = s.savedId.takeIf { s.done } ?: return@LaunchedEffect
        if (s.isNew) nav.replace(VehicleRoute(id, tab = if (s.addComponents) TAB_COMPONENTS else 0)) else nav.close()
    }
    FormScaffold(
        title = stringResource(if (s.isNew) R.string.vehicle_new else R.string.vehicle_edit),
        saveLabel = stringResource(if (s.isNew) R.string.vehicle_save_new else R.string.vehicle_save),
        onSave = viewModel::save,
        onClose = nav::back,
        dirty = s.dirty && s.savedId == null,
        saveEnabled = !s.loading && !s.saving,
    ) {
        if (s.loading) return@FormScaffold
        TypePicker(s.type, viewModel::setType)
        Appearance(s, viewModel)
        AppTextField(
            s.name, { v -> viewModel.edit { it.copy(name = v) } }, stringResource(R.string.vehicle_name),
            error = if (s.nameError) stringResource(R.string.vehicle_name_error) else null,
            capitalization = KeyboardCapitalization.Words,
        )
        if (s.isNew) {
            KmField(
                s.currentKm, { v -> viewModel.edit { it.copy(currentKm = v) } },
                label = stringResource(R.string.vehicle_current_km),
            )
        }
        DataSection(s, viewModel)
        RegistrationSection(s, viewModel)
        FormSection(stringResource(R.string.vehicle_section_notes))
        AppTextField(
            s.notes, { v -> viewModel.edit { it.copy(notes = v) } }, stringResource(R.string.field_notes), singleLine = false,
        )
        if (s.isNew) {
            SwitchRow(
                stringResource(R.string.vehicle_add_components), s.addComponents,
                { v -> viewModel.edit { it.copy(addComponents = v) } },
                supporting = stringResource(R.string.vehicle_add_components_hint), horizontalPadding = 0.dp,
            )
        }
    }
    if (s.askInspection) InspectionDialog(viewModel::answerInspection)
}

@Composable
private fun InspectionDialog(onAnswer: (LocalDate?) -> Unit) {
    var date by remember { mutableStateOf<LocalDate?>(null) }
    AlertDialog(
        // La risposta serve per forza: "Non lo so" è la via d'uscita.
        onDismissRequest = { onAnswer(null) },
        title = { Text(stringResource(R.string.inspection_ask_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.inspection_ask_text))
                DateField(date, { date = it }, stringResource(R.string.inspection_ask_date))
            }
        },
        confirmButton = {
            TextButton({ onAnswer(date) }, enabled = date != null) { Text(stringResource(R.string.inspection_ask_confirm)) }
        },
        dismissButton = { TextButton({ onAnswer(null) }) { Text(stringResource(R.string.inspection_ask_unknown)) } },
    )
}

@Composable
private fun DataSection(s: VehicleFormState, viewModel: VehicleFormViewModel) {
    FormSection(stringResource(R.string.vehicle_section_data))
    AppTextField(
        s.brand, { v -> viewModel.edit { it.copy(brand = v) } }, stringResource(R.string.vehicle_brand),
        capitalization = KeyboardCapitalization.Words,
    )
    AppTextField(
        s.model, { v -> viewModel.edit { it.copy(model = v) } }, stringResource(R.string.vehicle_model),
        capitalization = KeyboardCapitalization.Words,
    )
    AppTextField(s.version, { v -> viewModel.edit { it.copy(version = v) } }, stringResource(R.string.vehicle_version))
    AppTextField(
        s.year, { v -> viewModel.edit { it.copy(year = v.filter(Char::isDigit).take(4)) } },
        stringResource(R.string.vehicle_year), keyboardType = KeyboardType.Number,
        error = if (s.yearError) stringResource(R.string.vehicle_year_error) else null,
    )
    AppTextField(
        s.plate, { v -> viewModel.edit { it.copy(plate = v.uppercase()) } }, stringResource(R.string.vehicle_plate),
        capitalization = KeyboardCapitalization.Characters,
    )
    AppTextField(
        s.vin, { v -> viewModel.edit { it.copy(vin = v.uppercase()) } }, stringResource(R.string.vehicle_vin),
        capitalization = KeyboardCapitalization.Characters,
    )
    DropdownField(
        s.fuel, FuelType.entries, { stringResource(it.label) }, { v -> viewModel.edit { it.copy(fuel = v) } },
        stringResource(R.string.vehicle_fuel), allowNone = true,
    )
    AppTextField(
        s.displacement, { v -> viewModel.edit { it.copy(displacement = v.filter(Char::isDigit).take(5)) } },
        stringResource(R.string.vehicle_displacement), keyboardType = KeyboardType.Number,
        suffix = stringResource(R.string.cc_suffix),
    )
}

@Composable
private fun RegistrationSection(s: VehicleFormState, viewModel: VehicleFormViewModel) {
    FormSection(stringResource(R.string.vehicle_section_registration))
    DateField(
        s.firstRegistration, { v -> viewModel.edit { it.copy(firstRegistration = v) } },
        stringResource(R.string.vehicle_first_registration), clearable = true,
        supporting = stringResource(R.string.vehicle_first_registration_hint),
    )
    DateField(
        s.purchaseDate, { v -> viewModel.edit { it.copy(purchaseDate = v) } },
        stringResource(R.string.vehicle_purchase_date), clearable = true,
    )
    KmField(
        s.purchaseKm, { v -> viewModel.edit { it.copy(purchaseKm = v) } },
        label = stringResource(R.string.vehicle_purchase_km), imeAction = ImeAction.Done,
    )
}

@Composable
private fun TypePicker(selected: VehicleType, onSelect: (VehicleType) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VehicleType.entries.forEach { type ->
            val on = type == selected
            Surface(
                Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.medium)
                    .selectable(on, role = Role.RadioButton) { onSelect(type) },
                shape = MaterialTheme.shapes.medium,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AppIcon(type.icon, Modifier.size(32.dp))
                    Text(
                        stringResource(type.label),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun Appearance(s: VehicleFormState, viewModel: VehicleFormViewModel) {
    val context = LocalContext.current
    val ids = remember(s.type) { VehicleArt.idsFor(context, s.type) }
    val body = parseHexColor(s.bodyColor)
    val typeName = stringResource(s.type.label)
    VehicleStage(parseHexColor(s.labelColor), Modifier.fillMaxWidth()) {
        VehicleIllustration(s.illustrationId, body, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
    }
    LazyRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(ids) { i, id ->
            val on = id == s.illustrationId
            val description = stringResource(R.string.vehicle_illustration_n, i + 1, typeName)
            Box(
                Modifier.width(112.dp).clip(controlShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        2.dp,
                        if (on) MaterialTheme.colorScheme.primary else Color.Transparent,
                        controlShape,
                    )
                    .selectable(on, role = Role.RadioButton) { viewModel.edit { it.copy(illustrationId = id) } }
                    .semantics { contentDescription = description }
                    .padding(6.dp),
            ) { VehicleIllustration(id, body, Modifier.fillMaxWidth()) }
        }
    }
    Text(stringResource(R.string.vehicle_body_color), style = MaterialTheme.typography.labelLarge)
    Swatches(
        BodyColors.map { (hex, name) -> hex to stringResource(name) }, s.bodyColor,
    ) { hex -> viewModel.edit { it.copy(bodyColor = hex) } }
    Column {
        Text(stringResource(R.string.vehicle_label_color), style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(R.string.vehicle_label_color_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Swatches(
        LabelPalette.mapIndexed { i, hex -> hex to stringResource(R.string.label_color_n, i + 1) }, s.labelColor,
    ) { hex -> viewModel.edit { it.copy(labelColor = hex) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(colors: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(Modifier.selectableGroup()) {
        colors.forEach { (hex, name) ->
            val color = parseHexColor(hex)
            val on = hex.equals(selected, ignoreCase = true)
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .selectable(on, role = Role.RadioButton) { onSelect(hex) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) {
                        AppIcon(
                            R.drawable.ic_check,
                            Modifier.size(20.dp),
                            tint = if (color.luminance() > 0.4f) Color.Black else Color.White,
                        )
                    }
                }
            }
        }
    }
}

/** Fondo tenue del colore etichetta su cui poggia l'illustrazione. */
@Composable
fun VehicleStage(labelColor: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val tint = labelColor.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surface)
    Box(modifier.clip(MaterialTheme.shapes.medium).background(tint), contentAlignment = Alignment.Center) { content() }
}
