package it.davide.mygarage.feature.refuel

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.RefuelRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.AutocompleteField
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.DecimalField
import it.davide.mygarage.core.designsystem.FormScaffold
import it.davide.mygarage.core.designsystem.FormSection
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.SwitchRow
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.domain.KmConflict
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.core.domain.RefuelMath
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.compatibleFuels
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.RefuelFormRoute
import it.davide.mygarage.feature.vehicle.KmConflictDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** I tre valori legati tra loro; gli ultimi due scritti determinano il terzo. */
enum class RefuelField { QUANTITY, PRICE, TOTAL }

data class RefuelFormState(
    val loading: Boolean = true,
    val existing: Refuel? = null,
    val vehicle: Vehicle? = null,
    val fuels: List<Fuel> = emptyList(),
    val fuel: Fuel = Fuel.BENZINA,
    val date: LocalDate = LocalDate.now(),
    val km: String = "",
    val lastKm: Int? = null,
    val quantity: String = "",
    val price: String = "",
    val total: String = "",
    /** Ordine di scrittura: il campo calcolato è quello toccato per ultimo da più tempo. */
    val order: List<RefuelField> = emptyList(),
    val isFull: Boolean = true,
    val missedPrevious: Boolean = false,
    val station: String = "",
    val notes: String = "",
    val kmError: Boolean = false,
    val valuesError: Boolean = false,
    val conflicts: List<KmConflict> = emptyList(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    /** Campo calcolato dall'app, se due valori su tre sono noti. */
    val computed: RefuelField? get() = RefuelFields.computed(order)
}

object RefuelFields {
    fun computed(order: List<RefuelField>): RefuelField? =
        if (order.size < 2) null else RefuelField.entries.first { it !in order.takeLast(2) }

    /** Ricalcola il terzo valore; se manca qualcosa lascia tutto com'è. */
    fun recompute(s: RefuelFormState): RefuelFormState {
        val quantity = Parse.milli(s.quantity)
        val price = Parse.milli(s.price)
        val total = Parse.cents(s.total)
        return when (s.computed) {
            RefuelField.TOTAL -> s.copy(
                total = if (quantity != null && price != null) Parse.centsToInput(RefuelMath.total(quantity, price)) else s.total,
            )
            RefuelField.QUANTITY -> s.copy(
                quantity = if (total != null && price != null) {
                    Parse.milliToInput(RefuelMath.quantity(total, price))
                } else {
                    s.quantity
                },
            )
            RefuelField.PRICE -> s.copy(
                price = if (total != null && quantity != null) {
                    Parse.milliToInput(RefuelMath.price(total, quantity), 3)
                } else {
                    s.price
                },
            )
            null -> s
        }
    }

    fun touch(order: List<RefuelField>, field: RefuelField, empty: Boolean): List<RefuelField> =
        if (empty) order - field else (order - field) + field
}

@HiltViewModel
class RefuelFormViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val vehicles: VehicleRepository,
    private val refuels: RefuelRepository,
    private val odometer: OdometerRepository,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<RefuelFormRoute>()
    private val _state = MutableStateFlow(RefuelFormState())
    val state = _state.asStateFlow()
    val stations = refuels.stations().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val existing = if (route.refuelId != 0L) refuels.get(route.refuelId) else null
            val vehicle = vehicles.get(route.vehicleId)
            val lastKm = odometer.last(route.vehicleId)?.km
            val compatible = vehicle?.fuelType.compatibleFuels()
            if (existing != null) {
                val r = existing.refuel
                _state.value = RefuelFormState(
                    loading = false, existing = r, vehicle = vehicle, fuels = (compatible + r.fuel).distinct(),
                    fuel = r.fuel, date = r.date, km = existing.km?.toString().orEmpty(), lastKm = lastKm,
                    quantity = Parse.milliToInput(r.quantityMilli), price = Parse.milliToInput(r.unitPriceMilli, 3),
                    total = Parse.centsToInput(r.totalCents),
                    order = listOf(RefuelField.TOTAL, RefuelField.PRICE, RefuelField.QUANTITY), isFull = r.isFull,
                    missedPrevious = r.missedPrevious, station = r.station.orEmpty(), notes = r.notes.orEmpty(),
                )
            } else {
                // Il carburante dell'ultima volta è la scelta più probabile.
                val lastFuel = refuels.observe(route.vehicleId).first().firstOrNull()?.refuel?.fuel
                _state.value = RefuelFormState(
                    loading = false, vehicle = vehicle, fuels = compatible,
                    fuel = lastFuel?.takeIf { it in compatible } ?: compatible.first(),
                    date = route.date?.let(LocalDate::parse) ?: clock.today(), lastKm = lastKm,
                )
            }
        }
    }

    fun edit(transform: (RefuelFormState) -> RefuelFormState) =
        _state.update { transform(it).copy(dirty = true, kmError = false, valuesError = false) }

    fun setValue(field: RefuelField, text: String) = edit { s ->
        val written = when (field) {
            RefuelField.QUANTITY -> s.copy(quantity = text)
            RefuelField.PRICE -> s.copy(price = text)
            RefuelField.TOTAL -> s.copy(total = text)
        }
        RefuelFields.recompute(written.copy(order = RefuelFields.touch(s.order, field, text.isBlank())))
    }

    fun dismissConflicts() = _state.update { it.copy(conflicts = emptyList()) }

    fun save(force: Boolean = false) {
        val s = _state.value
        val km = Parse.km(s.km)
        val quantity = Parse.milli(s.quantity)?.takeIf { it > 0 }
        val price = Parse.milli(s.price)?.takeIf { it > 0 }
        val total = Parse.cents(s.total)?.takeIf { it > 0 }
        val incomplete = quantity == null || price == null || total == null
        if (km == null || incomplete) {
            _state.update { it.copy(kmError = km == null, valuesError = incomplete) }
            return
        }
        if (s.saving) return
        viewModelScope.launch {
            val conflicts = if (force) {
                emptyList()
            } else {
                OdometerMath.conflicts(odometer.list(route.vehicleId), s.date, km, s.existing?.odometerReadingId)
            }
            if (conflicts.isNotEmpty()) {
                _state.update { it.copy(conflicts = conflicts) }
                return@launch
            }
            _state.update { it.copy(saving = true, conflicts = emptyList()) }
            refuels.save(
                Refuel(
                    id = s.existing?.id ?: 0, vehicleId = route.vehicleId, date = s.date,
                    odometerReadingId = s.existing?.odometerReadingId, fuel = s.fuel, quantityMilli = quantity,
                    unit = s.fuel.unit, unitPriceMilli = price, totalCents = total, isFull = s.isFull,
                    missedPrevious = s.missedPrevious, station = s.station.trim().ifEmpty { null },
                    notes = s.notes.trim().ifEmpty { null },
                ),
                km,
            )
            messages.show(if (s.existing == null) R.string.refuel_registered else R.string.refuel_saved)
            _state.update { it.copy(done = true, dirty = false) }
        }
    }

    fun delete() {
        val r = _state.value.existing ?: return
        viewModelScope.launch {
            refuels.delete(r.id)
            messages.show(R.string.refuel_deleted)
            _state.update { it.copy(done = true, dirty = false) }
        }
    }
}

@Composable
fun RefuelFormScreen(viewModel: RefuelFormViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    var deleting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.done) { if (s.done) nav.close() }
    FormScaffold(
        title = stringResource(if (s.existing == null) R.string.refuel_new else R.string.refuel_edit),
        saveLabel = stringResource(if (s.existing == null) R.string.refuel_register else R.string.refuel_save),
        onSave = { viewModel.save() },
        onClose = nav::back,
        dirty = s.dirty,
        saveEnabled = !s.loading && !s.saving,
        actions = {
            if (s.existing != null) AppIconButton(R.drawable.ic_delete, stringResource(R.string.delete), { deleting = true })
        },
    ) {
        if (s.loading) return@FormScaffold
        s.vehicle?.let { Text(it.name, style = MaterialTheme.typography.titleMedium) }
        DateField(
            s.date, { v -> if (v != null) viewModel.edit { it.copy(date = v) } }, stringResource(R.string.field_date),
        )
        KmField(
            s.km, { v -> viewModel.edit { it.copy(km = v) } },
            error = if (s.kmError) stringResource(R.string.refuel_km_error) else null,
            supporting = s.lastKm?.let { stringResource(R.string.reminder_last_km, Format.integer(it)) },
        )
        if (s.fuels.size > 1) {
            ChoiceChips(
                s.fuels, s.fuel, { stringResource(it.label) }, { v -> if (v != null) viewModel.edit { it.copy(fuel = v) } },
            )
        }
        Values(s, viewModel)
        SwitchRow(
            stringResource(R.string.refuel_full), s.isFull, { v -> viewModel.edit { it.copy(isFull = v) } },
            supporting = stringResource(R.string.refuel_full_hint),
            horizontalPadding = 0.dp,
        )
        SwitchRow(
            stringResource(R.string.refuel_missed), s.missedPrevious,
            { v -> viewModel.edit { it.copy(missedPrevious = v) } },
            supporting = stringResource(R.string.refuel_missed_hint),
            horizontalPadding = 0.dp,
        )
        AutocompleteField(
            s.station, { v -> viewModel.edit { it.copy(station = v) } }, stations, stringResource(R.string.refuel_station),
        )
        AppTextField(
            s.notes, { v -> viewModel.edit { it.copy(notes = v) } }, stringResource(R.string.field_notes), singleLine = false,
        )
    }
    if (s.conflicts.isNotEmpty()) {
        KmConflictDialog(s.conflicts, { viewModel.save(force = true) }, viewModel::dismissConflicts)
    }
    if (deleting) {
        ConfirmDialog(
            title = stringResource(R.string.refuel_delete_title),
            text = stringResource(R.string.refuel_delete_text),
            confirmLabel = stringResource(R.string.refuel_delete_confirm),
            destructive = true,
            onConfirm = {
                deleting = false
                viewModel.delete()
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun Values(s: RefuelFormState, viewModel: RefuelFormViewModel) {
    FormSection(stringResource(R.string.refuel_section_values))
    val unit = stringResource(s.fuel.unit.label)
    val auto = stringResource(R.string.refuel_computed)
    DecimalField(
        s.quantity, { viewModel.setValue(RefuelField.QUANTITY, it) }, stringResource(R.string.refuel_quantity), suffix = unit,
        supporting = auto.takeIf { s.computed == RefuelField.QUANTITY && s.quantity.isNotBlank() },
    )
    DecimalField(
        s.price, { viewModel.setValue(RefuelField.PRICE, it) }, stringResource(R.string.refuel_price, unit),
        supporting = auto.takeIf { s.computed == RefuelField.PRICE && s.price.isNotBlank() },
    )
    DecimalField(
        s.total, { viewModel.setValue(RefuelField.TOTAL, it) }, stringResource(R.string.refuel_total),
        error = if (s.valuesError) stringResource(R.string.refuel_values_error) else null,
        supporting = auto.takeIf { s.computed == RefuelField.TOTAL && s.total.isNotBlank() },
    )
}
