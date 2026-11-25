package it.davide.mygarage.feature.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.BuildConfig
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.LabelDot
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.MyGarageTheme
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.Odometer
import it.davide.mygarage.core.designsystem.SwitchRow
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.ThemeMode
import it.davide.mygarage.core.navigation.BackupRoute
import it.davide.mygarage.core.navigation.CustomTypesRoute
import it.davide.mygarage.core.navigation.LicensesRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.ReliabilityRoute
import it.davide.mygarage.core.notifications.Permissions
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.dev.DevTools
import it.davide.mygarage.feature.reminder.OffsetChips
import it.davide.mygarage.feature.reminder.offsetLabel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val vehicles: VehicleRepository,
) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    /** Mezzi attivi con la richiesta dei km disattivata. */
    val mutedVehicles = vehicles.observeAll()
        .map { list -> list.filter { !it.archived && !it.askKmEnabled } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repo.update(transform) }
    }

    fun enableKm(vehicle: Vehicle) {
        viewModelScope.launch { vehicles.setAskKm(vehicle.id, true) }
    }
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val muted by viewModel.mutedVehicles.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.nav_settings)) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PermissionBanner()
            AppearanceSection(s, viewModel::update)
            NotificationSection(s, viewModel::update) { nav.go(ReliabilityRoute) }
            KmSection(s, muted, viewModel::update, viewModel::enableKm)
            Group(R.string.settings_consumption) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(stringResource(R.string.settings_consumption_unit), style = MaterialTheme.typography.bodyLarge)
                    ChoiceChips(
                        ConsumptionUnit.entries, s.consumptionUnit,
                        { stringResource(if (it == ConsumptionUnit.KM_L) R.string.unit_km_l else R.string.unit_l_100km) },
                        { v -> if (v != null) viewModel.update { it.copy(consumptionUnit = v) } },
                    )
                }
            }
            Group(R.string.settings_catalog) {
                ListRow(
                    stringResource(R.string.custom_types_title), icon = R.drawable.ic_category,
                    onClick = { nav.go(CustomTypesRoute) },
                )
            }
            Group(R.string.settings_data) {
                val last = s.lastExportAt?.atZone(ZoneId.systemDefault())?.toLocalDate()
                ListRow(
                    stringResource(R.string.settings_backup),
                    supporting = last?.let { stringResource(R.string.backup_last_export, Format.date(it)) }
                        ?: stringResource(R.string.backup_never),
                    icon = R.drawable.ic_backup,
                    onClick = { nav.go(BackupRoute) },
                )
            }
            Group(R.string.settings_info) {
                ListRow(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), icon = R.drawable.ic_info)
                ThinDivider(Modifier.padding(start = 56.dp))
                ListRow(
                    stringResource(R.string.licenses_title), icon = R.drawable.ic_code, onClick = { nav.go(LicensesRoute) },
                )
            }
            if (DevTools.AVAILABLE) DevSection()
        }
    }
}

@Composable
private fun PermissionBanner() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(Permissions.status(context).notifications) }
    LifecycleResumeEffect(Unit) {
        granted = Permissions.status(context).notifications
        onPauseOrDispose {}
    }
    if (!granted) {
        Notice(
            stringResource(R.string.settings_notifications_denied),
            Modifier.padding(horizontal = 16.dp),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            action = {
                Column(Modifier.padding(top = 8.dp)) {
                    AllowNotificationsButton { granted = Permissions.status(context).notifications }
                }
            },
        )
    }
}

@Composable
private fun Group(title: Int, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Surface(
            Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
        ) { Column { content() } }
    }
}

@Composable
private fun AppearanceSection(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    Group(R.string.settings_appearance) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge)
            ChoiceChips(
                ThemeMode.entries, s.theme,
                {
                    stringResource(
                        when (it) {
                            ThemeMode.SISTEMA -> R.string.theme_system
                            ThemeMode.CHIARO -> R.string.theme_light
                            ThemeMode.SCURO -> R.string.theme_dark
                        },
                    )
                },
                { v -> if (v != null) update { it.copy(theme = v) } },
            )
            Text(stringResource(R.string.settings_style), style = MaterialTheme.typography.bodyLarge)
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppStyle.entries.forEach { style ->
                    StylePreview(style, s.theme, style == s.style, Modifier.weight(1f)) {
                        update { it.copy(style = style) }
                    }
                }
            }
        }
    }
}

/** Anteprima dello stile: un pezzo di interfaccia disegnato con quel tema. */
@Composable
private fun StylePreview(
    style: AppStyle,
    theme: ThemeMode,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val shape = MaterialTheme.shapes.medium
    val name = stringResource(if (style == AppStyle.SOBRIO) R.string.style_sober else R.string.style_sport)
    Column(
        modifier.fillMaxHeight().clip(shape).border(if (selected) 3.dp else 1.dp, border, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
    ) {
        MyGarageTheme(style, theme) {
            Surface(Modifier.fillMaxWidth().weight(1f), color = MaterialTheme.colorScheme.background) {
                Column(
                    Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Odometer(38200, Modifier.clearAndSetSemantics {}, cellHeight = 22.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
                            MaterialTheme.colorScheme.tertiary,
                        ).forEach { LabelDot(it, size = 18.dp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationSection(
    s: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onReliability: () -> Unit,
) {
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var pickOffsets by rememberSaveable { mutableStateOf(false) }
    Group(R.string.settings_notifications) {
        ListRow(
            stringResource(R.string.settings_time), supporting = s.notificationTime.toString(),
            icon = R.drawable.ic_schedule, onClick = { pickTime = true },
        )
        ThinDivider(Modifier.padding(start = 56.dp))
        val offsets = s.defaultOffsets.map { offsetLabel(it) }.joinToString(", ").lowercase().replaceFirstChar { it.uppercase() }
        ListRow(
            stringResource(R.string.settings_offsets),
            supporting = offsets.ifEmpty { stringResource(R.string.reminder_no_notice) },
            icon = R.drawable.ic_notifications, onClick = { pickOffsets = true },
        )
        ThinDivider(Modifier.padding(start = 56.dp))
        SwitchRow(
            stringResource(R.string.reminder_repeat_after), s.repeatAfterDue,
            { v -> update { it.copy(repeatAfterDue = v) } },
            supporting = stringResource(R.string.settings_for_new),
        )
        ThinDivider(Modifier.padding(start = 16.dp))
        ListRow(
            stringResource(R.string.reliability_title), supporting = stringResource(R.string.reliability_hint),
            icon = R.drawable.ic_notifications_active, onClick = onReliability,
        )
    }
    if (pickTime) {
        TimeDialog(s.notificationTime, { v -> update { it.copy(notificationTime = v) } }, { pickTime = false })
    }
    if (pickOffsets) {
        OffsetsDialog(s.defaultOffsets.toSet(), { v ->
            update { it.copy(defaultOffsets = v.sortedDescending()) }
        }, { pickOffsets = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_time)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) } },
        confirmButton = {
            TextButton({
                onPick(LocalTime.of(state.hour, state.minute))
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun OffsetsDialog(initial: Set<Int>, onPick: (Set<Int>) -> Unit, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_offsets)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_for_new))
                OffsetChips(selected) { selected = it }
            }
        },
        confirmButton = {
            TextButton({
                onPick(selected)
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun KmSection(
    s: AppSettings,
    muted: List<Vehicle>,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onEnable: (Vehicle) -> Unit,
) {
    var editThreshold by rememberSaveable { mutableStateOf(false) }
    Group(R.string.settings_km) {
        SwitchRow(
            stringResource(R.string.settings_ask_km), s.askKmEnabled, { v -> update { it.copy(askKmEnabled = v) } },
            supporting = stringResource(R.string.settings_ask_km_hint),
        )
        if (s.askKmEnabled) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                ChoiceChips(
                    listOf(7, 14, 30), s.askKmDays, { pluralStringResource(R.plurals.settings_every_days, it, it) },
                    { v -> if (v != null) update { it.copy(askKmDays = v) } },
                )
            }
            muted.forEach { v ->
                ThinDivider(Modifier.padding(start = 16.dp))
                ListRow(
                    v.name, supporting = stringResource(R.string.settings_ask_km_muted),
                    trailing = { TextButton({ onEnable(v) }) { Text(stringResource(R.string.settings_ask_km_enable)) } },
                )
            }
        }
        ThinDivider(Modifier.padding(start = 16.dp))
        ListRow(
            stringResource(R.string.settings_threshold),
            supporting = stringResource(R.string.settings_threshold_hint, Format.integer(s.nearKmThreshold)),
            icon = R.drawable.ic_straighten, onClick = { editThreshold = true },
        )
    }
    if (editThreshold) {
        var text by remember { mutableStateOf(s.nearKmThreshold.toString()) }
        AlertDialog(
            onDismissRequest = { editThreshold = false },
            title = { Text(stringResource(R.string.settings_threshold)) },
            text = { KmField(text, { text = it }) },
            confirmButton = {
                TextButton(
                    {
                        Parse.km(text)?.let { v -> update { it.copy(nearKmThreshold = v) } }
                        editThreshold = false
                    },
                    enabled = Parse.km(text) != null,
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton({ editThreshold = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Solo build debug: i testi non passano da strings.xml perché non arrivano mai in release. */
@Composable
private fun DevSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 16.dp)) {
        ListRow("Carica dati di prova", onClick = { scope.launch { DevTools.loadSample(context) } })
        ListRow("Carica 500 interventi", onClick = { scope.launch { DevTools.loadBulk(context) } })
    }
}
