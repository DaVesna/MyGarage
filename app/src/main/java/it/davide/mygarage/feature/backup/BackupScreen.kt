package it.davide.mygarage.feature.backup

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.R
import it.davide.mygarage.core.backup.BackupData
import it.davide.mygarage.core.backup.BackupError
import it.davide.mygarage.core.backup.BackupException
import it.davide.mygarage.core.backup.BackupManager
import it.davide.mygarage.core.backup.PreparedImport
import it.davide.mygarage.core.backup.SafetyBackup
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.notifications.DailyScheduler
import it.davide.mygarage.core.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class BackupState(
    val busy: Boolean = false,
    val prepared: PreparedImport? = null,
    val error: BackupError? = null,
    val safety: List<SafetyBackup> = emptyList(),
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backup: BackupManager,
    private val scheduler: DailyScheduler,
    private val messages: AppMessages,
    settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupState(safety = backup.safetyBackups()))
    val state = _state.asStateFlow()
    val lastExport = settings.settings.map { it.lastExportAt }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun suggestedFileName() = backup.suggestedFileName()

    fun export(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    // "wt" tronca: sovrascrivendo un file più lungo non devono restare resti in coda.
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("file non apribile")
                    backup.exportTo(out)
                }
            }
                .onSuccess { messages.show(R.string.backup_exported) }
                .onFailure { messages.show(R.string.backup_export_error) }
            _state.update { it.copy(busy = false) }
        }
    }

    fun prepare(uri: Uri?) {
        if (uri == null) return
        prepareFrom { context.contentResolver.openInputStream(uri) ?: throw BackupException(BackupError.Unreadable) }
    }

    fun prepare(safety: SafetyBackup) = prepareFrom { safety.file.inputStream() }

    private fun prepareFrom(open: () -> InputStream) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val result = runCatching { backup.prepare(withContext(Dispatchers.IO) { open() }) }
            _state.update { s ->
                s.copy(
                    busy = false,
                    prepared = result.getOrNull(),
                    error = result.exceptionOrNull()?.let { (it as? BackupException)?.error ?: BackupError.Unreadable },
                )
            }
        }
    }

    fun dismiss() = _state.update { it.copy(prepared = null, error = null) }

    fun apply() {
        val prepared = _state.value.prepared ?: return
        viewModelScope.launch {
            _state.update { it.copy(prepared = null, busy = true) }
            runCatching {
                backup.apply(prepared)
                scheduler.schedule()
            }
                .onSuccess { messages.show(R.string.backup_imported) }
                .onFailure { messages.show(R.string.backup_import_failed) }
            _state.update { it.copy(busy = false, safety = backup.safetyBackups()) }
        }
    }
}

private val stamp = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Format.locale)

private fun Instant.readable(): String = atZone(ZoneId.systemDefault()).format(stamp)

@Composable
fun BackupScreen(viewModel: BackupViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    val last by viewModel.lastExport.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        viewModel.export(it)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { viewModel.prepare(it) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.settings_backup), onBack = nav::back) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                last?.let { stringResource(R.string.backup_last_export, it.readable()) }
                    ?: stringResource(R.string.backup_never),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(stringResource(R.string.backup_explain), style = MaterialTheme.typography.bodyMedium)
            PrimaryButton(
                stringResource(R.string.backup_export), { export.launch(viewModel.suggestedFileName()) },
                Modifier.fillMaxWidth(), enabled = !s.busy, icon = R.drawable.ic_upload,
            )
            SectionTitle(stringResource(R.string.backup_import_section), Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.backup_import_explain), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                // Alcuni gestori file non riconoscono gli ZIP: si accetta tutto e si controlla il contenuto.
                { import.launch(arrayOf("*/*")) },
                Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !s.busy, shape = controlShape,
            ) { Text(stringResource(R.string.backup_import)) }
            SectionTitle(stringResource(R.string.backup_safety_section), Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.backup_safety_explain), style = MaterialTheme.typography.bodyMedium)
            if (s.safety.isEmpty()) {
                Notice(stringResource(R.string.backup_safety_empty))
            } else {
                Surface(
                    Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
                ) {
                    Column {
                        s.safety.forEachIndexed { i, b ->
                            if (i > 0) ThinDivider(Modifier.padding(start = 56.dp))
                            ListRow(
                                b.createdAt.readable(),
                                supporting = stringResource(R.string.backup_safety_restore),
                                icon = R.drawable.ic_history,
                                onClick = { if (!s.busy) viewModel.prepare(b) },
                            )
                        }
                    }
                }
            }
        }
    }
    s.prepared?.let { ConfirmImport(it.data, viewModel::apply, viewModel::dismiss) }
    s.error?.let { ErrorDialog(it, viewModel::dismiss) }
}

@Composable
private fun ConfirmImport(data: BackupData, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val res = LocalResources.current
    fun count(plural: Int, n: Int) = if (n == 0) null else res.getQuantityString(plural, n, n)
    val summary = listOfNotNull(
        count(R.plurals.count_vehicles, data.vehicles.size),
        count(R.plurals.count_events, data.events.size),
        count(R.plurals.count_reminders, data.reminders.size),
        count(R.plurals.count_refuels, data.refuels.size),
        count(R.plurals.count_readings, data.readings.size),
        count(R.plurals.count_components, data.components.size),
        count(R.plurals.count_attachments, data.attachments.size),
    ).joinToString(", ").ifEmpty { res.getString(R.string.backup_confirm_empty) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_confirm_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                data.exportedAt?.let { Text(stringResource(R.string.backup_confirm_date, it.readable())) }
                Text(stringResource(R.string.backup_confirm_summary, summary))
                Text(stringResource(R.string.backup_confirm_replace))
            }
        },
        confirmButton = { TextButton(onConfirm) { Text(stringResource(R.string.backup_confirm_yes)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ErrorDialog(error: BackupError, onDismiss: () -> Unit) {
    val text = when (error) {
        BackupError.NotABackup -> stringResource(R.string.backup_error_not_backup)
        BackupError.Unreadable -> stringResource(R.string.backup_error_unreadable)
        is BackupError.UnsupportedVersion -> stringResource(R.string.backup_error_version, error.version)
        is BackupError.MissingFile -> stringResource(R.string.backup_error_missing_file, error.name)
        is BackupError.MissingColumn -> stringResource(R.string.backup_error_column, error.name, error.column)
        is BackupError.BadValue ->
            stringResource(R.string.backup_error_value, error.name, error.row, error.column, error.value)
        is BackupError.BadReference ->
            stringResource(R.string.backup_error_reference, error.name, error.row, error.column, error.value)
        is BackupError.DuplicateId -> stringResource(R.string.backup_error_duplicate, error.name, error.row, error.value)
        is BackupError.MissingAttachment ->
            stringResource(R.string.backup_error_attachment, error.name, error.row, error.value)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_error_title)) },
        text = { Text(text + "\n\n" + stringResource(R.string.backup_error_untouched)) },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}
