package it.davide.mygarage.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ThemeMode
import it.davide.mygarage.core.navigation.CustomTypesRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.dev.DevTools
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repo: SettingsRepository) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repo.update(transform) }
    }
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.nav_settings)) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionTitle(stringResource(R.string.settings_theme))
            SingleChoiceSegmentedButtonRow {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = settings.theme == mode,
                        onClick = { viewModel.update { it.copy(theme = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(mode.name) }
                }
            }
            SectionTitle(stringResource(R.string.settings_style))
            SingleChoiceSegmentedButtonRow {
                AppStyle.entries.forEachIndexed { i, style ->
                    SegmentedButton(
                        selected = settings.style == style,
                        onClick = { viewModel.update { it.copy(style = style) } },
                        shape = SegmentedButtonDefaults.itemShape(i, AppStyle.entries.size),
                    ) { Text(style.name) }
                }
        }
            ListRow(stringResource(R.string.custom_types_title), onClick = { nav.go(CustomTypesRoute) })
            if (DevTools.AVAILABLE) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                ListRow("Carica dati di prova", onClick = { scope.launch { DevTools.loadSample(context) } })
                ListRow("Carica 500 interventi", onClick = { scope.launch { DevTools.loadBulk(context) } })
            }
            }
        }
    }
