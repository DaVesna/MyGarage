package it.davide.mygarage.feature.reminder

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.LabelDot
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.designsystem.urgencyColor
import it.davide.mygarage.core.domain.ReminderState
import it.davide.mygarage.core.domain.Urgency
import java.time.LocalDate

/** Scadenza con il mezzo e lo stato già calcolato. */
data class ReminderItem(val reminder: Reminder, val vehicle: Vehicle, val state: ReminderState)

@get:StringRes
val Urgency.label: Int
    get() = when (this) {
        Urgency.SCADUTA -> R.string.status_overdue
        Urgency.IN_SCADENZA -> R.string.status_soon
        Urgency.VICINA -> R.string.status_near
        Urgency.OK -> R.string.status_ok
    }

object ReminderText {
    /** "Scade tra 7 giorni (16 nov)", "Scaduta da 3 giorni (22 nov)", "Scade il 3 mag 2027". */
    fun date(res: Resources, daysLeft: Long, due: LocalDate, today: LocalDate): String {
        val date = Format.dateShort(due, today)
        val days = daysLeft.toInt()
        return when {
            days == 0 -> res.getString(R.string.due_today)
            days == 1 -> "${res.getString(R.string.due_tomorrow)} ($date)"
            days == -1 -> "${res.getString(R.string.due_yesterday)} ($date)"
            days < 0 -> "${res.getQuantityString(R.plurals.due_days_ago, -days, -days)} ($date)"
            days <= 60 -> "${res.getQuantityString(R.plurals.due_in_days, days, days)} ($date)"
            else -> res.getString(R.string.due_on, date)
        }
    }

    fun km(res: Resources, kmLeft: Int): String = when {
        kmLeft > 0 -> res.getString(R.string.km_left, Format.integer(kmLeft))
        kmLeft == 0 -> res.getString(R.string.km_reached)
        else -> res.getString(R.string.km_exceeded, Format.integer(-kmLeft))
    }

    /** La parte più urgente per prima; le altre dopo un punto. */
    fun summary(res: Resources, reminder: Reminder, state: ReminderState, today: LocalDate): String {
        if (state.incomplete) return res.getString(R.string.due_missing)
        val date = state.daysLeft?.let { date(res, it, reminder.dueDate!!, today) }
        val km = when {
            state.kmLeft != null -> km(res, state.kmLeft)
            reminder.kind.hasKm && reminder.dueKm != null -> res.getString(R.string.km_due_at, Format.integer(reminder.dueKm))
            else -> null
        }
        val parts = if (state.drivenByKm) listOfNotNull(km, date) else listOfNotNull(date, km)
        return parts.joinToString(" · ")
    }
}

@Composable
fun reminderSummary(item: ReminderItem, today: LocalDate): String =
    ReminderText.summary(LocalResources.current, item.reminder, item.state, today)

/** Riga di scadenza: icona di stato, titolo, testo con lo stato. Il mezzo si mostra solo dove serve. */
@Composable
fun ReminderRow(
    item: ReminderItem,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showVehicle: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val color = statusColor(item.state)
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            item.state.statusIcon,
            Modifier.size(24.dp),
            contentDescription = stringResource(if (item.state.incomplete) R.string.due_missing else item.state.urgency.label),
            tint = color,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.reminder.title, style = MaterialTheme.typography.bodyLarge)
            if (showVehicle) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LabelDot(parseHexColor(item.vehicle.labelColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        item.vehicle.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                reminderSummary(item, today),
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.state.urgency == Urgency.OK) MaterialTheme.colorScheme.onSurfaceVariant else color,
            )
        }
        trailing?.invoke()
    }
}

/** Una scadenza senza data né km non è "a posto": ha un'icona a parte, che invita a completarla. */
val ReminderState.statusIcon: Int
    get() = if (incomplete) R.drawable.ic_help else urgency.icon

@Composable
fun statusColor(state: ReminderState): Color =
    if (state.incomplete) MaterialTheme.colorScheme.onSurfaceVariant else urgencyColor(state.urgency)
