package it.davide.mygarage.feature.refuel

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.designsystem.ChartSeries
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.TrendChart
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.domain.ConsumptionCalculator
import it.davide.mygarage.core.domain.FuelConsumption
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.isBifuel
import it.davide.mygarage.feature.vehicle.RefuelRow
import it.davide.mygarage.feature.vehicle.StatTile
import it.davide.mygarage.feature.vehicle.VehicleDetailState

/** Consumo formattato con la sua unità: "18,5 km/l", "5,4 l/100 km", "22,1 km/kg", "15,0 kWh/100 km". */
object ConsumptionText {
    fun unitLabel(res: Resources, fuelUnit: FuelUnit, unit: ConsumptionUnit): String = res.getString(
        when (fuelUnit) {
            FuelUnit.KG -> R.string.unit_km_kg
            FuelUnit.KWH -> R.string.unit_kwh_100km
            FuelUnit.L -> if (unit == ConsumptionUnit.KM_L) R.string.unit_km_l else R.string.unit_l_100km
        },
    )

    fun format(res: Resources, kmPerUnit: Double, fuelUnit: FuelUnit, unit: ConsumptionUnit): String {
        val value = ConsumptionCalculator.displayValue(kmPerUnit, fuelUnit, unit)
        return "${Format.decimal(value, 1)} ${unitLabel(res, fuelUnit, unit)}"
    }
}

fun LazyListScope.fuelTab(s: VehicleDetailState, onRefuel: (Long) -> Unit) {
    if (s.refuels.isEmpty()) {
        item { EmptyState(R.drawable.ic_local_gas_station, stringResource(R.string.fuel_empty)) }
        return
    }
    val byFuel = ConsumptionCalculator.byFuel(s.refuels)
    item { Summary(s, byFuel) }
    if (s.vehicle.fuelType.isBifuel || byFuel.size > 1) {
        item {
            Notice(stringResource(R.string.fuel_bifuel_notice), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
    byFuel.filter { it.segments.size >= 2 }.forEach { c ->
        item(key = "chart${c.fuel}") { ConsumptionChart(c, s.settings.consumptionUnit, byFuel.size > 1) }
    }
    item { SectionTitle(stringResource(R.string.fuel_list), Modifier.padding(start = 16.dp, top = 12.dp)) }
    items(s.refuels, key = { "r${it.refuel.id}" }) { r -> RefuelRow(r, { onRefuel(r.refuel.id) }) }
}

@Composable
private fun Summary(s: VehicleDetailState, byFuel: List<FuelConsumption>) {
    val res = LocalResources.current
    val year = s.today.year
    val spend = s.refuels.filter { it.refuel.date.year == year }.sumOf { it.refuel.totalCents }
    val unit = s.settings.consumptionUnit
    Column(
        Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        byFuel.forEach { c ->
            val suffix = if (byFuel.size > 1) ", ${stringResource(c.fuel.label)}" else ""
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatTile(
                    stringResource(R.string.fuel_average) + suffix,
                    c.averageKmPerUnit?.let { ConsumptionText.format(res, it, c.fuel.unit, unit) }
                        ?: stringResource(R.string.value_missing),
                    Modifier.weight(1f),
                    note = if (c.segments.isEmpty()) stringResource(R.string.fuel_need_two) else null,
                )
                StatTile(
                    stringResource(R.string.fuel_last) + suffix,
                    c.last?.let { ConsumptionText.format(res, it.kmPerUnit, c.fuel.unit, unit) }
                        ?: stringResource(R.string.value_missing),
                    Modifier.weight(1f),
                    note = c.last?.let { Format.date(it.date) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            StatTile(stringResource(R.string.fuel_spend_year, year), Format.money(spend), Modifier.weight(1f))
        }
    }
}

@Composable
private fun ConsumptionChart(c: FuelConsumption, unit: ConsumptionUnit, showFuel: Boolean) {
    val res = LocalResources.current
    val title = stringResource(R.string.fuel_chart) + if (showFuel) ", ${stringResource(c.fuel.label)}" else ""
    val unitLabel = ConsumptionText.unitLabel(res, c.fuel.unit, unit)
    val segments = c.segments.takeLast(MAX_POINTS)
    val color = MaterialTheme.colorScheme.primary
    val series = remember(segments, unit, color) {
        ChartSeries(title, color, segments.map { ConsumptionCalculator.displayValue(it.kmPerUnit, c.fuel.unit, unit) })
    }
    val labels = remember(segments) { segments.map { "${it.date.dayOfMonth}/${it.date.monthValue}" } }
    val description = stringResource(
        R.string.fuel_chart_description, title, segments.size,
        ConsumptionText.format(res, segments.last().kmPerUnit, c.fuel.unit, unit),
    )
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$title, $unitLabel", style = MaterialTheme.typography.titleSmall)
            TrendChart(labels, series, { Format.decimal(it, 1) }, description)
        }
    }
}

private const val MAX_POINTS = 20
