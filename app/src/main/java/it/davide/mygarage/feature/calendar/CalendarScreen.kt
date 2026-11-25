package it.davide.mygarage.feature.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ChipScrollRow
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.LabelDot
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.designsystem.tabular
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.navigation.AppNav
import it.davide.mygarage.core.navigation.EventFormRoute
import it.davide.mygarage.core.navigation.EventRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.core.navigation.RefuelFormRoute
import it.davide.mygarage.core.navigation.ReminderFormRoute
import it.davide.mygarage.core.navigation.ReminderRoute
import it.davide.mygarage.feature.event.eventCategory
import it.davide.mygarage.feature.event.eventTitle
import it.davide.mygarage.feature.reminder.ReminderText
import it.davide.mygarage.feature.reminder.statusColor
import it.davide.mygarage.feature.reminder.statusIcon
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private const val VIEW_MONTH = 0
private const val VIEW_LIST = 1
private const val MONTHS_BACK = 240L
private const val MONTHS_AHEAD = 120L

@Composable
fun CalendarScreen(viewModel: CalendarViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    var view by rememberSaveable { mutableIntStateOf(VIEW_MONTH) }
    var selectedText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var todayRequest by rememberSaveable { mutableIntStateOf(0) }
    var creating by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = LocalDate.parse(selectedText)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(stringResource(R.string.nav_calendar)) {
                AppIconButton(R.drawable.ic_today, stringResource(R.string.today), {
                    selectedText = LocalDate.now().toString()
                    todayRequest++
                })
            }
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!s.hasAny && s.vehicles.isEmpty()) {
                EmptyState(R.drawable.ic_calendar_month, stringResource(R.string.calendar_empty))
                return@Column
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf(R.string.calendar_month, R.string.calendar_list).forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = view == i,
                        onClick = { view = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 2, MaterialTheme.shapes.small),
                    ) { Text(stringResource(label)) }
                }
            }
            Filters(s, filter, viewModel::setFilter)
            if (view == VIEW_MONTH) {
                MonthView(
                    s, selected, todayRequest,
                    onSelect = { selectedText = it.toString() },
                    onLongPress = {
                        selectedText = it.toString()
                        creating = it.toString()
                    },
                    onOpen = { open(nav, it) },
                )
            } else {
                ListView(s, todayRequest) { open(nav, it) }
            }
        }
    }
    val s = state
    val date = creating
    if (s != null && date != null) {
        CreateDialog(LocalDate.parse(date), s.vehicles.filter { !it.archived }, nav) { creating = null }
    }
}

private fun open(nav: AppNav, item: CalendarItem) = when (item) {
    is CalendarItem.Due -> nav.go(ReminderRoute(item.reminder.id))
    is CalendarItem.Event -> nav.go(EventRoute(item.event.event.id))
    is CalendarItem.Fuel -> nav.go(RefuelFormRoute(item.vehicle.id, item.refuel.refuel.id))
}

@Composable
private fun Filters(s: CalendarState, f: CalendarFilter, set: ((CalendarFilter) -> CalendarFilter) -> Unit) {
    @Composable
    fun chip(selected: Boolean, label: String, onClick: () -> Unit, leading: @Composable (() -> Unit)? = null) =
        FilterChip(selected, onClick, { Text(label) }, shape = controlShape, leadingIcon = leading)

    ChipScrollRow {
        s.vehicles.forEach { v ->
            chip(
                v.id in f.vehicles, v.name,
                { set { it.copy(vehicles = if (v.id in it.vehicles) it.vehicles - v.id else it.vehicles + v.id) } },
            ) { LabelDot(parseHexColor(v.labelColor), size = 12.dp) }
        }
        chip(f.reminders, stringResource(R.string.filter_reminders), { set { it.copy(reminders = !it.reminders) } })
        chip(f.events, stringResource(R.string.filter_events), { set { it.copy(events = !it.events) } })
        chip(f.refuels, stringResource(R.string.filter_refuels_short), { set { it.copy(refuels = !it.refuels) } })
        chip(f.archived, stringResource(R.string.filter_archived), { set { it.copy(archived = !it.archived) } })
    }
}

@Composable
private fun MonthView(
    s: CalendarState,
    selected: LocalDate,
    todayRequest: Int,
    onSelect: (LocalDate) -> Unit,
    onLongPress: (LocalDate) -> Unit,
    onOpen: (CalendarItem) -> Unit,
) {
    val current = remember { YearMonth.now() }
    val calendar = rememberCalendarState(
        startMonth = current.minusMonths(MONTHS_BACK),
        endMonth = current.plusMonths(MONTHS_AHEAD),
        firstVisibleMonth = YearMonth.from(selected),
        firstDayOfWeek = DayOfWeek.MONDAY,
    )
    val scope = rememberCoroutineScope()
    LaunchedEffect(todayRequest) {
        if (todayRequest > 0) calendar.animateScrollToMonth(YearMonth.from(selected))
    }
    val visible = calendar.firstVisibleMonth.yearMonth
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconButton(
                    R.drawable.ic_chevron_left, stringResource(R.string.calendar_previous),
                    { scope.launch { calendar.animateScrollToMonth(visible.minusMonths(1)) } },
                )
                Text(
                    Format.monthYear(visible.atDay(1)).replaceFirstChar { it.uppercase() },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                AppIconButton(
                    R.drawable.ic_chevron_right, stringResource(R.string.calendar_next),
                    { scope.launch { calendar.animateScrollToMonth(visible.plusMonths(1)) } },
                )
            }
            WeekHeader()
            HorizontalCalendar(
                state = calendar,
                modifier = Modifier.padding(horizontal = 8.dp),
                dayContent = { day ->
                    DayCell(day, s, day.date == selected, { onSelect(day.date) }, { onLongPress(day.date) })
                },
            )
            ThinDivider(Modifier.padding(top = 8.dp))
            Text(
                Format.weekday(selected).replaceFirstChar { it.uppercase() },
                Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        val agenda = s.byDate[selected].orEmpty()
        if (agenda.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.calendar_day_empty),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(agenda, key = { it.key }) { item -> ItemRow(item, s, showDate = false) { onOpen(item) } }
    }
}

@Composable
private fun WeekHeader() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        DayOfWeek.entries.forEach { d ->
            val name = d.getDisplayName(TextStyle.FULL_STANDALONE, Format.locale)
            Text(
                d.getDisplayName(TextStyle.SHORT_STANDALONE, Format.locale),
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = name },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayCell(
    day: CalendarDay,
    s: CalendarState,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val items = s.byDate[day.date].orEmpty()
    val inMonth = day.position == DayPosition.MonthDate
    val isToday = day.date == s.today
    val count = pluralStringResource(R.plurals.calendar_items, items.size, items.size)
    val description = if (items.isEmpty()) Format.weekday(day.date) else "${Format.weekday(day.date)}, $count"
    val longLabel = stringResource(R.string.calendar_create)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(controlShape)
            .combinedClickable(
                enabled = inMonth, onClick = onClick, onLongClick = onLongPress, onLongClickLabel = longLabel,
            )
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .alpha(if (inMonth) 1f else 0.35f)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val scheme = MaterialTheme.colorScheme
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .background(if (selected && inMonth) scheme.primary else Color.Transparent)
                .then(if (isToday && inMonth) Modifier.border(1.5.dp, scheme.primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.date.dayOfMonth.toString(),
                // Il numero sta in un cerchio fisso: oltre una certa scala non cresce più.
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp).tabular(),
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = if (selected && inMonth) scheme.onPrimary else scheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
        Row(
            Modifier.heightIn(min = 12.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.take(3).forEach { LabelDot(parseHexColor(it.vehicle.labelColor), size = 7.dp) }
            if (items.size > 3) {
                Text("+${items.size - 3}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), maxLines = 1)
            }
        }
    }
}

/** Cronologia continua, centrata su oggi. */
@Composable
private fun ListView(s: CalendarState, todayRequest: Int, onOpen: (CalendarItem) -> Unit) {
    if (s.items.isEmpty()) {
        EmptyState(R.drawable.ic_list, stringResource(R.string.calendar_list_empty))
        return
    }
    val rows = remember(s.items, s.today) {
        buildList<Any> {
            var month: YearMonth? = null
            var todayDone = false
            s.items.forEach { item ->
                if (!todayDone && item.date >= s.today) {
                    add(s.today)
                    todayDone = true
                }
                val ym = YearMonth.from(item.date)
                if (ym != month) {
                    add(ym)
                    month = ym
                }
                add(item)
            }
            if (!todayDone) add(s.today)
        }
    }
    val todayIndex = rows.indexOfFirst { it is LocalDate }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (todayIndex - 2).coerceAtLeast(0))
    LaunchedEffect(todayRequest) {
        if (todayRequest > 0) list.animateScrollToItem((todayIndex - 2).coerceAtLeast(0))
    }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
        items(rows, key = { r -> if (r is CalendarItem) r.key else r.toString() }) { row ->
            when (row) {
                is YearMonth -> Text(
                    Format.monthYear(row.atDay(1)).replaceFirstChar { it.uppercase() },
                    Modifier.padding(start = 16.dp, top = 16.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                is LocalDate -> TodayDivider(row)
                is CalendarItem -> ItemRow(row, s, showDate = true) { onOpen(row) }
            }
        }
    }
}

@Composable
private fun TodayDivider(today: LocalDate) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "${stringResource(R.string.today)}, ${Format.date(today)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.tertiary,
        )
        Box(Modifier.weight(1f).heightIn(min = 2.dp).background(MaterialTheme.colorScheme.tertiary))
    }
}

@Composable
private fun ItemRow(item: CalendarItem, s: CalendarState, showDate: Boolean, onClick: () -> Unit) {
    val res = LocalResources.current
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val title: String
    val detail: String
    val icon: Int
    val tint: Color
    when (item) {
        is CalendarItem.Due -> {
            val done = item.reminder.status == ReminderStatus.COMPLETATA
            title = item.reminder.title
            detail = when {
                done -> stringResource(R.string.calendar_done)
                else -> ReminderText.date(res, item.state.daysLeft ?: 0, item.date, s.today)
            }
            icon = if (done) R.drawable.ic_done_all else item.state.statusIcon
            tint = if (done) neutral else statusColor(item.state)
        }
        is CalendarItem.Event -> {
            title = eventTitle(item.event, s.types)
            detail = listOfNotNull(
                item.event.km?.let { Format.km(it) }, item.event.costCents?.let { Format.money(it) },
            ).joinToString(" · ").ifEmpty { stringResource(R.string.fab_event) }
            icon = (eventCategory(item.event, s.types) ?: Category.CONTROLLI).icon
            tint = neutral
        }
        is CalendarItem.Fuel -> {
            val f = item.refuel.refuel
            title = stringResource(R.string.fab_refuel)
            detail = "${stringResource(f.fuel.label)}, ${Format.money(f.totalCents)}"
            icon = R.drawable.ic_local_gas_station
            tint = neutral
        }
    }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDate) DateBox(item.date)
            AppIcon(icon, Modifier.size(24.dp), tint = tint)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LabelDot(parseHexColor(item.vehicle.labelColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${item.vehicle.name} · $detail", style = MaterialTheme.typography.bodyMedium, color = neutral,
                    )
                }
            }
        }
        ThinDivider(Modifier.padding(start = 56.dp))
    }
}

@Composable
private fun DateBox(date: LocalDate) {
    Column(Modifier.width(44.dp).padding(end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium.tabular())
        Text(
            date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, Format.locale),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Pressione lunga su un giorno: cosa creare e, per un intervento, su quale mezzo. */
@Composable
private fun CreateDialog(date: LocalDate, vehicles: List<Vehicle>, nav: AppNav, onDismiss: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Format.weekday(date).replaceFirstChar { it.uppercase() }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    vehicles.isEmpty() -> Text(stringResource(R.string.calendar_need_vehicle))
                    choosing -> vehicles.forEach { v ->
                        ListRow(v.name, icon = v.type.icon, onClick = {
                            onDismiss()
                            nav.go(EventFormRoute(v.id, date = date.toString()))
                        })
                    }
                    else -> {
                        PrimaryButton(
                            stringResource(R.string.reminder_new),
                            {
                                onDismiss()
                                nav.go(ReminderFormRoute(vehicles.singleOrNull()?.id ?: 0, date = date.toString()))
                            },
                            Modifier.fillMaxWidth(),
                        )
                        PrimaryButton(
                            stringResource(R.string.event_new),
                            {
                                val only = vehicles.singleOrNull()
                                if (only != null) {
                                    onDismiss()
                                    nav.go(EventFormRoute(only.id, date = date.toString()))
                                } else {
                                    choosing = true
                                }
                            },
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
