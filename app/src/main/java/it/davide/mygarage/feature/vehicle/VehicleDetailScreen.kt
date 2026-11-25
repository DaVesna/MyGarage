package it.davide.mygarage.feature.vehicle

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.LocalAppStyle
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.Odometer
import it.davide.mygarage.core.designsystem.VehicleIllustration
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.navigation.AppNav
import it.davide.mygarage.core.navigation.BackupRoute
import it.davide.mygarage.core.navigation.ComponentCompareRoute
import it.davide.mygarage.core.navigation.ComponentFormRoute
import it.davide.mygarage.core.navigation.EventFormRoute
import it.davide.mygarage.core.navigation.EventRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.ReadingsRoute
import it.davide.mygarage.core.navigation.RefuelFormRoute
import it.davide.mygarage.core.navigation.ReminderFormRoute
import it.davide.mygarage.core.navigation.ReminderRoute
import it.davide.mygarage.core.navigation.VehicleFormRoute
import it.davide.mygarage.feature.component.componentsTab

private val tabs = listOf(
    R.string.vehicle_tab_overview, R.string.vehicle_tab_history, R.string.vehicle_tab_reminders,
    R.string.vehicle_tab_components, R.string.vehicle_tab_fuel,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VehicleDetailScreen(viewModel: VehicleDetailViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(viewModel.initialTab) }
    var kmDialog by rememberSaveable { mutableStateOf(viewModel.openKmDialog) }
    var fabOpen by rememberSaveable { mutableStateOf(false) }
    var filter by remember { mutableStateOf(HistoryFilter()) }
    val list = rememberLazyListState()
    val s = state

    // Cambiando scheda si torna all'inizio del contenuto, senza far ricomparire l'intestazione.
    LaunchedEffect(tab) { if (list.firstVisibleItemIndex >= 1) list.scrollToItem(1) }
    BackHandler(fabOpen) { fabOpen = false }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                AppTopBar(s?.vehicle?.name.orEmpty(), onBack = nav::back) {
                    if (s != null) VehicleMenu(s, viewModel, nav)
                }
            },
        ) { padding ->
            if (s == null) return@Scaffold
            val entries = remember(s.events, s.refuels, s.types, filter) {
                HistoryFilters.entries(s.events, s.refuels, s.types, filter)
            }
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 96.dp),
            ) {
                item(key = "header") { Header(s) { kmDialog = true } }
                stickyHeader(key = "tabs") {
                    PrimaryScrollableTabRow(
                        tab,
                        containerColor = MaterialTheme.colorScheme.background,
                        edgePadding = 8.dp,
                        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
                    ) {
                        tabs.forEachIndexed { i, label ->
                            Tab(
                                i == tab,
                                { tab = i },
                                text = { Text(stringResource(label)) },
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                when (tab) {
                    TAB_HISTORY -> historyTab(
                        s, filter, entries, { filter = it },
                        onEvent = { nav.go(EventRoute(it)) },
                        onRefuel = { nav.go(RefuelFormRoute(s.vehicle.id, it)) },
                    )
                    TAB_OVERVIEW -> overviewTab(
                        s,
                        onReminder = { nav.go(ReminderRoute(it)) },
                        onEvent = { nav.go(EventRoute(it)) },
                        onTab = { tab = it },
                    )
                    TAB_REMINDERS -> remindersTab(s) { nav.go(ReminderRoute(it)) }
                    TAB_COMPONENTS -> componentsTab(
                        s,
                        onOpen = { nav.go(ComponentFormRoute(s.vehicle.id, it)) },
                        onAdd = { k, sl -> nav.go(ComponentFormRoute(s.vehicle.id, kind = k.name, slot = sl.name)) },
                        onCompare = { k, sl -> nav.go(ComponentCompareRoute(s.vehicle.id, k.name, sl.name)) },
                    )
                    else -> item { EmptyState(R.drawable.ic_local_gas_station, stringResource(R.string.fuel_empty)) }
                }
            }
        }
        if (s != null) {
            ActionMenu(fabOpen, { fabOpen = it }) { action ->
                fabOpen = false
                when (action) {
                    R.string.fab_event -> nav.go(EventFormRoute(s.vehicle.id))
                    R.string.fab_reminder -> nav.go(ReminderFormRoute(s.vehicle.id))
                    R.string.fab_refuel -> nav.go(RefuelFormRoute(s.vehicle.id))
                    else -> kmDialog = true
                }
            }
        }
    }
    if (kmDialog) KmReadingDialog(viewModel.id, null, { kmDialog = false })
}


@Composable
private fun Header(s: VehicleDetailState, onKm: () -> Unit) {
    val v = s.vehicle
    val label = parseHexColor(v.labelColor)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (v.archived) {
            Notice(
                stringResource(R.string.vehicle_archived_notice),
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                icon = R.drawable.ic_archive,
            )
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(MaterialTheme.shapes.medium)
                .background(label.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surface))
                .livery(label, LocalAppStyle.current == AppStyle.SPORTIVO),
            contentAlignment = Alignment.Center,
        ) {
            VehicleIllustration(
                v.illustrationId, parseHexColor(v.bodyColor),
                Modifier.widthIn(max = 340.dp).fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
            )
        }
        v.brandAndModel?.let {
            Text(
                listOfNotNull(it, v.version).joinToString(" "),
                Modifier.padding(top = 10.dp, start = 16.dp, end = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            Modifier.padding(top = 8.dp).clip(controlShape)
                .clickable(onClickLabel = stringResource(R.string.km_dialog_title), onClick = onKm).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Odometer(s.last?.km)
            val caption = s.last?.let { last ->
                listOfNotNull(
                    Format.date(last.date),
                    s.estimate?.let { stringResource(R.string.odometer_estimate, Format.integer(it)) },
                ).joinToString(" · ")
            } ?: stringResource(R.string.odometer_no_data)
            Text(
                caption,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.padding(4.dp))
    }
}

/** Stile Sportivo: banda diagonale nel colore etichetta, come una livrea. */
private fun Modifier.livery(color: Color, enabled: Boolean): Modifier = if (!enabled) {
    this
} else {
    drawWithContent {
        clipRect {
            val w = size.width
            val h = size.height
            fun band(from: Float, width: Float, alpha: Float) {
                val path = Path().apply {
                    moveTo(w * from + h * 0.45f, 0f)
                    lineTo(w * (from + width) + h * 0.45f, 0f)
                    lineTo(w * (from + width) - h * 0.45f, h)
                    lineTo(w * from - h * 0.45f, h)
                    close()
                }
                drawPath(path, color.copy(alpha = alpha))
            }
            band(0.58f, 0.16f, 0.75f)
            band(0.77f, 0.035f, 0.75f)
        }
        drawContent()
    }
}

@Composable
private fun VehicleMenu(s: VehicleDetailState, viewModel: VehicleDetailViewModel, nav: AppNav) {
    var open by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val v = s.vehicle

    @Composable
    fun item(label: Int, action: () -> Unit) = DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = {
            open = false
            action()
        },
    )
    AppIconButton(R.drawable.ic_edit, stringResource(R.string.vehicle_edit), { nav.go(VehicleFormRoute(v.id)) })
    Box {
        AppIconButton(R.drawable.ic_more_vert, stringResource(R.string.more_options), { open = true })
        DropdownMenu(open, { open = false }) {
            item(R.string.vehicle_menu_readings) { nav.go(ReadingsRoute(v.id)) }
            item(if (v.askKmEnabled) R.string.vehicle_menu_ask_km_off else R.string.vehicle_menu_ask_km_on) {
                viewModel.setAskKm(!v.askKmEnabled)
            }
            if (v.archived) {
                item(R.string.vehicle_menu_restore) { viewModel.setArchived(false) }
            } else {
                item(R.string.vehicle_menu_archive) { dialog = "archive" }
            }
            item(R.string.delete) { dialog = "delete" }
        }
    }
    when (dialog) {
        "archive" -> ConfirmDialog(
            title = stringResource(R.string.vehicle_archive_title, v.name),
            text = stringResource(R.string.vehicle_archive_text),
            confirmLabel = stringResource(R.string.vehicle_menu_archive),
            onConfirm = {
                dialog = ""
                viewModel.setArchived(true)
            },
            onDismiss = { dialog = "" },
        )
        "delete" -> ConfirmDialog(
            title = stringResource(R.string.vehicle_delete_title, v.name),
            text = stringResource(R.string.vehicle_delete_text),
            confirmLabel = stringResource(R.string.vehicle_delete_confirm),
            destructive = true,
            onConfirm = {
                dialog = ""
                viewModel.delete { nav.toGarage() }
            },
            onDismiss = { dialog = "" },
        ) {
            if (!v.archived) {
                TextButton({
                    dialog = ""
                    viewModel.setArchived(true)
                }) { Text(stringResource(R.string.vehicle_delete_archive)) }
            }
            TextButton({
                dialog = ""
                nav.go(BackupRoute)
            }) { Text(stringResource(R.string.vehicle_delete_export)) }
        }
    }
}

/** FAB con le quattro azioni. */
@Composable
private fun ActionMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onAction: (Int) -> Unit,
) {
    val actions = listOf(
        R.string.fab_event to R.drawable.ic_build,
        R.string.fab_reminder to R.drawable.ic_event,
        R.string.fab_refuel to R.drawable.ic_local_gas_station,
        R.string.fab_km to R.drawable.ic_speed,
    )
    Box(Modifier.fillMaxSize()) {
        if (open) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f))
                    .clickable(
                        remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.fab_close),
                    ) { onOpenChange(false) },
            )
        }
        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedVisibility(
                open,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            ) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    actions.forEach { (label, icon) ->
                        ExtendedFloatingActionButton(
                            text = { Text(stringResource(label)) },
                            icon = { AppIcon(icon, Modifier.size(22.dp), stringResource(label)) },
                            onClick = { onAction(label) },
                            shape = controlShape,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            FloatingActionButton(
                { onOpenChange(!open) },
                shape = controlShape,
            ) {
                AppIcon(
                    if (open) R.drawable.ic_close else R.drawable.ic_add,
                    contentDescription = stringResource(if (open) R.string.fab_close else R.string.fab_open),
                )
            }
        }
    }
}
