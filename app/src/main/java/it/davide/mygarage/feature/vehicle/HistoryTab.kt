package it.davide.mygarage.feature.vehicle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.ChipScrollRow
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.tabular
import it.davide.mygarage.core.domain.catalog.CatalogSearch
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.feature.event.eventCategory
import it.davide.mygarage.feature.event.eventTitle
import java.time.LocalDate

data class HistoryFilter(
    val query: String = "",
    val category: Category? = null,
    val year: Int? = null,
    val execution: Execution? = null,
    val showRefuels: Boolean = false,
) {
    val isActive: Boolean get() = query.isNotBlank() || category != null || year != null || execution != null
}

/** Riga della timeline: intestazioni di anno e mese, interventi e rifornimenti. */
sealed interface HistoryEntry {
    val key: String

    data class Year(val year: Int) : HistoryEntry {
        override val key get() = "y$year"
    }

    data class Month(val date: LocalDate) : HistoryEntry {
        override val key get() = "m${date.year}-${date.monthValue}"
    }

    data class Event(val event: EventWithDetails) : HistoryEntry {
        override val key get() = "e${event.event.id}"
    }

    data class Fuel(val refuel: RefuelWithKm) : HistoryEntry {
        override val key get() = "f${refuel.refuel.id}"
    }
}

object HistoryFilters {
    /** La ricerca copre titolo, voci, ricambi, officina e note. */
    fun matches(e: EventWithDetails, types: Map<Long, InterventionInfo>, f: HistoryFilter): Boolean {
        if (f.year != null && e.event.date.year != f.year) return false
        if (f.execution != null && e.event.execution != f.execution) return false
        if (f.category != null && e.items.none { types[it.interventionTypeId]?.category == f.category }) return false
        val q = CatalogSearch.normalize(f.query)
        if (q.isEmpty()) return true
        val text = buildList {
            add(e.event.title)
            add(e.event.workshopName)
            add(e.event.notes)
            e.items.forEach {
                add(types[it.interventionTypeId]?.name)
                add(it.partLabel)
                add(it.notes)
            }
        }.filterNotNull().joinToString(" ")
        val normalized = CatalogSearch.normalize(text)
        return q.split(' ').all { it in normalized }
    }

    fun entries(
        events: List<EventWithDetails>,
        refuels: List<RefuelWithKm>,
        types: Map<Long, InterventionInfo>,
        f: HistoryFilter,
    ): List<HistoryEntry> {
        val rows = buildList<Pair<LocalDate, HistoryEntry>> {
            events.filter { matches(it, types, f) }.forEach { add(it.event.date to HistoryEntry.Event(it)) }
            // I rifornimenti non hanno categoria, officina né voci: i filtri che li riguardano li nascondono.
            if (f.showRefuels && f.category == null && f.execution == null && f.query.isBlank()) {
                refuels.filter { f.year == null || it.refuel.date.year == f.year }
                    .forEach { add(it.refuel.date to HistoryEntry.Fuel(it)) }
            }
        }.sortedByDescending { it.first }
        return buildList {
            var last: LocalDate? = null
            rows.forEach { (date, entry) ->
                if (last?.year != date.year) add(HistoryEntry.Year(date.year))
                if (last == null || last.year != date.year || last.month != date.month) add(HistoryEntry.Month(date))
                add(entry)
                last = date
            }
        }
    }
}

fun LazyListScope.historyTab(
    s: VehicleDetailState,
    filter: HistoryFilter,
    entries: List<HistoryEntry>,
    onFilter: (HistoryFilter) -> Unit,
    onEvent: (Long) -> Unit,
    onRefuel: (Long) -> Unit,
) {
    if (s.events.isEmpty() && s.refuels.isEmpty()) {
        item { EmptyState(R.drawable.ic_build, stringResource(R.string.history_empty)) }
        return
    }
    item(key = "filters") { HistoryFiltersBar(s, filter, onFilter) }
    if (entries.isEmpty()) {
        item {
            Text(
                stringResource(if (filter.isActive) R.string.history_no_results else R.string.history_empty),
                Modifier.fillMaxWidth().padding(32.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    entries.forEach { entry ->
        item(key = entry.key) {
            when (entry) {
                is HistoryEntry.Year -> Text(
                    entry.year.toString(),
                    Modifier.padding(start = 16.dp, top = 16.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                is HistoryEntry.Month -> Text(
                    Format.monthName(entry.date).replaceFirstChar { it.uppercase() },
                    Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                is HistoryEntry.Event -> EventRow(entry.event, s.types, { onEvent(entry.event.event.id) })
                is HistoryEntry.Fuel -> RefuelRow(entry.refuel, { onRefuel(entry.refuel.refuel.id) })
            }
        }
    }
}

@Composable
private fun HistoryFiltersBar(s: VehicleDetailState, f: HistoryFilter, onFilter: (HistoryFilter) -> Unit) {
    val categories = remember(s.events, s.types) {
        s.events.flatMap { e -> e.items.mapNotNull { s.types[it.interventionTypeId]?.category } }.distinct().sorted()
    }
    val years = remember(s.events, s.refuels) {
        (s.events.map { it.event.date.year } + s.refuels.map { it.refuel.date.year }).distinct().sortedDescending()
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = f.query,
            onValueChange = { onFilter(f.copy(query = it)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.history_search)) },
            leadingIcon = { AppIcon(R.drawable.ic_search) },
            trailingIcon = if (f.query.isNotEmpty()) {
                { AppIconButton(R.drawable.ic_close, stringResource(R.string.clear_value), { onFilter(f.copy(query = "")) }) }
            } else {
                null
            },
            singleLine = true,
            shape = controlShape,
        )
        ChipScrollRow {
            MenuChip(
                stringResource(R.string.filter_category), f.category, categories, { stringResource(it.label) },
            ) { onFilter(f.copy(category = it)) }
            MenuChip(stringResource(R.string.filter_year), f.year, years, { it.toString() }) { onFilter(f.copy(year = it)) }
            MenuChip(
                stringResource(R.string.filter_execution), f.execution, Execution.entries, { stringResource(it.label) },
            ) { onFilter(f.copy(execution = it)) }
            FilterChip(
                f.showRefuels, { onFilter(f.copy(showRefuels = !f.showRefuels)) },
                { Text(stringResource(R.string.filter_refuels)) }, shape = controlShape,
            )
        }
    }
}

/** Chip che apre un menu: mostra il valore scelto, oppure il nome del filtro. */
@Composable
fun <T> MenuChip(
    name: String,
    selected: T?,
    options: List<T>,
    label: @Composable (T) -> String,
    showAll: Boolean = true,
    onSelect: (T?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(selected?.let { label(it) } ?: name) },
            trailingIcon = { AppIcon(R.drawable.ic_expand_more, Modifier.size(18.dp)) },
            shape = controlShape,
        )
        DropdownMenu(open, { open = false }) {
            if (showAll) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.filter_all)) },
                    onClick = {
                        onSelect(null)
                        open = false
                    },
                )
            }
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(label(o)) },
                    onClick = {
                        onSelect(o)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
fun EventRow(
    e: EventWithDetails,
    types: Map<Long, InterventionInfo>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = eventCategory(e, types) ?: Category.CONTROLLI
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(category.icon, Modifier.size(24.dp), stringResource(category.label), MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(eventTitle(e, types), style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(Format.date(e.event.date), e.km?.let { Format.km(it) }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (e.attachments.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        AppIcon(
                            R.drawable.ic_attach_file, Modifier.size(16.dp), stringResource(R.string.has_attachments),
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            e.costCents?.let {
                Spacer(Modifier.width(8.dp))
                Text(Format.money(it), style = MaterialTheme.typography.bodyLarge.tabular())
            }
        }
        ThinDivider(Modifier.padding(start = 56.dp))
    }
}

@Composable
fun RefuelRow(r: RefuelWithKm, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val f = r.refuel
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                R.drawable.ic_local_gas_station, Modifier.size(24.dp), stringResource(R.string.fab_refuel),
                MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val quantity = "${Format.quantity(f.quantityMilli)} ${stringResource(f.unit.label)}"
                Text("${stringResource(f.fuel.label)}, $quantity", style = MaterialTheme.typography.bodyLarge)
                val full = if (f.isFull) null else stringResource(R.string.refuel_partial)
                Text(
                    listOfNotNull(Format.date(f.date), r.km?.let { Format.km(it) }, full).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(Format.money(f.totalCents), style = MaterialTheme.typography.bodyLarge.tabular())
        }
        ThinDivider(Modifier.padding(start = 56.dp))
    }
}
