package it.davide.mygarage.core.domain

import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.model.ReminderTemplate
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Urgenza, dalla più alla meno urgente: l'ordine conta per l'ordinamento. */
enum class Urgency { SCADUTA, IN_SCADENZA, VICINA, OK }

/**
 * Stato calcolato di una scadenza.
 * [daysLeft] e [kmLeft] sono negativi quando il limite è stato superato.
 */
data class ReminderState(
    val urgency: Urgency,
    val daysLeft: Long?,
    val kmLeft: Int?,
    /** True se l'urgenza dipende dai km e non dalla data. */
    val drivenByKm: Boolean,
    /** Scadenza creata senza data né km: va completata a mano. */
    val incomplete: Boolean,
)

object ReminderRules {
    const val SOON_DAYS = 30L
    const val INSPECTION_FIRST_YEARS = 4L
    const val INSPECTION_NEXT_MONTHS = 24

    /** Se il giorno non esiste nel mese di arrivo si usa l'ultimo del mese: è il comportamento di plusMonths. */
    fun addMonths(date: LocalDate, months: Int): LocalDate = date.plusMonths(months.toLong())

    private fun LocalDate.endOfMonth(): LocalDate = with(TemporalAdjusters.lastDayOfMonth())

    /** Prima revisione: 4 anni dopo l'immatricolazione, ultimo giorno del mese. */
    fun firstInspection(registration: LocalDate): LocalDate =
        registration.withDayOfMonth(1).plusYears(INSPECTION_FIRST_YEARS).endOfMonth()

    /** Revisioni successive: 2 anni dopo l'ultima, ultimo giorno del mese. */
    fun nextInspection(last: LocalDate): LocalDate =
        last.withDayOfMonth(1).plusMonths(INSPECTION_NEXT_MONTHS.toLong()).endOfMonth()

    fun evaluate(reminder: Reminder, today: LocalDate, lastKm: Int?, nearThreshold: Int): ReminderState {
        val daysLeft = reminder.dueDate
            ?.takeIf { reminder.kind.hasDate }
            ?.let { ChronoUnit.DAYS.between(today, it) }
        val kmLeft = if (reminder.kind.hasKm && reminder.dueKm != null && lastKm != null) reminder.dueKm - lastKm else null

        val byDate = when {
            daysLeft == null -> Urgency.OK
            daysLeft < 0 -> Urgency.SCADUTA
            daysLeft <= SOON_DAYS -> Urgency.IN_SCADENZA
            else -> Urgency.OK
        }
        val byKm = when {
            kmLeft == null -> Urgency.OK
            kmLeft < 0 -> Urgency.SCADUTA
            kmLeft <= nearThreshold -> Urgency.VICINA
            else -> Urgency.OK
        }
        val hasTarget = (reminder.kind.hasDate && reminder.dueDate != null) || (reminder.kind.hasKm && reminder.dueKm != null)
        return ReminderState(
            urgency = minOf(byDate, byKm),
            daysLeft = daysLeft,
            kmLeft = kmLeft,
            drivenByKm = byKm < byDate || daysLeft == null,
            incomplete = !hasTarget,
        )
    }

    /** Ordine di urgenza: stato, poi giorni mancanti, poi km mancanti. */
    val urgencyOrder: Comparator<ReminderState> =
        compareBy<ReminderState> { it.urgency }
            .thenBy { it.incomplete }
            .thenBy { it.daysLeft ?: Long.MAX_VALUE }
            .thenBy { it.kmLeft ?: Int.MAX_VALUE }

    /**
     * Occorrenza successiva dopo il completamento, o null se la scadenza non è ricorrente.
     * [lastKm] si usa quando il completamento non ha i km.
     */
    fun next(done: Reminder, completedDate: LocalDate, completedKm: Int?, lastKm: Int?, now: Instant): Reminder? {
        if (done.recurrenceBase == RecurrenceBase.NESSUNA) return null
        val baseKm = completedKm ?: lastKm
        val dueDate: LocalDate?
        val dueKm: Int?
        when {
            done.template == ReminderTemplate.REVISIONE && done.intervalMonths == INSPECTION_NEXT_MONTHS -> {
                dueDate = nextInspection(completedDate)
                dueKm = null
            }
            done.recurrenceBase == RecurrenceBase.DA_SCADENZA -> {
                dueDate = done.intervalMonths?.let { addMonths(done.dueDate ?: completedDate, it) }
                dueKm = done.intervalKm?.let { (done.dueKm ?: baseKm)?.plus(it) }
            }
            else -> {
                dueDate = done.intervalMonths?.let { addMonths(completedDate, it) }
                dueKm = done.intervalKm?.let { baseKm?.plus(it) }
            }
        }
        val date = dueDate.takeIf { done.kind.hasDate }
        val km = dueKm.takeIf { done.kind.hasKm }
        if (date == null && km == null) return null
        return done.copy(
            id = 0,
            dueDate = date,
            dueKm = km,
            status = ReminderStatus.ATTIVA,
            completedDate = null,
            completedKm = null,
            completedEventId = null,
            snoozedUntil = null,
            createdAt = now,
            updatedAt = now,
        )
    }

    /** L'occorrenza successiva è intatta se nessuno l'ha modificata dopo la creazione automatica. */
    fun isUntouched(reminder: Reminder): Boolean =
        reminder.status == ReminderStatus.ATTIVA && reminder.createdAt == reminder.updatedAt

    /** Cosa fare per la revisione di un mezzo che non ne ha una attiva. */
    sealed interface InspectionPlan {
        data class Create(val dueDate: LocalDate) : InspectionPlan
        data object AskLast : InspectionPlan
        data object Nothing : InspectionPlan
    }

    /** [lastInspection] è la data dell'ultimo intervento "Revisione" registrato, se c'è. */
    fun planInspection(registration: LocalDate?, lastInspection: LocalDate?, today: LocalDate): InspectionPlan {
        if (registration == null) return InspectionPlan.Nothing
        if (lastInspection != null) return InspectionPlan.Create(nextInspection(lastInspection))
        val first = firstInspection(registration)
        return if (first >= today) InspectionPlan.Create(first) else InspectionPlan.AskLast
    }
}
