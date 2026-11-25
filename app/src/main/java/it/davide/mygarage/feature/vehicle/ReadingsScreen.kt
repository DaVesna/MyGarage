package it.davide.mygarage.feature.vehicle

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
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
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.model.ReadingSource
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.ReadingsRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReadingsViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val odometer: OdometerRepository,
    private val messages: AppMessages,
) : ViewModel() {
    val vehicleId = savedState.toRoute<ReadingsRoute>().vehicleId
    val readings = odometer.observe(vehicleId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun delete(reading: OdometerReading) {
        viewModelScope.launch {
            odometer.delete(reading.id)
            messages.show(R.string.km_deleted)
        }
    }
}

private val ReadingSource.label: Int
    get() = when (this) {
        ReadingSource.MANUALE -> R.string.reading_source_manuale
        ReadingSource.INTERVENTO -> R.string.reading_source_intervento
        ReadingSource.RIFORNIMENTO -> R.string.reading_source_rifornimento
        ReadingSource.CREAZIONE -> R.string.reading_source_creazione
    }

private val ReadingSource.icon: Int
    get() = when (this) {
        ReadingSource.INTERVENTO -> R.drawable.ic_build
        ReadingSource.RIFORNIMENTO -> R.drawable.ic_local_gas_station
        else -> R.drawable.ic_speed
    }

@Composable
fun ReadingsScreen(viewModel: ReadingsViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val readings by viewModel.readings.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<OdometerReading?>(null) }
    var deleting by remember { mutableStateOf<OdometerReading?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.readings_title), onBack = nav::back) },
        floatingActionButton = {
            FloatingActionButton({ adding = true }, shape = controlShape) {
                AppIcon(R.drawable.ic_add, contentDescription = stringResource(R.string.km_dialog_title))
            }
        },
    ) { padding ->
        val list = readings ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyState(R.drawable.ic_speed, stringResource(R.string.readings_empty), Modifier.padding(padding))
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 88.dp,
                end = padding.calculateEndPadding(LocalLayoutDirection.current),
            ),
        ) {
            items(list, key = { it.id }) { r ->
                val editable = r.source == ReadingSource.MANUALE || r.source == ReadingSource.CREAZIONE
                val detail = stringResource(R.string.separator_dot, Format.date(r.date), stringResource(r.source.label))
                ListRow(
                    title = Format.km(r.km),
                    supporting = listOfNotNull(detail, r.note).joinToString("\n"),
                    icon = r.source.icon,
                    onClick = if (editable) ({ editing = r }) else null,
                    trailing = if (editable) {
                        { AppIconButton(R.drawable.ic_delete, stringResource(R.string.delete), { deleting = r }) }
                    } else {
                        null
                    },
                )
                ThinDivider(Modifier.padding(start = 56.dp))
            }
        }
    }
    if (adding) KmReadingDialog(viewModel.vehicleId, null, { adding = false })
    editing?.let { KmReadingDialog(viewModel.vehicleId, it, { editing = null }) }
    deleting?.let { r ->
        ConfirmDialog(
            title = stringResource(R.string.reading_delete_title),
            text = stringResource(R.string.reading_delete_text, Format.integer(r.km), Format.date(r.date)),
            confirmLabel = stringResource(R.string.delete),
            destructive = true,
            onConfirm = {
                viewModel.delete(r)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}
