package it.davide.mygarage.feature.vehicle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.tabular
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.feature.reminder.ReminderItem
import it.davide.mygarage.feature.reminder.ReminderRow
import it.davide.mygarage.feature.reminder.ReminderText
import java.time.LocalDate

fun LazyListScope.overviewTab(
    s: VehicleDetailState,
    onReminder: (Long) -> Unit,
    onEvent: (Long) -> Unit,
    onTab: (Int) -> Unit,
) {
    if (s.reminders.isEmpty() && s.events.isEmpty() && s.refuels.isEmpty()) {
        item { EmptyState(R.drawable.ic_event, stringResource(R.string.overview_empty)) }
        return
    }
    val upcoming = s.activeReminders.take(3)
    if (upcoming.isNotEmpty()) {
        item { OverviewTitle(R.string.overview_upcoming, s.activeReminders.size > 3) { onTab(TAB_REMINDERS) } }
        items(upcoming, key = { "o${it.reminder.id}" }) { item ->
            ReminderRow(item, s.today, { onReminder(item.reminder.id) })
            ThinDivider(Modifier.padding(start = 56.dp))
        }
    }
    val works = s.activeReminders
        .filter { it.reminder.kind.hasKm && it.reminder.dueKm != null }
        .sortedBy { it.state.kmLeft ?: Int.MAX_VALUE }
    if (works.isNotEmpty()) {
        item { OverviewTitle(R.string.overview_works) }
        item { Works(s, works) }
    }
    val last = s.events.take(3)
    if (last.isNotEmpty()) {
        item { OverviewTitle(R.string.overview_last_events, s.events.size > 3) { onTab(TAB_HISTORY) } }
        items(last, key = { "l${it.event.id}" }) { e -> EventRow(e, s.types, { onEvent(e.event.id) }) }
    }
    item { OverviewTitle(R.string.overview_year, year = s.today.year) }
    item { YearTiles(s) }
}

@Composable
private fun OverviewTitle(title: Int, showAll: Boolean = false, year: Int? = null, onAll: () -> Unit = {}) {
    SectionTitle(
        if (year != null) stringResource(title, year) else stringResource(title),
        Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp),
        action = if (showAll) {
            { TextButton(onAll) { Text(stringResource(R.string.show_all)) } }
        } else {
            null
        },
    )
}

/** "Ultimo dato: 38.200 km il 12 ott. Cambio olio tra 800 km, gioco valvole tra 1.800 km." */
@Composable
private fun Works(s: VehicleDetailState, works: List<ReminderItem>) {
    val res = LocalResources.current
    val last = s.last
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (last != null) {
                    stringResource(
                        R.string.km_last_known, Format.integer(last.km), Format.dateShort(last.date, s.today),
                    )
                } else {
                    stringResource(R.string.works_no_km)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            works.forEach { w ->
                val left = w.state.kmLeft
                val detail = when {
                    left == null -> res.getString(R.string.km_due_at, Format.integer(w.reminder.dueKm!!))
                    left > 0 -> res.getString(R.string.works_in_km, Format.integer(left))
                    else -> ReminderText.km(res, left)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(w.reminder.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        detail.replaceFirstChar { it.lowercase() },
                        style = MaterialTheme.typography.bodyLarge.tabular(),
                    )
                }
            }
        }
    }
}

@Composable
private fun YearTiles(s: VehicleDetailState) {
    val year = s.today.year
    val spend = s.events.filter { it.event.date.year == year }.sumOf { it.costCents ?: 0 } +
        s.refuels.filter { it.refuel.date.year == year }.sumOf { it.refuel.totalCents }
    val km = OdometerMath.kmInPeriod(s.readings, LocalDate.of(year, 1, 1), s.today)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatTile(stringResource(R.string.overview_spend), Format.money(spend), Modifier.weight(1f))
        StatTile(
            stringResource(R.string.overview_km),
            km?.let { Format.km(it.km) } ?: stringResource(R.string.value_missing),
            Modifier.weight(1f),
            note = when {
                km == null -> stringResource(R.string.km_need_two)
                km.partial -> stringResource(R.string.period_partial)
                else -> null
            },
        )
    }
}

/** Riquadro con un'etichetta, un numero grande e una nota facoltativa. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, note: String? = null) {
    Surface(
        modifier.fillMaxHeight(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge.tabular())
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
