package it.davide.mygarage.feature.event

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.database.VehicleComponent
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.DecimalField
import it.davide.mygarage.core.designsystem.FormSection
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.slotLabel
import it.davide.mygarage.core.model.Season

/** Dettagli di una voce: costo, ricambio e, se serve, il componente montato. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(initial: ItemUi, onSave: (ItemUi) -> Unit, onDismiss: () -> Unit) {
    var item by remember(initial.key) { mutableStateOf(initial) }
    ModalBottomSheet(
        // Chiudere trascinando vale come confermare: i dati scritti non si perdono.
        onDismissRequest = {
            onSave(item)
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(item.type.name, style = MaterialTheme.typography.titleLarge)
            if (item.isComponent) {
                ComponentSection(item) { item = it }
            } else {
                PartFields(item, R.string.item_part) { item = it }
            }
            FormSection(stringResource(R.string.item_cost_section))
            DecimalField(item.cost, { item = item.copy(cost = it) }, stringResource(R.string.item_cost))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DecimalField(
                    item.quantity, { item = item.copy(quantity = it) }, stringResource(R.string.item_quantity),
                    Modifier.weight(1f), suffix = null,
                )
                AppTextField(
                    item.unit, { item = item.copy(unit = it) }, stringResource(R.string.item_unit), Modifier.weight(1f),
                )
            }
            AppTextField(
                item.notes, { item = item.copy(notes = it) }, stringResource(R.string.field_notes), singleLine = false,
            )
            PrimaryButton(
                stringResource(R.string.item_done),
                {
                    onSave(item)
                    onDismiss()
                },
                Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PartFields(item: ItemUi, title: Int, onChange: (ItemUi) -> Unit) {
    FormSection(stringResource(title))
    AppTextField(item.brand, { onChange(item.copy(brand = it)) }, stringResource(R.string.part_brand))
    AppTextField(item.model, { onChange(item.copy(model = it)) }, stringResource(R.string.part_model))
    AppTextField(
        item.spec, { onChange(item.copy(spec = it)) }, stringResource(R.string.part_spec),
        supporting = stringResource(R.string.part_spec_hint),
    )
}

@Composable
private fun ComponentSection(item: ItemUi, onChange: (ItemUi) -> Unit) {
    val isSaved = item.id != 0L
    if (!isSaved && item.type.isSeasonalChange) SeasonalChoice(item, onChange)
    if (isSaved && !item.mountsNew) {
        Text(
            stringResource(R.string.component_remounted_info),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (item.mountsNew) {
        PartFields(item, R.string.component_new, onChange)
        AppTextField(
            item.productionInfo, { onChange(item.copy(productionInfo = it)) }, stringResource(R.string.component_production),
            supporting = stringResource(R.string.component_production_hint),
        )
        if (item.isTyreSet) {
            Text(stringResource(R.string.component_season), style = MaterialTheme.typography.labelLarge)
            ChoiceChips(
                Season.entries, item.season, { stringResource(it.label) }, { onChange(item.copy(season = it)) },
                allowNone = true,
            )
        }
    }
    if (!isSaved && !item.type.isSeasonalChange) {
        val mounted = item.mounted?.component
        if (mounted != null) {
            Text(
                stringResource(
                    R.string.component_replaces,
                    mounted.label ?: slotLabel(mounted.kind, mounted.slot),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (item.isTyreSet) {
                Text(stringResource(R.string.component_old_set), style = MaterialTheme.typography.labelLarge)
                ChoiceChips(
                    listOf(false, true), item.oldToStorage,
                    { stringResource(if (it) R.string.component_old_storage else R.string.component_old_dismissed) },
                    { onChange(item.copy(oldToStorage = it == true)) },
                )
            }
        }
    }
}

/** Cambio stagionale: quale treno montare, tra quelli in deposito o uno nuovo. */
@Composable
private fun SeasonalChoice(item: ItemUi, onChange: (ItemUi) -> Unit) {
    FormSection(stringResource(R.string.seasonal_title))
    Column(Modifier.selectableGroup()) {
        item.stored.forEach { c ->
            RadioRow(setLabel(c.component), item.mountExistingId == c.component.id) {
                onChange(item.copy(mountExistingId = c.component.id))
            }
        }
        RadioRow(stringResource(R.string.seasonal_new), item.mountExistingId == null) {
            onChange(item.copy(mountExistingId = null))
        }
    }
    item.mounted?.let {
        Text(
            stringResource(R.string.seasonal_current_to_storage, setLabel(it.component)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Invernale, Nokian WR". */
@Composable
fun setLabel(c: VehicleComponent): String {
    val season = c.season?.let { stringResource(it.label) }
    return listOfNotNull(season, c.label, c.spec).joinToString(", ").ifEmpty { stringResource(R.string.slot_treno) }
}

@Composable
private fun RadioRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
