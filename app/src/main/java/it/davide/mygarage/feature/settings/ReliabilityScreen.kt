package it.davide.mygarage.feature.settings

import android.Manifest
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.LocalStatusColors
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.notifications.Notifier
import it.davide.mygarage.core.notifications.Permissions
import javax.inject.Inject

@HiltViewModel
class ReliabilityViewModel @Inject constructor(
    private val notifier: Notifier,
    private val messages: AppMessages,
) : ViewModel() {
    fun sendTest() {
        if (notifier.canNotify()) {
            notifier.showTest()
            messages.show(R.string.reliability_test_sent)
        } else {
            messages.show(R.string.reliability_test_denied)
        }
    }
}

@Composable
fun ReliabilityScreen(viewModel: ReliabilityViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val context = LocalContext.current
    var status by remember { mutableStateOf(Permissions.status(context)) }
    LifecycleResumeEffect(Unit) {
        status = Permissions.status(context)
        onPauseOrDispose {}
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.reliability_title), onBack = nav::back) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                Column {
                    StatusRow(R.string.reliability_notifications, status.notifications)
                    ThinDivider(Modifier.padding(start = 56.dp))
                    StatusRow(R.string.reliability_alarms, status.exactAlarms)
                    ThinDivider(Modifier.padding(start = 56.dp))
                    StatusRow(R.string.reliability_battery, status.batteryExempt, R.string.reliability_battery_no)
                }
            }
            if (!status.notifications) AllowNotificationsButton { status = Permissions.status(context) }
            if (!status.batteryExempt) {
                PrimaryButton(
                    stringResource(R.string.reliability_battery_ask), { Permissions.askBatteryExemption(context) },
                    Modifier.fillMaxWidth(),
                )
            }
            Notice(stringResource(R.string.reliability_oneplus))
            OutlinedButton(
                viewModel::sendTest, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = controlShape,
            ) { Text(stringResource(R.string.reliability_test)) }
        }
    }
}

@Composable
private fun StatusRow(title: Int, ok: Boolean, missing: Int = R.string.reliability_missing) {
    ListRow(
        stringResource(title),
        supporting = stringResource(if (ok) R.string.reliability_ok else missing),
        icon = if (ok) R.drawable.ic_check_circle else R.drawable.ic_error,
        iconTint = if (ok) LocalStatusColors.current.ok else LocalStatusColors.current.overdue,
    )
}

/** Chiede il permesso; se è già stato negato, apre le impostazioni di sistema. */
@Composable
fun AllowNotificationsButton(onChange: () -> Unit) {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
        onChange()
    }
    PrimaryButton(
        stringResource(if (denied) R.string.open_settings else R.string.onboarding_notifications_allow),
        {
            if (denied) Permissions.openNotificationSettings(context) else launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        Modifier.fillMaxWidth(),
    )
}
