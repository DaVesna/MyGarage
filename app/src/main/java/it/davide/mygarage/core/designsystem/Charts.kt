package it.davide.mygarage.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Serie di un grafico. Il colore segue il significato della serie, non la posizione. */
@Immutable
data class ChartSeries(val name: String, val color: Color, val values: List<Double>)

@Composable
private fun axisLabel() = rememberAxisLabelComponent(
    style = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Barlow, fontSize = 11.sp),
    margins = Insets(2.dp, 4.dp),
    padding = Insets(0.dp, 0.dp),
)

@Composable
private fun marker(text: (Int) -> String): DefaultCartesianMarker = rememberDefaultCartesianMarker(
    label = rememberTextComponent(
        style = TextStyle(
            color = MaterialTheme.colorScheme.inverseOnSurface, fontFamily = Barlow, fontSize = 13.sp,
        ),
        lineCount = 4,
        padding = Insets(10.dp, 6.dp),
        background = rememberShapeComponent(
            Fill(MaterialTheme.colorScheme.inverseSurface), RoundedCornerShape(8.dp),
        ),
    ),
    labelPosition = DefaultCartesianMarker.LabelPosition.AroundPoint,
    valueFormatter = DefaultCartesianMarker.ValueFormatter { _, targets ->
        targets.firstOrNull()?.let { text(it.x.toInt()) }.orEmpty()
    },
)

/** Barre verticali impilate. Toccando una barra compaiono i valori. */
@Composable
fun StackedBarChart(
    labels: List<String>,
    series: List<ChartSeries>,
    format: (Double) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(series) {
        producer.runTransaction { columnModel { series.forEach { series(it.values) } } }
    }
    val max = remember(series) { labels.indices.maxOfOrNull { i -> series.sumOf { it.values[i] } } ?: 0.0 }
    val step = remember(max) { niceStep(max) }
    val surface = MaterialTheme.colorScheme.surface
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProvideVicoTheme(rememberM3VicoTheme()) {
            CartesianChartHost(
                rememberCartesianChart(
                    rememberColumnCartesianLayer(
                        columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                            series.map {
                                rememberLineComponent(
                                    Fill(it.color), 18.dp, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                    strokeFill = Fill(surface), strokeThickness = 1.dp,
                                )
                            },
                        ),
                        columnCollectionSpacing = 6.dp,
                        mergeMode = { ColumnCartesianLayer.MergeMode.Stacked },
                        // Senza valori l'asse parte comunque da zero.
                        rangeProvider = remember(max) {
                            CartesianLayerRangeProvider.fixed(minY = 0.0, maxY = ceil(max.coerceAtLeast(step) / step) * step)
                        },
                    ),
                    startAxis = VerticalAxis.rememberStart(
                        line = null, tick = null, label = axisLabel(),
                        valueFormatter = remember(format) { CartesianValueFormatter { _, v, _ -> format(v) } },
                        itemPlacer = remember(step) { VerticalAxis.ItemPlacer.step({ step }) },
                    ),
                    bottomAxis = HorizontalAxis.rememberBottom(
                        tick = null, guideline = null, label = axisLabel(),
                        valueFormatter = remember(labels) {
                            CartesianValueFormatter { _, v, _ -> labels.getOrNull(v.toInt())?.ifEmpty { " " } ?: " " }
                        },
                    ),
                    marker = marker { i ->
                        labels.getOrNull(i).orEmpty() + series.joinToString("") { "\n${it.name}: ${format(it.values.getOrElse(i) { 0.0 })}" }
                    },
                ),
                producer,
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
                rememberVicoScrollState(scrollEnabled = false),
                rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
                animationSpec = null,
            )
        }
        if (series.size > 1) ChartLegend(series)
    }
}

/** Linea con i punti, per un valore che cambia nel tempo. */
@Composable
fun TrendChart(
    labels: List<String>,
    series: ChartSeries,
    format: (Double) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(series) { producer.runTransaction { lineModel { series(series.values) } } }
    val min = series.values.minOrNull() ?: 0.0
    val max = series.values.maxOrNull() ?: 1.0
    val pad = ((max - min) * 0.25).coerceAtLeast(max * 0.05).coerceAtLeast(0.1)
    val step = niceStep(max - min + 2 * pad)
    val every = (labels.size / 5).coerceAtLeast(1)
    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            rememberCartesianChart(
                rememberLineCartesianLayer(
                    LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = remember(series.color) { LineCartesianLayer.LineFill.single(Fill(series.color)) },
                            pointProvider = LineCartesianLayer.PointProvider.single(
                                LineCartesianLayer.Point(
                                    rememberShapeComponent(
                                        Fill(series.color), RoundedCornerShape(50),
                                        strokeFill = Fill(MaterialTheme.colorScheme.surface), strokeThickness = 2.dp,
                                    ),
                                    10.dp,
                                ),
                            ),
                        ),
                    ),
                    rangeProvider = remember(min, max) {
                        CartesianLayerRangeProvider.fixed(minY = floor((min - pad).coerceAtLeast(0.0) / step) * step, maxY = ceil((max + pad) / step) * step)
                    },
                ),
                startAxis = VerticalAxis.rememberStart(
                    line = null, tick = null, label = axisLabel(),
                    valueFormatter = remember(format) { CartesianValueFormatter { _, v, _ -> format(v) } },
                    itemPlacer = remember(step) { VerticalAxis.ItemPlacer.step({ step }) },
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    tick = null, guideline = null, label = axisLabel(),
                    valueFormatter = remember(labels) {
                        CartesianValueFormatter { _, v, _ -> labels.getOrNull(v.toInt())?.ifEmpty { " " } ?: " " }
                    },
                    itemPlacer = remember(every) { HorizontalAxis.ItemPlacer.aligned(spacing = { every }) },
                ),
                marker = marker { i -> "${labels.getOrNull(i).orEmpty()}\n${format(series.values.getOrElse(i) { 0.0 })}" },
            ),
            producer,
            modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
            rememberVicoScrollState(scrollEnabled = false),
            rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
            animationSpec = null,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartLegend(series: List<ChartSeries>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        series.forEach {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(it.color))
                Spacer(Modifier.width(6.dp))
                Text(it.name, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Barra orizzontale con etichetta e valore: si legge anche senza grafico. */
@Composable
fun HorizontalBarRow(
    label: String,
    value: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium.tabular())
        }
        Box(
            Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(4.dp)).background(color),
            )
        }
    }
}

/** Passo dell'asse con numeri tondi (1, 2, 5 × potenze di dieci): circa quattro tacche. */
internal fun niceStep(range: Double, ticks: Int = 4): Double {
    if (range <= 0) return 1.0
    val raw = range / ticks
    val magnitude = 10.0.pow(floor(log10(raw)))
    val normalized = raw / magnitude
    val nice = when {
        normalized <= 1 -> 1.0
        normalized <= 2 -> 2.0
        normalized <= 5 -> 5.0
        else -> 10.0
    }
    return nice * magnitude
}
