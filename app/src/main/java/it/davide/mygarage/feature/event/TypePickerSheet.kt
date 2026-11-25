package it.davide.mygarage.feature.event

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.domain.catalog.CatalogSearch
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.VehicleType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ricerca degli interventi. Con [single] il tocco sceglie e chiude;
 * altrimenti si selezionano più voci e si confermano insieme.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypePickerSheet(
    types: List<InterventionInfo>,
    vehicleType: VehicleType,
    alreadyAdded: Set<Long>,
    onCreate: suspend (String, Category) -> InterventionInfo,
    onDone: (List<InterventionInfo>) -> Unit,
    onDismiss: () -> Unit,
    single: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptyList<InterventionInfo>()) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val results = remember(types, query, vehicleType) { CatalogSearch.search(types, query, vehicleType) }
    val available = remember(types, vehicleType) { types.filter { !it.hidden && it.fits(vehicleType) } }

    val pick: (InterventionInfo) -> Unit = { type ->
        if (single) {
            onDone(listOf(type))
        } else {
            selected = if (selected.any { it.id == type.id }) selected.filter { it.id != type.id } else selected + type
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        // La tastiera si apre da sola, ma solo quando il sheet è già in posizione.
        LaunchedEffect(Unit) {
            delay(250)
            runCatching { focus.requestFocus() }
        }
        Column(Modifier.fillMaxHeight(0.94f).imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                placeholder = { Text(stringResource(R.string.picker_search)) },
                leadingIcon = { AppIcon(R.drawable.ic_search) },
                trailingIcon = if (query.isNotEmpty()) {
                    { AppIconButton(R.drawable.ic_close, stringResource(R.string.clear_value), { query = "" }) }
                } else {
                    null
                },
                singleLine = true,
                shape = controlShape,
            )
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                val isSelected: (InterventionInfo) -> Boolean = { t -> selected.any { it.id == t.id } }
                if (query.isBlank()) {
                    if (results.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.picker_recent), Modifier.padding(horizontal = 16.dp)) }
                        types(results, isSelected, alreadyAdded, single, pick, "r")
                    }
                    item { SectionTitle(stringResource(R.string.picker_categories), Modifier.padding(horizontal = 16.dp)) }
                    Category.entries.forEach { category ->
                        val inCategory = available.filter { it.category == category }.sortedBy { it.name.lowercase() }
                        if (inCategory.isEmpty()) return@forEach
                        item(key = "c${category.name}") {
                            CategoryHeader(category, inCategory.size, expanded == category.name) {
                                expanded = if (expanded == category.name) null else category.name
                            }
                        }
                        if (expanded == category.name) {
                            types(inCategory, isSelected, alreadyAdded, single, pick, category.name)
                        }
                    }
                } else {
                    types(results, isSelected, alreadyAdded, single, pick, "q")
                    item {
                        if (results.isNotEmpty()) ThinDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        Row(
                            Modifier.fillMaxWidth().clickable { creating = true }.heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(R.drawable.ic_add, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(16.dp))
                            Text(
                                stringResource(R.string.picker_add_custom, query.trim()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            if (!single && selected.isNotEmpty()) {
                PrimaryButton(
                    pluralStringResource(R.plurals.picker_add_n, selected.size, selected.size),
                    { onDone(selected) },
                    Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
    if (creating) {
        CategoryDialog(
            name = query.trim(),
            onPick = { category ->
                creating = false
                scope.launch {
                    val created = onCreate(query.trim(), category)
                    query = ""
                    if (single) onDone(listOf(created)) else selected = selected + created
                }
            },
            onDismiss = { creating = false },
        )
    }
}

private fun LazyListScope.types(
    list: List<InterventionInfo>,
    isSelected: (InterventionInfo) -> Boolean,
    alreadyAdded: Set<Long>,
    single: Boolean,
    onPick: (InterventionInfo) -> Unit,
    prefix: String,
) {
    items(list, key = { prefix + it.id }) { type ->
        val added = type.id in alreadyAdded
        Row(
            Modifier.fillMaxWidth()
                .then(
                    if (single) {
                        Modifier.clickable { onPick(type) }
                    } else {
                        Modifier.toggleable(isSelected(type) || added, enabled = !added, role = Role.Checkbox) { onPick(type) }
                    },
                )
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(type.category.icon, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Text(type.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (!single) Checkbox(isSelected(type) || added, onCheckedChange = null, enabled = !added)
        }
    }
}

@Composable
private fun CategoryHeader(category: Category, count: Int, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(if (open) R.string.collapse else R.string.expand),
                onClick = onClick,
            )
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIcon(category.icon, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(category.label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(
            count.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppIcon(if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more)
    }
}

@Composable
fun CategoryDialog(name: String, onPick: (Category) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.picker_category_title, name)) },
        text = {
            LazyColumn {
                items(Category.entries) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(c) }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(c.icon, Modifier.size(22.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(stringResource(c.label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
