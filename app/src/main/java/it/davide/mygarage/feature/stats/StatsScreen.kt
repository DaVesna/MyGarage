package it.davide.mygarage.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.ComponentRepository
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.RefuelRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ChartSeries
import it.davide.mygarage.core.designsystem.ChipScrollRow
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.HorizontalBarRow
import it.davide.mygarage.core.designsystem.LabelDot
import it.davide.mygarage.core.designsystem.StackedBarChart
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.designsystem.slotLabel
import it.davide.mygarage.core.designsystem.tabular
import it.davide.mygarage.core.domain.ComponentMath
import it.davide.mygarage.core.domain.ComponentUsage
import it.davide.mygarage.core.domain.ConsumptionCalculator
import it.davide.mygarage.core.domain.FuelConsumption
import it.davide.mygarage.core.domain.SpendBucket
import it.davide.mygarage.core.domain.StatsCalculator
import it.davide.mygarage.core.domain.StatsPeriod
import it.davide.mygarage.core.domain.StatsResult
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.feature.component.componentName
import it.davide.mygarage.feature.component.durationText
import it.davide.mygarage.feature.refuel.ConsumptionText
import it.davide.mygarage.feature.vehicle.MenuChip
import it.davide.mygarage.feature.vehicle.StatTile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class DismissedRow(val component: ComponentWithPeriods, val vehicle: Vehicle, val usage: ComponentUsage)

data class StatsState(
    val vehicles: List<Vehicle>,
    val vehicle: Vehicle?,
    val period: StatsPeriod,
    val years: List<Int>,
    val result: StatsResult,
    /** Consumi del periodo, solo con un mezzo selezionato. */
    val consumption: List<FuelConsumption>,
    val dismissed: List<DismissedRow>,
    val unit: ConsumptionUnit,
    val hasData: Boolean,
)

private data class StatsData(
    val vehicles: List<Vehicle>,
    val events: List<EventWithDetails>,
    val refuels: List<RefuelWithKm>,
    val readings: List<OdometerReading>,
    val components: List<ComponentWithPeriods>,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    vehicles: VehicleRepository,
    events: EventRepository,
    refuels: RefuelRepository,
    odometer: OdometerRepository,
    components: ComponentRepository,
    catalog: CatalogRepository,
    settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    val vehicleId = MutableStateFlow<Long?>(null)
    val period = MutableStateFlow<StatsPeriod>(StatsPeriod.Last12Months)

    val state = combine(
        combine(
            vehicles.observeAll(), events.observeAll(), refuels.observeAll(), odometer.observeAll(), components.observeAll(),
            ::StatsData,
        ),
        catalog.typesById, settings.settings, vehicleId, period,
    ) { d, types, s, selectedId, p ->
        val today = clock.today()
        val vehicle = d.vehicles.firstOrNull { it.id == selectedId }
        fun <T> List<T>.mine(id: (T) -> Long) = if (vehicle == null) this else filter { id(it) == vehicle.id }
        val ev = d.events.mine { it.event.vehicleId }
        val rf = d.refuels.mine { it.refuel.vehicleId }
        val rd = d.readings.mine { it.vehicleId }
        val range = p.range(today)
        val byId = d.vehicles.associateBy { it.id }
        val dismissed = d.components.mine { it.component.vehicleId }
            .filter { it.component.status == ComponentStatus.DISMESSO }
            .mapNotNull { c -> byId[c.component.vehicleId]?.let { DismissedRow(c, it, ComponentMath.usage(c.periods, null, today)) } }
            .sortedWith(compareBy({ it.component.component.kind }, { it.component.component.slot }, { -(it.usage.km ?: -1) }))
        val consumption = if (vehicle == null) {
            emptyList()
        } else {
            ConsumptionCalculator.byFuel(rf).map { c ->
                c.copy(segments = c.segments.filter { range == null || it.date in range })
            }.filter { it.segments.isNotEmpty() }
        }
        StatsState(
            vehicles = d.vehicles,
            vehicle = vehicle,
            period = p,
            years = (d.events.map { it.event.date.year } + d.refuels.map { it.refuel.date.year } + d.readings.map { it.date.year } + today.year)
                .distinct().sortedDescending(),
            result = StatsCalculator.compute(ev, rf, rd.groupBy { it.vehicleId }, { types[it]?.category }, p, today),
            consumption = consumption,
            dismissed = dismissed,
            unit = s.consumptionUnit,
            hasData = d.events.isNotEmpty() || d.refuels.isNotEmpty() || d.readings.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun StatsScreen(viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.nav_stats)) },
    ) { padding ->
        val s = state ?: return@Scaffold
        if (!s.hasData) {
            EmptyState(R.drawable.ic_bar_chart, stringResource(R.string.stats_empty), Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Selectors(s, { viewModel.vehicleId.value = it }, { viewModel.period.value = it })
            Indicators(s)
            SpendSection(s)
            CategorySection(s)
            KmYearSection(s)
            ComponentsSection(s)
        }
    }
}

@Composable
private fun Selectors(s: StatsState, onVehicle: (Long?) -> Unit, onPeriod: (StatsPeriod) -> Unit) {
    Column {
        ChipScrollRow {
            FilterChip(
                s.vehicle == null, { onVehicle(null) }, { Text(stringResource(R.string.stats_all_vehicles)) },
                shape = controlShape,
            )
            s.vehicles.forEach { v ->
                FilterChip(
                    v.id == s.vehicle?.id, { onVehicle(v.id) }, { Text(v.name) }, shape = controlShape,
                    leadingIcon = { LabelDot(parseHexColor(v.labelColor), size = 12.dp) },
                )
            }
        }
        ChipScrollRow {
            FilterChip(
                s.period == StatsPeriod.Last12Months, { onPeriod(StatsPeriod.Last12Months) },
                { Text(stringResource(R.string.stats_last_12)) }, shape = controlShape,
            )
            MenuChip(
                stringResource(R.string.filter_year), (s.period as? StatsPeriod.Year)?.year, s.years, { it.toString() },
                showAll = false,
            ) { y -> if (y != null) onPeriod(StatsPeriod.Year(y)) }
            FilterChip(
                s.period == StatsPeriod.All, { onPeriod(StatsPeriod.All) }, { Text(stringResource(R.string.stats_all_time)) },
                shape = controlShape,
            )
        }
    }
}

@Composable
private fun Indicators(s: StatsState) {
    val res = LocalResources.current
    val r = s.result
    val missing = stringResource(R.string.value_missing)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                stringResource(R.string.overview_km), r.km?.let { Format.km(it.km) } ?: missing, Modifier.weight(1f),
                note = when {
                    r.km == null -> stringResource(R.string.km_need_two)
                    r.km.partial -> stringResource(R.string.period_partial)
                    else -> null
                },
            )
            StatTile(stringResource(R.string.stats_total), Format.money(r.totalCents), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                stringResource(R.string.stats_cost_per_km),
                r.costPerKmCents?.let { stringResource(R.string.stats_euro_per_km, Format.decimal(it / 100, 2)) } ?: missing,
                Modifier.weight(1f),
                note = if (r.costPerKmCents == null) stringResource(R.string.stats_cost_need) else null,
            )
            if (s.vehicle != null) {
                val main = s.consumption.maxByOrNull { it.segments.size }
                StatTile(
                    stringResource(R.string.fuel_average),
                    main?.averageKmPerUnit?.let { ConsumptionText.format(res, it, main.fuel.unit, s.unit) } ?: missing,
                    Modifier.weight(1f),
                    note = when {
                        main == null -> stringResource(R.string.fuel_need_two)
                        s.consumption.size > 1 -> stringResource(R.string.stats_indicative, stringResource(main.fuel.label))
                        else -> null
                    },
                )
            }
        }
    }
}

@Composable
private fun StatsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Muted(text: Int) = Text(
    stringResource(text),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Importi sull'asse: senza decimali, perché lì servono solo gli ordini di grandezza. */
private fun axisMoney(euro: Double): String = "${Format.decimal(euro, 0)} €"

private fun bucketLabel(b: SpendBucket): String =
    b.month?.let { Format.monthShort(LocalDate.of(b.year, it, 1)) } ?: b.year.toString()

@Composable
private fun SpendSection(s: StatsState) {
    val maintenance = stringResource(R.string.stats_maintenance)
    val fuel = stringResource(R.string.stats_fuel)
    val cMaintenance = MaterialTheme.colorScheme.primary
    val cFuel = MaterialTheme.colorScheme.tertiary
    var table by rememberSaveable { mutableStateOf(false) }
    StatsCard(stringResource(R.string.stats_spend_time)) {
        val buckets = s.result.spend
        if (buckets.none { it.total > 0 }) {
            Muted(R.string.stats_spend_empty)
            return@StatsCard
        }
        val labels = remember(buckets) { buckets.map(::bucketLabel) }
        val series = remember(buckets, cMaintenance, cFuel, maintenance, fuel) {
            listOf(
                ChartSeries(maintenance, cMaintenance, buckets.map { it.maintenanceCents / 100.0 }),
                ChartSeries(fuel, cFuel, buckets.map { it.fuelCents / 100.0 }),
            )
        }
        val description = stringResource(
            R.string.stats_spend_description, Format.money(s.result.maintenanceCents), Format.money(s.result.fuelCents),
        )
        StackedBarChart(labels, series, ::axisMoney, description)
        TextButton({ table = !table }) {
            Text(stringResource(if (table) R.string.stats_hide_table else R.string.stats_show_table))
        }
        if (table) SpendTable(buckets, maintenance, fuel)
    }
}

@Composable
private fun SpendTable(buckets: List<SpendBucket>, maintenance: String, fuel: String) {
    @Composable
    fun line(a: String, b: String, c: String, header: Boolean = false) {
        val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium.tabular()
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(a, Modifier.weight(1f), style = style)
            Text(b, Modifier.weight(1f), style = style, textAlign = TextAlign.End)
            Text(c, Modifier.weight(1f), style = style, textAlign = TextAlign.End)
        }
    }
    Column {
        line("", maintenance, fuel, header = true)
        buckets.filter { it.total > 0 }.forEach { b ->
            ThinDivider()
            line(
                b.month?.let { Format.monthShort(LocalDate.of(b.year, it, 1)) + " " + b.year } ?: b.year.toString(),
                Format.money(b.maintenanceCents), Format.money(b.fuelCents),
            )
        }
    }
}

@Composable
private fun CategorySection(s: StatsState) {
    StatsCard(stringResource(R.string.stats_by_category)) {
        val rows = s.result.byCategory
        if (rows.isEmpty()) {
            Muted(R.string.stats_category_empty)
            return@StatsCard
        }
        val max = rows.maxOf { it.cents }.coerceAtLeast(1)
        rows.forEach { row ->
            HorizontalBarRow(
                stringResource(row.category?.label ?: R.string.category_unassigned),
                Format.money(row.cents),
                row.cents.toFloat() / max,
                if (row.category == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun KmYearSection(s: StatsState) {
    StatsCard(stringResource(R.string.stats_km_year)) {
        val years = s.result.kmPerYear
        if (years.isEmpty()) {
            Muted(R.string.km_need_two)
            return@StatsCard
        }
        val max = years.values.max().coerceAtLeast(1)
        years.toList().sortedByDescending { it.first }.forEach { (year, km) ->
            HorizontalBarRow(
                year.toString(), Format.km(km), km.toFloat() / max, MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ComponentsSection(s: StatsState) {
    StatsCard(stringResource(R.string.stats_components)) {
        if (s.dismissed.isEmpty()) {
            Muted(R.string.stats_components_empty)
            return@StatsCard
        }
        s.dismissed.forEachIndexed { i, row ->
            if (i > 0) ThinDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(componentName(row.component), style = MaterialTheme.typography.bodyMedium)
                    val slot = slotLabel(row.component.component.kind, row.component.component.slot)
                    Text(
                        if (s.vehicle == null) "$slot · ${row.vehicle.name}" else slot,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column {
                    Text(
                        row.usage.km?.let { Format.km(it) } ?: stringResource(R.string.value_missing),
                        Modifier.fillMaxWidth(0.4f), style = MaterialTheme.typography.bodyMedium.tabular(),
                        textAlign = TextAlign.End,
                    )
                    row.usage.months?.let {
                        Text(
                            durationText(it), Modifier.fillMaxWidth(0.4f), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End,
                        )
                    }
                }
            }
        }
    }
}
