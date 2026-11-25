package it.davide.mygarage.feature.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.navigation.*
import it.davide.mygarage.feature.backup.BackupScreen
import it.davide.mygarage.feature.calendar.CalendarScreen
import it.davide.mygarage.feature.catalog.CustomTypesScreen
import it.davide.mygarage.feature.component.ComponentCompareScreen
import it.davide.mygarage.feature.component.ComponentFormScreen
import it.davide.mygarage.feature.event.AttachmentScreen
import it.davide.mygarage.feature.event.EventFormScreen
import it.davide.mygarage.feature.event.EventScreen
import it.davide.mygarage.feature.garage.GarageScreen
import it.davide.mygarage.feature.onboarding.OnboardingScreen
import it.davide.mygarage.feature.refuel.RefuelFormScreen
import it.davide.mygarage.feature.reminder.ReminderFormScreen
import it.davide.mygarage.feature.reminder.ReminderScreen
import it.davide.mygarage.feature.settings.LicensesScreen
import it.davide.mygarage.feature.settings.ReliabilityScreen
import it.davide.mygarage.feature.settings.SettingsScreen
import it.davide.mygarage.feature.stats.StatsScreen
import it.davide.mygarage.feature.vehicle.ReadingsScreen
import it.davide.mygarage.feature.vehicle.VehicleDetailScreen
import it.davide.mygarage.feature.vehicle.VehicleFormScreen
import javax.inject.Inject

private data class TopLevel(
    val route: Any,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
)

private val topLevels = listOf(
    TopLevel(GarageRoute, R.string.nav_garage, R.drawable.ic_garage, R.drawable.ic_garage_filled),
    TopLevel(CalendarRoute, R.string.nav_calendar, R.drawable.ic_calendar_month, R.drawable.ic_calendar_month_filled),
    TopLevel(StatsRoute, R.string.nav_stats, R.drawable.ic_bar_chart, R.drawable.ic_bar_chart_filled),
    TopLevel(SettingsRoute, R.string.nav_settings, R.drawable.ic_settings, R.drawable.ic_settings_filled),
)

@HiltViewModel
class RootViewModel @Inject constructor(val messages: AppMessages) : ViewModel()

@Composable
fun MyGarageRoot(
    onboardingDone: Boolean,
    pendingRoute: Any?,
    onPendingConsumed: () -> Unit,
    viewModel: RootViewModel = hiltViewModel(),
) {
    val nav = rememberNavController()
    val appNav = remember(nav) { AppNav(nav) }
    // La destinazione iniziale si decide una volta sola: finire l'onboarding non deve ricreare il grafo.
    val start: Any = remember { if (onboardingDone) GarageRoute else OnboardingRoute }
    LaunchedEffect(pendingRoute) {
        if (pendingRoute != null && onboardingDone) {
            appNav.deepLink(pendingRoute)
            onPendingConsumed()
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val current = topLevels.firstOrNull { top -> entry?.destination?.hasRoute(top.route::class) == true }
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(Unit) {
        viewModel.messages.messages.collect { m ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(resources.getString(m.text, *m.args.toTypedArray()))
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(
            Modifier.weight(1f)
                .then(if (current != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
        ) {
            CompositionLocalProvider(LocalAppNav provides appNav) {
                NavHost(
                    nav,
                    startDestination = start,
                    enterTransition = { fadeIn(tween(180)) },
                    exitTransition = { fadeOut(tween(120)) },
                ) {
                    composable<OnboardingRoute> {
                        OnboardingScreen(
                            onAddVehicle = {
                                appNav.toGarage()
                                appNav.go(VehicleFormRoute())
                            },
                            onImport = {
                                appNav.toGarage()
                                appNav.go(BackupRoute)
                            },
                            onLater = appNav::toGarage,
                        )
                    }
                    composable<GarageRoute> { GarageScreen() }
                    composable<CalendarRoute> { CalendarScreen() }
                    composable<StatsRoute> { StatsScreen() }
                    composable<SettingsRoute> { SettingsScreen() }
                    composable<VehicleRoute> { VehicleDetailScreen() }
                    composable<VehicleFormRoute> { VehicleFormScreen() }
                    composable<ReadingsRoute> { ReadingsScreen() }
                    composable<EventFormRoute> { EventFormScreen() }
                    composable<EventRoute> { EventScreen() }
                    composable<AttachmentRoute> { AttachmentScreen() }
                    composable<CustomTypesRoute> { CustomTypesScreen() }
                    composable<ReminderFormRoute> { ReminderFormScreen() }
                    composable<ReminderRoute> { ReminderScreen() }
                    composable<RefuelFormRoute> { RefuelFormScreen() }
                    composable<ComponentFormRoute> { ComponentFormScreen() }
                    composable<ComponentCompareRoute> { ComponentCompareScreen() }
                    composable<BackupRoute> { BackupScreen() }
                    composable<ReliabilityRoute> { ReliabilityScreen() }
                    composable<LicensesRoute> { LicensesScreen() }
                }
            }
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp),
            )
        }
        if (current != null) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                topLevels.forEach { top ->
                    val selected = top == current
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            nav.navigate(top.route) {
                                popUpTo<GarageRoute> { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { AppIcon(if (selected) top.selectedIcon else top.icon) },
                        label = { NavLabel(stringResource(top.label)) },
                    )
                }
            }
        }
    }
}


/** Quattro parole affiancate non possono crescere quanto il resto: oltre una certa scala si taglierebbero. */
@Composable
private fun NavLabel(text: String) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f)),
    ) { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
