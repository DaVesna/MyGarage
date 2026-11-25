package it.davide.mygarage.core.domain

import it.davide.mygarage.core.database.NotificationLog
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.settings.parseOffsets
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Notifica di una scadenza da inviare; [keys] vanno scritte nel registro anti-duplicati. */
data class PlannedReminder(val reminder: Reminder, val vehicle: Vehicle, val daysLeft: Long, val keys: List<String>)

data class PlannedKmRequest(val vehicle: Vehicle, val last: OdometerReading?, val key: String)

data class NotificationPlan(val reminders: List<PlannedReminder>, val kmRequests: List<PlannedKmRequest>)

/**
 * Decide cosa notificare oggi. Non sa nulla di Android: legge i dati e il registro degli invii.
 * Chiamarlo due volte nello stesso giorno, dopo aver registrato le chiavi, non produce nulla di nuovo.
 */
object NotificationPlanner {
    fun plan(
        today: LocalDate,
        reminders: List<Reminder>,
        vehicles: List<Vehicle>,
        readings: Map<Long, List<OdometerReading>>,
        log: List<NotificationLog>,
        askKmEnabled: Boolean,
        askKmDays: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): NotificationPlan {
        val active = vehicles.filter { !it.archived }.associateBy { it.id }
        val sentByReminder = log.filter { it.reminderId != null }.groupBy({ it.reminderId!! }, { it.key })
        val planned = reminders.mapNotNull { r ->
            val vehicle = active[r.vehicleId] ?: return@mapNotNull null
            planReminder(r, vehicle, today, sentByReminder[r.id].orEmpty().toSet(), zone)
        }.sortedBy { it.daysLeft }

        val km = if (!askKmEnabled) {
            emptyList()
        } else {
            active.values.filter { it.askKmEnabled }.mapNotNull { v ->
                planKmRequest(v, readings[v.id].orEmpty(), log, today, askKmDays, zone)
            }
        }
        return NotificationPlan(planned, km)
    }

    private fun planReminder(
        r: Reminder,
        vehicle: Vehicle,
        today: LocalDate,
        sent: Set<String>,
        zone: ZoneId,
    ): PlannedReminder? {
        if (r.status != ReminderStatus.ATTIVA || !r.kind.hasDate) return null
        val due = r.dueDate ?: return null
        val snoozed = r.snoozedUntil
        if (snoozed != null && snoozed > today) return null

        val daysLeft = ChronoUnit.DAYS.between(today, due)
        val createdOn = r.createdAt.atZone(zone).toLocalDate()
        // I preavvisi già passati quando la scadenza è stata creata non hanno senso.
        val reached = parseOffsets(r.notifyOffsets)
            .map { it to due.minusDays(it.toLong()) }
            .filter { (_, day) -> day <= today && day >= createdOn }
            .map { (offset, _) -> "pre:$offset:$due" }

        val keys = buildList {
            addAll(reached)
            if (daysLeft < 0 && r.repeatAfterDue) add("post:$today")
            if (snoozed != null) add("snooze:$snoozed")
        }
        // Conta solo il preavviso più recente: se il telefono era spento si recupera un avviso, non tutti.
        val trigger = listOfNotNull(
            reached.lastOrNull(),
            "post:$today".takeIf { daysLeft < 0 && r.repeatAfterDue },
            snoozed?.let { "snooze:$it" },
        )
        if (trigger.none { it !in sent }) return null
        // Una notifica già partita oggi (per un altro motivo) basta.
        if ("day:$today" in sent) return null
        return PlannedReminder(r, vehicle, daysLeft, (keys + "day:$today").filter { it !in sent })
    }

    private fun planKmRequest(
        vehicle: Vehicle,
        readings: List<OdometerReading>,
        log: List<NotificationLog>,
        today: LocalDate,
        days: Int,
        zone: ZoneId,
    ): PlannedKmRequest? {
        val last = OdometerMath.lastKnown(readings)
        val since = last?.date ?: vehicle.createdAt.atZone(zone).toLocalDate()
        if (ChronoUnit.DAYS.between(since, today) <= days) return null
        val lastAsked = log.filter { it.vehicleId == vehicle.id && it.reminderId == null && it.key.startsWith("km:") }
            .maxOfOrNull { it.sentDate }
        if (lastAsked != null && ChronoUnit.DAYS.between(lastAsked, today) < days) return null
        return PlannedKmRequest(vehicle, last, "km:$today")
    }
}
