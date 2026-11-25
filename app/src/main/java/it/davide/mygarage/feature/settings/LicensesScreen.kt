package it.davide.mygarage.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.navigation.LocalAppNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class License(val label: Int, val text: Int) {
    APACHE(R.string.license_apache, R.raw.apache_2),
    OFL(R.string.license_ofl, R.raw.barlow_ofl),
}

/** Componenti inclusi nell'app; i nomi propri non si traducono. */
private val components = listOf(
    "Barlow, Barlow Semi Condensed" to License.OFL,
    "Material Symbols" to License.APACHE,
    "AndroidX, Jetpack Compose, Material 3" to License.APACHE,
    "Room, DataStore, WorkManager, Navigation" to License.APACHE,
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to License.APACHE,
    "Dagger, Hilt" to License.APACHE,
    "Vico" to License.APACHE,
    "Calendar (kizitonwose)" to License.APACHE,
    "Coil, Okio" to License.APACHE,
)

@Composable
fun LicensesScreen() {
    val nav = LocalAppNav.current
    val resources = LocalResources.current
    var open by rememberSaveable { mutableStateOf<License?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.licenses_title), onBack = nav::back) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            components.forEach { (name, license) ->
                ListRow(name, supporting = stringResource(license.label))
                ThinDivider(Modifier.padding(start = 16.dp))
            }
            License.entries.forEach { license ->
                ListRow(
                    stringResource(license.label),
                    supporting = stringResource(R.string.license_read),
                    onClick = { open = if (open == license) null else license },
                    trailing = { AppIcon(if (open == license) R.drawable.ic_expand_less else R.drawable.ic_expand_more) },
                )
                if (open == license) {
                    val text by produceState("", license) {
                        value = withContext(Dispatchers.IO) {
                            resources.openRawResource(license.text).bufferedReader().use { it.readText() }
                        }
                    }
                    Text(text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
