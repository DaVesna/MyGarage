package it.davide.mygarage.feature.vehicle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.domain.KmConflict
import it.davide.mygarage.core.domain.OdometerMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class KmDialogState(
    val vehicleId: Long = 0,
    val readingId: Long = 0,
    val date: LocalDate = LocalDate.now(),
    val km: String = "",
    val note: String = "",
    val last: OdometerReading? = null,
    val kmError: Boolean = false,
    val conflicts: List<KmConflict> = emptyList(),
    val done: Boolean = false,
)

@HiltViewModel
class KmDialogViewModel @Inject constructor(
    private val odometer: OdometerRepository,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(KmDialogState())
    val state = _state.asStateFlow()

    fun start(vehicleId: Long, reading: OdometerReading?) {
        _state.value = KmDialogState(
            vehicleId = vehicleId,
            readingId = reading?.id ?: 0,
            date = reading?.date ?: clock.today(),
            km = reading?.km?.toString().orEmpty(),
            note = reading?.note.orEmpty(),
        )
        viewModelScope.launch {
            val last = odometer.last(vehicleId)
            _state.update { it.copy(last = last) }
        }
    }

    fun edit(transform: (KmDialogState) -> KmDialogState) = _state.update { transform(it).copy(kmError = false) }

    fun dismissConflicts() = _state.update { it.copy(conflicts = emptyList()) }

    fun save(force: Boolean = false) {
        val s = _state.value
        val km = Parse.km(s.km)
        if (km == null) {
            _state.update { it.copy(kmError = true) }
            return
        }
        viewModelScope.launch {
            val conflicts = if (force) {
                emptyList()
            } else {
                OdometerMath.conflicts(odometer.list(s.vehicleId), s.date, km, s.readingId.takeIf { it != 0L })
            }
            if (conflicts.isNotEmpty()) {
                _state.update { it.copy(conflicts = conflicts) }
            } else {
                odometer.saveManual(s.vehicleId, s.readingId, s.date, km, s.note.trim().ifEmpty { null })
                messages.show(R.string.km_saved)
                _state.update { it.copy(done = true, conflicts = emptyList()) }
            }
        }
    }
}

@Composable
fun KmReadingDialog(
    vehicleId: Long,
    reading: OdometerReading?,
    onDismiss: () -> Unit,
    viewModel: KmDialogViewModel = hiltViewModel(),
) {
    LaunchedEffect(vehicleId, reading?.id) { viewModel.start(vehicleId, reading) }
    val s by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onDismiss() }

    if (s.conflicts.isNotEmpty()) {
        KmConflictDialog(s.conflicts, { viewModel.save(force = true) }, viewModel::dismissConflicts)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (reading == null) R.string.km_dialog_title else R.string.km_dialog_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.last?.let {
                    Text(
                        stringResource(R.string.km_last_known, Format.integer(it.km), Format.date(it.date)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                KmField(
                    s.km,
                    { v -> viewModel.edit { it.copy(km = v) } },
                    error = if (s.kmError) stringResource(R.string.error_km_required) else null,
                )
                DateField(
                    s.date,
                    { v -> if (v != null) viewModel.edit { it.copy(date = v) } },
                    stringResource(R.string.field_date),
                )
                AppTextField(s.note, { v -> viewModel.edit { it.copy(note = v) } }, stringResource(R.string.field_note))
            }
        },
        confirmButton = { TextButton({ viewModel.save() }) { Text(stringResource(R.string.km_dialog_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Avviso sui km incoerenti: non blocca mai il salvataggio. */
@Composable
fun KmConflictDialog(conflicts: List<KmConflict>, onSave: () -> Unit, onFix: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFix,
        title = { Text(stringResource(R.string.km_conflict_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                conflicts.forEach {
                    Text(
                        stringResource(
                            if (it.readingIsEarlier) R.string.km_conflict_before else R.string.km_conflict_after,
                            Format.date(it.reading.date),
                            Format.integer(it.reading.km),
                        ),
                    )
                }
            }
        },
        confirmButton = { TextButton(onSave) { Text(stringResource(R.string.km_conflict_save)) } },
        dismissButton = { TextButton(onFix) { Text(stringResource(R.string.km_conflict_fix)) } },
    )
}
