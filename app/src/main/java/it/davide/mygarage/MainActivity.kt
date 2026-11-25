package it.davide.mygarage

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.core.designsystem.MyGarageTheme
import it.davide.mygarage.core.designsystem.isDarkFor
import it.davide.mygarage.core.navigation.ReminderRoute
import it.davide.mygarage.core.navigation.VehicleRoute
import it.davide.mygarage.core.notifications.Notifier
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.feature.main.MyGarageRoot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    settings: SettingsRepository,
    private val notifier: Notifier,
) : ViewModel() {
    /** Null finché le impostazioni non sono lette: evita un lampo con il tema sbagliato. */
    val settings: StateFlow<AppSettings?> =
        settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Schermata chiesta da una notifica, da aprire appena la navigazione è pronta. */
    val pendingRoute = MutableStateFlow<Any?>(null)

    fun handle(intent: Intent) {
        val reminder = intent.getLongExtra(Notifier.EXTRA_REMINDER, 0)
        val vehicleKm = intent.getLongExtra(Notifier.EXTRA_VEHICLE_KM, 0)
        when {
            reminder != 0L -> pendingRoute.value =
                ReminderRoute(reminder, complete = intent.getBooleanExtra(Notifier.EXTRA_COMPLETE, false))
            vehicleKm != 0L -> pendingRoute.value = VehicleRoute(vehicleKm, openKmDialog = true)
        }
        // I pulsanti della notifica non la chiudono da soli.
        intent.getIntExtra(Notifier.EXTRA_NOTIFICATION, 0).takeIf { it != 0 }?.let(notifier::cancel)
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Dopo una rotazione l'intent è lo stesso di prima: non va riaperto.
        if (savedInstanceState == null) viewModel.handle(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val pending by viewModel.pendingRoute.collectAsStateWithLifecycle()
            settings?.let { s ->
                val dark = isDarkFor(s.theme)
                LaunchedEffect(dark) {
                    val transparent = android.graphics.Color.TRANSPARENT
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(transparent, transparent) { dark },
                        navigationBarStyle = SystemBarStyle.auto(transparent, transparent) { dark },
                    )
                }
                MyGarageTheme(style = s.style, themeMode = s.theme) {
                    MyGarageRoot(
                        onboardingDone = s.onboardingDone,
                        pendingRoute = pending,
                        onPendingConsumed = { viewModel.pendingRoute.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handle(intent)
    }
}
