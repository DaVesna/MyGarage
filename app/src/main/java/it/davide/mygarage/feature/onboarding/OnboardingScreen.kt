package it.davide.mygarage.feature.onboarding

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.Odometer
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.VehicleIllustration
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.notifications.Permissions
import it.davide.mygarage.core.settings.SettingsRepository
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STEPS = 4

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    fun finish(then: () -> Unit) {
        viewModelScope.launch {
            settings.update { it.copy(onboardingDone = true) }
            then()
        }
    }
}

@Composable
fun OnboardingScreen(
    onAddVehicle: () -> Unit,
    onImport: () -> Unit,
    onLater: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var status by remember { mutableStateOf(Permissions.status(context)) }
    LifecycleResumeEffect(Unit) {
        status = Permissions.status(context)
        onPauseOrDispose {}
    }
    BackHandler(step > 0) { step-- }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                when (step) {
                    0 -> Welcome()
                    1 -> NotificationsStep(status.notifications) { status = Permissions.status(context) }
                    2 -> BatteryStep(status.batteryExempt)
                    else -> StartStep(
                        onAddVehicle = { viewModel.finish(onAddVehicle) },
                        onImport = { viewModel.finish(onImport) },
                    )
                }
            }
            Dots(step, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp))
            if (step < STEPS - 1) {
                PrimaryButton(stringResource(R.string.onboarding_next), { step++ }, Modifier.fillMaxWidth())
            } else {
                TextButton({ viewModel.finish(onLater) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.onboarding_later))
                }
            }
        }
    }
}

@Composable
private fun StepText(title: Int, text: Int) {
    Text(stringResource(title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Text(
        stringResource(text),
        Modifier.widthIn(max = 420.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StepIcon(icon: Int) {
    Box(
        Modifier.size(96.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { AppIcon(icon, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
}

@Composable
private fun Welcome() {
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VehicleIllustration("MOTO_ENDURO", parseHexColor("#1F4E9A"), Modifier.weight(1f))
        VehicleIllustration("AUTO_STATION", parseHexColor("#B3202A"), Modifier.weight(1f))
    }
    Odometer(0)
    StepText(R.string.onboarding_welcome_title, R.string.onboarding_welcome_text)
}

@Composable
private fun NotificationsStep(granted: Boolean, onChange: () -> Unit) {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
        onChange()
    }
    StepIcon(R.drawable.ic_notifications_active)
    StepText(R.string.onboarding_notifications_title, R.string.onboarding_notifications_text)
    if (granted) {
        Notice(stringResource(R.string.onboarding_notifications_ok), icon = R.drawable.ic_check_circle)
    } else {
        OutlinedButton(
            {
                // Dopo due rifiuti Android non mostra più la richiesta: restano solo le impostazioni.
                if (denied) Permissions.openNotificationSettings(context) else launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            Modifier.heightIn(min = 48.dp), shape = controlShape,
        ) { Text(stringResource(if (denied) R.string.open_settings else R.string.onboarding_notifications_allow)) }
    }
}

@Composable
private fun BatteryStep(exempt: Boolean) {
    val context = LocalContext.current
    StepIcon(R.drawable.ic_battery_alert)
    StepText(R.string.onboarding_battery_title, R.string.onboarding_battery_text)
    if (exempt) {
        Notice(stringResource(R.string.onboarding_battery_ok), icon = R.drawable.ic_check_circle)
    } else {
        OutlinedButton(
            { Permissions.askBatteryExemption(context) }, Modifier.heightIn(min = 48.dp), shape = controlShape,
        ) { Text(stringResource(R.string.onboarding_battery_exclude)) }
    }
}

@Composable
private fun StartStep(onAddVehicle: () -> Unit, onImport: () -> Unit) {
    StepIcon(R.drawable.ic_garage)
    StepText(R.string.onboarding_start_title, R.string.onboarding_start_text)
    PrimaryButton(stringResource(R.string.onboarding_add_first), onAddVehicle, Modifier.fillMaxWidth(), icon = R.drawable.ic_add)
    OutlinedButton(onImport, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = controlShape) {
        Text(stringResource(R.string.onboarding_import))
    }
}

@Composable
private fun Dots(step: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(STEPS) { i ->
            Box(
                Modifier.size(8.dp).clip(CircleShape).background(
                    if (i == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            )
        }
    }
}
