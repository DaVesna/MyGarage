package it.davide.mygarage.feature.vehicle

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.feature.reminder.ReminderRow

fun LazyListScope.remindersTab(s: VehicleDetailState, onReminder: (Long) -> Unit) {
    if (s.reminders.isEmpty()) {
        item { EmptyState(R.drawable.ic_event, stringResource(R.string.reminders_empty)) }
        return
    }
    items(s.activeReminders, key = { "a${it.reminder.id}" }) { item ->
        ReminderRow(item, s.today, { onReminder(item.reminder.id) })
        ThinDivider(Modifier.padding(start = 56.dp))
    }
    if (s.closedReminders.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.reminders_closed), Modifier.padding(start = 16.dp, top = 16.dp)) }
        items(s.closedReminders, key = { "c${it.id}" }) { r ->
            val detail = if (r.status == ReminderStatus.COMPLETATA && r.completedDate != null) {
                stringResource(R.string.reminder_completed_on, Format.date(r.completedDate))
            } else {
                stringResource(R.string.reminder_cancelled)
            }
            ListRow(
                r.title, supporting = detail,
                icon = if (r.status == ReminderStatus.COMPLETATA) R.drawable.ic_done_all else R.drawable.ic_close,
                onClick = { onReminder(r.id) },
            )
            ThinDivider(Modifier.padding(start = 56.dp))
        }
    }
}
