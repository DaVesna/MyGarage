package it.davide.mygarage.core.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.MainActivity
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.domain.NotificationPlan
import it.davide.mygarage.core.domain.PlannedKmRequest
import it.davide.mygarage.core.domain.PlannedReminder
import it.davide.mygarage.feature.reminder.ReminderText
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Crea i canali e costruisce le notifiche. */
@Singleton
class Notifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        fun channel(id: String, name: Int, description: Int, importance: Int) =
            NotificationChannel(id, context.getString(name), importance)
                .apply { this.description = context.getString(description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(
                    CHANNEL_REMINDERS, R.string.channel_reminders, R.string.channel_reminders_desc,
                    NotificationManager.IMPORTANCE_HIGH,
                ),
                channel(CHANNEL_KM, R.string.channel_km, R.string.channel_km_desc, NotificationManager.IMPORTANCE_DEFAULT),
                channel(
                    CHANNEL_SYSTEM, R.string.channel_system, R.string.channel_system_desc,
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            ),
        )
    }

    fun canNotify(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED && manager.areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    private fun post(id: Int, notification: Notification) {
        if (canNotify()) manager.notify(id, notification)
    }

    fun show(plan: NotificationPlan, today: LocalDate) {
        plan.reminders.forEach { post(reminderId(it.reminder.id), reminder(it, today)) }
        plan.kmRequests.forEach { post(kmId(it.vehicle.id), kmRequest(it, today)) }
        val lines = plan.reminders.map { "${title(it)}: ${text(it, today).replaceFirstChar { c -> c.lowercase() }}" } +
            plan.kmRequests.map { context.getString(R.string.notif_km_title, it.vehicle.name) }
        if (lines.size > 1) post(ID_SUMMARY, summary(lines))
    }

    private fun title(p: PlannedReminder) =
        context.getString(R.string.notif_reminder_title, p.reminder.title, p.vehicle.name)

    private fun text(p: PlannedReminder, today: LocalDate) =
        ReminderText.date(context.resources, p.daysLeft, p.reminder.dueDate!!, today)

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(ContextCompat.getColor(context, R.color.brand_primary))
        .setAutoCancel(true)

    private fun reminder(p: PlannedReminder, today: LocalDate): Notification {
        val id = p.reminder.id
        val text = text(p, today)
        return base(CHANNEL_REMINDERS)
            .setContentTitle(title(p))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP)
            .setContentIntent(open("reminder/$id") { putExtra(EXTRA_REMINDER, id) })
            .addAction(
                R.drawable.ic_check, context.getString(R.string.notif_done),
                open("complete/$id") {
                    putExtra(EXTRA_REMINDER, id)
                    putExtra(EXTRA_COMPLETE, true)
                    putExtra(EXTRA_NOTIFICATION, reminderId(id))
                },
            )
            .addAction(
                R.drawable.ic_snooze, context.getString(R.string.notif_tomorrow),
                action(ActionReceiver.SNOOZE, "snooze/$id") { putExtra(EXTRA_REMINDER, id) },
            )
            .build()
    }

    private fun kmRequest(r: PlannedKmRequest, today: LocalDate): Notification {
        val id = r.vehicle.id
        val text = r.last?.let {
            context.getString(R.string.notif_km_text, Format.integer(it.km), Format.dateShort(it.date, today))
        } ?: context.getString(R.string.notif_km_text_none)
        val update = open("km/$id") {
            putExtra(EXTRA_VEHICLE_KM, id)
            putExtra(EXTRA_NOTIFICATION, kmId(id))
        }
        return base(CHANNEL_KM)
            .setContentTitle(context.getString(R.string.notif_km_title, r.vehicle.name))
            .setContentText(text)
            .setGroup(GROUP)
            .setContentIntent(update)
            .addAction(R.drawable.ic_speed, context.getString(R.string.notif_km_update), update)
            .addAction(
                R.drawable.ic_notifications_off, context.getString(R.string.notif_km_stop),
                action(ActionReceiver.STOP_KM, "stopkm/$id") { putExtra(EXTRA_VEHICLE_KM, id) },
            )
            .build()
    }

    private fun summary(lines: List<String>): Notification {
        val style = NotificationCompat.InboxStyle()
        lines.forEach { style.addLine(it) }
        return base(CHANNEL_REMINDERS)
            .setContentTitle(context.resources.getQuantityString(R.plurals.notif_summary, lines.size, lines.size))
            .setContentText(lines.first())
            .setStyle(style)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(open("garage") {})
            .build()
    }

    fun showTest() = post(
        ID_TEST,
        base(CHANNEL_SYSTEM)
            .setContentTitle(context.getString(R.string.notif_test_title))
            .setContentText(context.getString(R.string.notif_test_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open("test") {})
            .build(),
    )

    fun cancel(notificationId: Int) = manager.cancel(notificationId)

    /** Toglie le notifiche mostrate di scadenze che non sono più attive. */
    fun cancelInactive(activeReminderIds: Set<Long>) {
        val keep = activeReminderIds.map(::reminderId).toSet()
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.id in REMINDER_BASE until KM_BASE && it.id !in keep }
            .forEach { manager.cancel(it.id) }
    }

    // L'URI rende diverso ogni PendingIntent: gli extra da soli non bastano a distinguerli.
    private fun open(path: String, extras: Intent.() -> Unit): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData("mygarage://$path".toUri())
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply(extras)
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun action(action: String, path: String, extras: Intent.() -> Unit): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java)
            .setAction(action)
            .setData("mygarage://$path".toUri())
            .apply(extras)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val CHANNEL_REMINDERS = "scadenze"
        const val CHANNEL_KM = "chilometri"
        const val CHANNEL_SYSTEM = "sistema"
        const val EXTRA_REMINDER = "reminder_id"
        const val EXTRA_COMPLETE = "complete"
        const val EXTRA_VEHICLE_KM = "vehicle_km"
        const val EXTRA_NOTIFICATION = "notification_id"
        private const val GROUP = "mygarage"
        private const val ID_SUMMARY = 1
        private const val ID_TEST = 2
        private const val REMINDER_BASE = 1_000
        private const val KM_BASE = 1_000_000

        fun reminderId(id: Long): Int = REMINDER_BASE + id.toInt()

        fun kmId(vehicleId: Long): Int = KM_BASE + vehicleId.toInt()
    }
}
