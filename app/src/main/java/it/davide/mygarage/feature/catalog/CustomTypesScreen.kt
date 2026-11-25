package it.davide.mygarage.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.DropdownField
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.navigation.LocalAppNav
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CustomTypesViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val messages: AppMessages,
) : ViewModel() {
    val types = catalog.types
        .map { list -> list.filter { it.isCustom }.sortedBy { it.name.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun save(type: InterventionInfo, name: String, category: Category) {
        viewModelScope.launch {
            catalog.rename(type.id, name, category)
            messages.show(R.string.custom_saved)
        }
    }

    fun setHidden(type: InterventionInfo, hidden: Boolean) {
        viewModelScope.launch { catalog.setHidden(type.id, hidden) }
    }

    fun delete(type: InterventionInfo) {
        viewModelScope.launch {
            messages.show(if (catalog.deleteIfUnused(type.id)) R.string.custom_deleted else R.string.custom_in_use)
        }
    }
}

@Composable
fun CustomTypesScreen(viewModel: CustomTypesViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val types by viewModel.types.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<InterventionInfo?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.custom_types_title), onBack = nav::back) },
    ) { padding ->
        val list = types ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyState(R.drawable.ic_category, stringResource(R.string.custom_types_empty), Modifier.padding(padding))
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(list, key = { it.id }) { type ->
                val uses = pluralStringResource(R.plurals.custom_uses, type.useCount, type.useCount)
                val hidden = if (type.hidden) stringResource(R.string.custom_hidden) else null
                ListRow(
                    title = type.name,
                    supporting = listOfNotNull(stringResource(type.category.label), uses, hidden).joinToString(" · "),
                    icon = type.category.icon,
                    onClick = { editing = type },
                    trailing = { TypeMenu(type, viewModel) { editing = type } },
                )
                ThinDivider(Modifier.padding(start = 56.dp))
            }
        }
    }
    editing?.let { type ->
        EditDialog(type, { name, category -> viewModel.save(type, name, category) }, { editing = null })
    }
}

@Composable
private fun TypeMenu(type: InterventionInfo, viewModel: CustomTypesViewModel, onEdit: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AppIconButton(R.drawable.ic_more_vert, stringResource(R.string.more_options), { open = true })
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.custom_rename)) },
                onClick = {
                    open = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (type.hidden) R.string.custom_show else R.string.custom_hide)) },
                onClick = {
                    open = false
                    viewModel.setHidden(type, !type.hidden)
                },
            )
            if (type.useCount == 0) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete)) },
                    onClick = {
                        open = false
                        viewModel.delete(type)
                    },
                )
            }
        }
    }
}

@Composable
private fun EditDialog(type: InterventionInfo, onSave: (String, Category) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(type.name) }
    var category by remember { mutableStateOf(type.category) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppTextField(name, { name = it }, stringResource(R.string.vehicle_name))
                DropdownField(
                    category, Category.entries, { stringResource(it.label) }, { if (it != null) category = it },
                    stringResource(R.string.filter_category),
                )
            }
        },
        confirmButton = {
            TextButton(
                {
                    onSave(name, category)
                    onDismiss()
                },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
