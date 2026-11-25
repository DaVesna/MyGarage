package it.davide.mygarage.feature.garage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.VehicleIllustration
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.designsystem.urgencyColor
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.domain.Urgency
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.navigation.BackupRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.ReminderRoute
import it.davide.mygarage.core.navigation.VehicleFormRoute
import it.davide.mygarage.core.navigation.VehicleRoute
import it.davide.mygarage.core.settings.AppSettings
import it.davide.mygarage.core.settings.SettingsRepository
import it.davide.mygarage.feature.reminder.ReminderItem
import it.davide.mygarage.feature.reminder.ReminderRow
import it.davide.mygarage.feature.reminder.reminderSummary
import it.davide.mygarage.feature.reminder.statusColor
import it.davide.mygarage.feature.reminder.statusIcon
import it.davide.mygarage.feature.vehicle.VehicleStage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class VehicleCardData(val vehicle: Vehicle, val km: Int?, val top: ReminderItem?)

data class GarageState(
    val today: LocalDate,
    val active: List<VehicleCardData>,
    val archived: List<VehicleCardData>,
    val upcoming: List<ReminderItem>,
    val banner: BackupBanner,
)

@HiltViewModel
class GarageViewModel @Inject constructor(
    vehicles: VehicleRepository,
    odometer: OdometerRepository,
    reminders: ReminderRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    val state = combine(
        vehicles.observeAll(), odometer.observeAll(), reminders.observeAll(), settings.settings,
    ) { vs, readings, rs, s ->
        val today = clock.today()
        val lastKm = readings.groupBy { it.vehicleId }.mapValues { OdometerMath.lastKnown(it.value)?.km }
        val byId = vs.associateBy { it.id }
        val items = rs.filter { it.status == ReminderStatus.ATTIVA }.mapNotNull { r ->
            val v = byId[r.vehicleId] ?: return@mapNotNull null
            ReminderItem(r, v, ReminderRules.evaluate(r, today, lastKm[v.id], s.nearKmThreshold))
        }.sortedWith(compareBy(ReminderRules.urgencyOrder) { it.state })
        val topByVehicle = items.groupBy { it.vehicle.id }.mapValues { it.value.first() }
        val cards = vs.map { VehicleCardData(it, lastKm[it.id], topByVehicle[it.id]) }
        GarageState(
            today = today,
            active = cards.filter { !it.vehicle.archived },
            archived = cards.filter { it.vehicle.archived },
            upcoming = items.filter { !it.vehicle.archived }.take(MAX_UPCOMING),
            banner = BackupBanner.compute(s, vs, today, clock.zone),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun hideBanner() {
        viewModelScope.launch {
            settings.update { it.copy(backupBannerHiddenUntil = clock.today().plusDays(BackupBanner.HIDE_DAYS)) }
        }
    }

    private companion object {
        const val MAX_UPCOMING = 5
    }
}

@Composable
fun GarageScreen(viewModel: GarageViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showArchived by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(stringResource(R.string.nav_garage)) {
                if (!state?.archived.isNullOrEmpty()) ArchivedMenu(showArchived) { showArchived = !showArchived }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.garage_add_vehicle)) },
                icon = { AppIcon(R.drawable.ic_add, contentDescription = stringResource(R.string.garage_add_vehicle)) },
                onClick = { nav.go(VehicleFormRoute()) },
                shape = controlShape,
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        LazyVerticalGrid(
            // Con il testo molto grande due colonne spezzerebbero le parole.
            columns = GridCells.Adaptive(if (LocalDensity.current.fontScale > 1.5f) 300.dp else 164.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.banner != BackupBanner.NONE) {
                fullWidth { Banner(s.banner, { nav.go(BackupRoute) }, viewModel::hideBanner) }
            }
            if (s.active.isEmpty()) {
                fullWidth {
                    EmptyState(
                        R.drawable.ic_garage,
                        stringResource(R.string.garage_empty),
                        title = stringResource(R.string.garage_empty_title),
                    )
                }
            } else {
                fullWidth { Upcoming(s) { nav.go(ReminderRoute(it.reminder.id)) } }
                fullWidth { SectionTitle(stringResource(R.string.garage_vehicles)) }
                items(s.active, key = { it.vehicle.id }) { card ->
                    VehicleCard(card, s.today, { nav.go(VehicleRoute(card.vehicle.id)) })
                }
            }
            if (showArchived && s.archived.isNotEmpty()) {
                fullWidth { SectionTitle(stringResource(R.string.garage_archived)) }
                items(s.archived, key = { it.vehicle.id }) { card ->
                    VehicleCard(card, s.today, { nav.go(VehicleRoute(card.vehicle.id)) }, Modifier.alpha(0.7f))
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun ArchivedMenu(showing: Boolean, onToggle: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AppIconButton(R.drawable.ic_more_vert, stringResource(R.string.more_options), { open = true })
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (showing) R.string.garage_hide_archived else R.string.garage_show_archived)) },
                onClick = {
                    onToggle()
                    open = false
                },
            )
        }
    }
}

@Composable
private fun Upcoming(s: GarageState, onClick: (ReminderItem) -> Unit) {
    Column {
        SectionTitle(stringResource(R.string.garage_upcoming))
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
        ) {
            if (s.upcoming.isEmpty()) {
                Text(
                    stringResource(R.string.garage_upcoming_empty),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column {
                    s.upcoming.forEachIndexed { i, item ->
                        if (i > 0) ThinDivider(Modifier.padding(start = 56.dp))
                        ReminderRow(item, s.today, { onClick(item) }, showVehicle = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleCard(data: VehicleCardData, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val v = data.vehicle
    Surface(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            VehicleStage(parseHexColor(v.labelColor), Modifier.fillMaxWidth()) {
                VehicleIllustration(
                    v.illustrationId, parseHexColor(v.bodyColor),
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    v.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                v.brandAndModel?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    data.km?.let { Format.km(it) } ?: stringResource(R.string.garage_no_km),
                    style = MaterialTheme.typography.bodyMedium,
                )
                CardStatus(data.top, today)
            }
        }
    }
}

@Composable
private fun CardStatus(top: ReminderItem?, today: LocalDate) {
    val urgency = top?.state?.urgency ?: Urgency.OK
    val color = top?.let { statusColor(it.state) } ?: urgencyColor(urgency)
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
        AppIcon(top?.state?.statusIcon ?: urgency.icon, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(6.dp))
        val text = if (top == null) {
            stringResource(R.string.garage_nothing_due)
        } else {
            "${top.reminder.title}: ${reminderSummary(top, today).replaceFirstChar { it.lowercase() }}"
        }
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (urgency == Urgency.OK) MaterialTheme.colorScheme.onSurfaceVariant else color,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Promemoria discreto per l'export, quando è passato troppo tempo dall'ultimo. */
enum class BackupBanner {
    NONE, OLD, NEVER;

    companion object {
        const val MAX_DAYS = 60L
        const val HIDE_DAYS = 30L

        fun compute(s: AppSettings, vehicles: List<Vehicle>, today: LocalDate, zone: ZoneId): BackupBanner {
            if (vehicles.isEmpty()) return NONE
            if (s.backupBannerHiddenUntil != null && today < s.backupBannerHiddenUntil) return NONE
            // Senza export si conta da quando esiste il primo mezzo.
            val since = (s.lastExportAt ?: vehicles.minOf { it.createdAt }).atZone(zone).toLocalDate()
            if (ChronoUnit.DAYS.between(since, today) <= MAX_DAYS) return NONE
            return if (s.lastExportAt == null) NEVER else OLD
        }
    }
}

@Composable
private fun Banner(banner: BackupBanner, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Notice(
        stringResource(if (banner == BackupBanner.NEVER) R.string.backup_banner_never else R.string.backup_banner),
        icon = R.drawable.ic_backup,
        onDismiss = onDismiss,
        action = { TextButton(onOpen) { Text(stringResource(R.string.backup_banner_action)) } },
    )
}
