package it.davide.mygarage.feature.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.slotLabel
import it.davide.mygarage.core.domain.ComponentMath
import it.davide.mygarage.core.domain.ComponentUsage
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.feature.vehicle.VehicleDetailState

/** "12.300 km · 1 anno e 2 mesi", oppure "km iniziali sconosciuti". */
@Composable
fun usageText(usage: ComponentUsage): String {
    val km = usage.km?.let { Format.km(it) } ?: stringResource(R.string.component_km_unknown)
    return listOfNotNull(km, usage.months?.let { durationText(it) }).joinToString(" · ")
}

@Composable
fun durationText(months: Int): String {
    val y = months / 12
    val m = months % 12
    val years = if (y > 0) pluralStringResource(R.plurals.duration_years, y, y) else null
    val rest = if (m > 0) pluralStringResource(R.plurals.duration_months, m, m) else null
    return when {
        years != null && rest != null -> stringResource(R.string.duration_both, years, rest)
        else -> years ?: rest ?: stringResource(R.string.duration_less_than_month)
    }
}

@Composable
fun componentName(c: ComponentWithPeriods): String {
    val season = c.component.season?.let { stringResource(it.label) }
    return listOfNotNull(c.component.label, c.component.spec, season).joinToString(", ")
        .ifEmpty { stringResource(R.string.component_unnamed) }
}

fun LazyListScope.componentsTab(
    s: VehicleDetailState,
    onOpen: (Long) -> Unit,
    onAdd: (ComponentKind, ComponentSlot) -> Unit,
    onCompare: (ComponentKind, ComponentSlot) -> Unit,
) {
    val lastKm = s.last?.km
    val usage: (ComponentWithPeriods) -> ComponentUsage = { ComponentMath.usage(it.periods, lastKm, s.today) }
    val slots = ComponentMath.slotsFor(s.vehicle.type)
    val mounted = s.components.filter { it.component.status == ComponentStatus.MONTATO }
    val stored = s.components.filter { it.component.status == ComponentStatus.IN_DEPOSITO }
    val dismissed = s.components.filter { it.component.status == ComponentStatus.DISMESSO }

    item { SectionTitle(stringResource(R.string.components_mounted), Modifier.padding(start = 16.dp, top = 12.dp)) }
    if (mounted.isEmpty()) {
        item {
            Text(
                stringResource(R.string.components_hint),
                Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    // Prima le posizioni con qualcosa di registrato, poi quelle vuote.
    val filled = slots.filter { (k, sl) -> mounted.any { it.component.kind == k && it.component.slot == sl } }
    items(filled, key = { "m${it.first}${it.second}" }) { (kind, slot) ->
        val c = mounted.first { it.component.kind == kind && it.component.slot == slot }
        ComponentRow(slotLabel(kind, slot), kind, componentName(c), usageText(usage(c)), { onOpen(c.component.id) })
    }
    items(slots - filled.toSet(), key = { "e${it.first}${it.second}" }) { (kind, slot) ->
        ComponentRow(
            slotLabel(kind, slot), kind, null, stringResource(R.string.component_not_registered),
            { onAdd(kind, slot) }, muted = true,
        )
    }
    if (stored.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.components_stored), Modifier.padding(start = 16.dp, top = 16.dp)) }
        items(stored, key = { "s${it.component.id}" }) { c ->
            ComponentRow(
                slotLabel(c.component.kind, c.component.slot), c.component.kind, componentName(c), usageText(usage(c)),
                { onOpen(c.component.id) },
            )
        }
    }
    if (dismissed.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.components_dismissed), Modifier.padding(start = 16.dp, top = 16.dp)) }
        dismissed.groupBy { it.component.kind to it.component.slot }
            .toList()
            .sortedBy { (key, _) -> slots.indexOf(key) }
            .forEach { (key, list) ->
                val (kind, slot) = key
                item(key = "g$kind$slot") {
                    SectionTitle(
                        slotLabel(kind, slot),
                        Modifier.padding(start = 16.dp, end = 8.dp),
                        action = if (list.size > 1) {
                            { TextButton({ onCompare(kind, slot) }) { Text(stringResource(R.string.component_compare)) } }
                        } else {
                            null
                        },
                    )
                }
                val ordered = list.sortedByDescending { c -> c.periods.mapNotNull { it.endDate }.maxOrNull() }
                items(ordered, key = { "d${it.component.id}" }) { c ->
                    val end = c.periods.mapNotNull { it.endDate }.maxOrNull()
                    val until = end?.let { stringResource(R.string.component_until, Format.date(it)) }
                    ComponentRow(
                        componentName(c), kind, null,
                        listOfNotNull(usageText(usage(c)), until).joinToString("\n"), { onOpen(c.component.id) },
                    )
                }
            }
    }
}

@Composable
private fun ComponentRow(
    title: String,
    kind: ComponentKind,
    name: String?,
    detail: String,
    onClick: () -> Unit,
    muted: Boolean = false,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                kind.icon, Modifier.size(24.dp),
                tint = if (muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                if (name != null) Text(name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (muted) AppIcon(R.drawable.ic_add, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
        ThinDivider(Modifier.padding(start = 56.dp))
    }
}
