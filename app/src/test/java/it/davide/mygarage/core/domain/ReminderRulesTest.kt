package it.davide.mygarage.core.domain

import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.database.NotificationLog
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.model.ReadingSource
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.model.VehicleType
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private fun d(text: String) = LocalDate.parse(text)

private val created = Instant.parse("2020-01-01T10:00:00Z")

private fun reminder(
    due: String? = null,
    km: Int? = null,
    kind: ReminderKind = ReminderKind.DATA,
    months: Int? = null,
    everyKm: Int? = null,
    base: RecurrenceBase = RecurrenceBase.NESSUNA,
    template: ReminderTemplate = ReminderTemplate.PERSONALIZZATA,
    offsets: String = "30,7,0",
    repeat: Boolean = true,
    id: Long = 1,
    createdAt: Instant = created,
) = Reminder(
    id = id, vehicleId = 1, seriesId = 1, template = template, title = "Prova", kind = kind,
    dueDate = due?.let(::d), dueKm = km, intervalMonths = months, intervalKm = everyKm, recurrenceBase = base,
    notifyOffsets = offsets, repeatAfterDue = repeat, createdAt = createdAt, updatedAt = createdAt,
)

class ReminderRulesTest {
    private val now = Instant.parse("2026-11-25T09:00:00Z")

    private fun next(r: Reminder, date: String, km: Int? = null, lastKm: Int? = null) =
        ReminderRules.next(r, d(date), km, lastKm, now)

    @Test
    fun `prima revisione l'ultimo giorno del mese dopo 4 anni`() {
        assertThat(ReminderRules.firstInspection(d("2021-03-15"))).isEqualTo(d("2025-03-31"))
        assertThat(ReminderRules.firstInspection(d("2020-02-29"))).isEqualTo(d("2024-02-29"))
        assertThat(ReminderRules.firstInspection(d("2021-02-10"))).isEqualTo(d("2025-02-28"))
        assertThat(ReminderRules.firstInspection(d("2022-12-31"))).isEqualTo(d("2026-12-31"))
    }

    @Test
    fun `revisioni successive ogni 2 anni a fine mese`() {
        assertThat(ReminderRules.nextInspection(d("2025-03-10"))).isEqualTo(d("2027-03-31"))
        assertThat(ReminderRules.nextInspection(d("2022-02-28"))).isEqualTo(d("2024-02-29"))
        assertThat(ReminderRules.nextInspection(d("2024-02-29"))).isEqualTo(d("2026-02-28"))
    }

    @Test
    fun `la revisione completata genera la successiva dal mese del controllo`() {
        val r = reminder(
            "2025-03-31", months = 24, base = RecurrenceBase.DA_COMPLETAMENTO, template = ReminderTemplate.REVISIONE,
        )
        assertThat(next(r, "2025-02-20")!!.dueDate).isEqualTo(d("2027-02-28"))
        assertThat(next(r, "2025-05-02")!!.dueDate).isEqualTo(d("2027-05-31"))
    }

    @Test
    fun `piano revisione per un mezzo`() {
        val today = d("2026-11-25")
        fun plan(reg: String?, last: String? = null) =
            ReminderRules.planInspection(reg?.let(::d), last?.let(::d), today)
        assertThat(plan(null)).isEqualTo(ReminderRules.InspectionPlan.Nothing)
        assertThat(plan("2024-03-15")).isEqualTo(ReminderRules.InspectionPlan.Create(d("2028-03-31")))
        // Scade a fine mese: il 25 novembre è ancora da fare.
        assertThat(plan("2022-11-03")).isEqualTo(ReminderRules.InspectionPlan.Create(d("2026-11-30")))
        assertThat(plan("2021-03-15")).isEqualTo(ReminderRules.InspectionPlan.AskLast)
        assertThat(plan("2021-03-15", "2025-03-20")).isEqualTo(ReminderRules.InspectionPlan.Create(d("2027-03-31")))
    }

    @Test
    fun `da scadenza l'anniversario non si sposta`() {
        val r = reminder("2026-12-10", months = 12, base = RecurrenceBase.DA_SCADENZA)
        assertThat(next(r, "2026-11-20")!!.dueDate).isEqualTo(d("2027-12-10"))
        assertThat(next(r, "2027-01-15")!!.dueDate).isEqualTo(d("2027-12-10"))
    }

    @Test
    fun `da completamento conta la data effettiva`() {
        val r = reminder("2026-12-10", months = 12, base = RecurrenceBase.DA_COMPLETAMENTO)
        assertThat(next(r, "2026-11-20")!!.dueDate).isEqualTo(d("2027-11-20"))
        assertThat(next(r, "2027-01-15")!!.dueDate).isEqualTo(d("2028-01-15"))
    }

    @Test
    fun `fine mese e anni bisestili`() {
        assertThat(ReminderRules.addMonths(d("2026-01-31"), 1)).isEqualTo(d("2026-02-28"))
        assertThat(ReminderRules.addMonths(d("2028-01-31"), 1)).isEqualTo(d("2028-02-29"))
        assertThat(ReminderRules.addMonths(d("2028-02-29"), 12)).isEqualTo(d("2029-02-28"))
        assertThat(ReminderRules.addMonths(d("2026-03-31"), 1)).isEqualTo(d("2026-04-30"))
        assertThat(ReminderRules.addMonths(d("2026-12-31"), 2)).isEqualTo(d("2027-02-28"))
    }

    @Test
    fun `km da scadenza e da completamento`() {
        val due = reminder(km = 40000, kind = ReminderKind.KM, everyKm = 10000, base = RecurrenceBase.DA_SCADENZA)
        assertThat(next(due, "2026-05-01", km = 39000)!!.dueKm).isEqualTo(50000)
        val done = due.copy(recurrenceBase = RecurrenceBase.DA_COMPLETAMENTO)
        assertThat(next(done, "2026-05-01", km = 39000)!!.dueKm).isEqualTo(49000)
        assertThat(next(done, "2026-05-01", km = null, lastKm = 39500)!!.dueKm).isEqualTo(49500)
        // Senza alcun dato sui km non si può calcolare nulla.
        assertThat(next(done, "2026-05-01")).isNull()
    }

    @Test
    fun `data o km genera entrambe le parti`() {
        val r = reminder(
            "2026-06-01", 40000, ReminderKind.DATA_O_KM, 12, 10000, RecurrenceBase.DA_COMPLETAMENTO,
            template = ReminderTemplate.TAGLIANDO,
        )
        val n = next(r, "2026-05-10", 38500)!!
        assertThat(n.dueDate).isEqualTo(d("2027-05-10"))
        assertThat(n.dueKm).isEqualTo(48500)
        assertThat(n.status).isEqualTo(ReminderStatus.ATTIVA)
        assertThat(n.seriesId).isEqualTo(r.seriesId)
        assertThat(ReminderRules.isUntouched(n)).isTrue()
    }

    @Test
    fun `senza ricorrenza non nasce nulla`() {
        assertThat(next(reminder("2026-06-01", months = 12), "2026-06-01")).isNull()
    }

    @Test
    fun `stati per data`() {
        val today = d("2026-11-25")
        fun state(due: String) = ReminderRules.evaluate(reminder(due), today, null, 1000)
        assertThat(state("2026-11-24").urgency).isEqualTo(Urgency.SCADUTA)
        assertThat(state("2026-11-25").urgency).isEqualTo(Urgency.IN_SCADENZA)
        assertThat(state("2026-12-25").urgency).isEqualTo(Urgency.IN_SCADENZA)
        assertThat(state("2026-12-26").urgency).isEqualTo(Urgency.OK)
        assertThat(state("2026-11-22").daysLeft).isEqualTo(-3)
    }

    @Test
    fun `stati per km e data o km`() {
        val today = d("2026-11-25")
        val r = reminder(km = 40000, kind = ReminderKind.KM)
        fun u(km: Int?) = ReminderRules.evaluate(r, today, km, 1000).urgency
        assertThat(u(39200)).isEqualTo(Urgency.VICINA)
        assertThat(u(39000)).isEqualTo(Urgency.VICINA)
        assertThat(u(38999)).isEqualTo(Urgency.OK)
        assertThat(u(40000)).isEqualTo(Urgency.VICINA)
        assertThat(u(40300)).isEqualTo(Urgency.SCADUTA)
        assertThat(u(null)).isEqualTo(Urgency.OK)
        assertThat(ReminderRules.evaluate(r, today, 39200, 1000).kmLeft).isEqualTo(800)

        val both = reminder("2027-06-01", 40000, ReminderKind.DATA_O_KM)
        val byKm = ReminderRules.evaluate(both, today, 40300, 1000)
        assertThat(byKm.urgency).isEqualTo(Urgency.SCADUTA)
        assertThat(byKm.drivenByKm).isTrue()
        val byDate = ReminderRules.evaluate(both.copy(dueDate = d("2026-11-30")), today, 39500, 1000)
        assertThat(byDate.urgency).isEqualTo(Urgency.IN_SCADENZA)
        assertThat(byDate.drivenByKm).isFalse()
    }

    @Test
    fun `una scadenza senza limiti è da completare`() {
        val s = ReminderRules.evaluate(reminder(), d("2026-11-25"), 1000, 1000)
        assertThat(s.incomplete).isTrue()
        assertThat(s.urgency).isEqualTo(Urgency.OK)
    }

    @Test
    fun `ordinamento per urgenza`() {
        val today = d("2026-11-25")
        val list = listOf(
            reminder("2027-11-25", id = 1),
            reminder(km = 40000, kind = ReminderKind.KM, id = 2),
            reminder("2026-12-01", id = 3),
            reminder("2026-11-01", id = 4),
            reminder("2026-12-20", id = 5),
        )
        val ordered = list.sortedWith(compareBy(ReminderRules.urgencyOrder) { ReminderRules.evaluate(it, today, 39500, 1000) })
        assertThat(ordered.map { it.id }).containsExactly(4L, 3L, 5L, 2L, 1L).inOrder()
    }
}

class NotificationPlannerTest {
    private val vehicle = Vehicle(
        id = 1, name = "Ténéré", type = VehicleType.MOTO, illustrationId = "x", bodyColor = "#1F1F1F",
        labelColor = "#1E88E5", createdAt = created, updatedAt = created,
    )
    private val log = mutableListOf<NotificationLog>()

    private fun run(
        today: String,
        reminders: List<Reminder> = emptyList(),
        vehicles: List<Vehicle> = listOf(vehicle),
        readings: List<OdometerReading> = emptyList(),
        askKm: Boolean = false,
    ): NotificationPlan {
        val plan = NotificationPlanner.plan(
            d(today), reminders, vehicles, mapOf(1L to readings), log.toList(), askKm, 14, ZoneOffset.UTC,
        )
        plan.reminders.forEach { p -> p.keys.forEach { log += NotificationLog(0, p.reminder.id, null, it, d(today)) } }
        plan.kmRequests.forEach { log += NotificationLog(0, null, it.vehicle.id, it.key, d(today)) }
        return plan
    }

    @Test
    fun `i preavvisi arrivano nel giorno giusto e una sola volta`() {
        val r = listOf(reminder("2026-12-31", repeat = false))
        val sent = mutableListOf<Pair<String, Long>>()
        var day = d("2026-11-20")
        while (day <= d("2027-01-10")) {
            repeat(2) { run(day.toString(), r).reminders.forEach { sent += day.toString() to it.daysLeft } }
            day = day.plusDays(1)
        }
        assertThat(sent).containsExactly("2026-12-01" to 30L, "2026-12-24" to 7L, "2026-12-31" to 0L).inOrder()
    }

    @Test
    fun `dopo la scadenza una notifica al giorno se la ripetizione è attiva`() {
        val r = listOf(reminder("2026-12-01"))
        assertThat(run("2026-12-01", r).reminders.single().daysLeft).isEqualTo(0)
        assertThat(run("2026-12-02", r).reminders.single().daysLeft).isEqualTo(-1)
        assertThat(run("2026-12-02", r).reminders).isEmpty()
        assertThat(run("2026-12-04", r).reminders.single().daysLeft).isEqualTo(-3)
    }

    @Test
    fun `un giorno saltato si recupera una volta sola`() {
        val r = listOf(reminder("2026-12-31", repeat = false))
        // Telefono spento dal 1 al 25 dicembre: mancano sia il preavviso 30 sia il 7.
        assertThat(run("2026-12-26", r).reminders.single().daysLeft).isEqualTo(5)
        assertThat(run("2026-12-27", r).reminders).isEmpty()
        // Anche il giorno stesso si recupera.
        assertThat(run("2027-01-02", r).reminders.single().daysLeft).isEqualTo(-2)
        assertThat(run("2027-01-03", r).reminders).isEmpty()
    }

    @Test
    fun `i preavvisi precedenti alla creazione non partono`() {
        val r = listOf(reminder("2026-12-05", createdAt = Instant.parse("2026-11-30T12:00:00Z")))
        assertThat(run("2026-12-01", r).reminders).isEmpty()
        assertThat(run("2026-12-05", r).reminders).hasSize(1)
    }

    @Test
    fun `domani rimanda di un giorno`() {
        val r = reminder("2026-12-01", repeat = false)
        assertThat(run("2026-12-01", listOf(r)).reminders).hasSize(1)
        val snoozed = listOf(r.copy(snoozedUntil = d("2026-12-02")))
        assertThat(run("2026-12-01", snoozed).reminders).isEmpty()
        assertThat(run("2026-12-02", snoozed).reminders.single().daysLeft).isEqualTo(-1)
        assertThat(run("2026-12-03", snoozed).reminders).isEmpty()
    }

    @Test
    fun `rinvio e ripetizione nello stesso giorno danno una sola notifica`() {
        val snoozed = listOf(reminder("2026-12-01").copy(snoozedUntil = d("2026-12-03")))
        assertThat(run("2026-12-02", snoozed).reminders).isEmpty()
        assertThat(run("2026-12-03", snoozed).reminders).hasSize(1)
        assertThat(run("2026-12-03", snoozed).reminders).isEmpty()
    }

    @Test
    fun `se cambia la data i preavvisi ripartono`() {
        assertThat(run("2026-12-24", listOf(reminder("2026-12-31"))).reminders).hasSize(1)
        val moved = listOf(reminder("2027-01-31"))
        assertThat(run("2027-01-01", moved).reminders.single().daysLeft).isEqualTo(30)
    }

    @Test
    fun `niente notifiche per archiviati, chiuse e solo km`() {
        val due = reminder("2026-12-01")
        assertThat(run("2026-12-01", listOf(due), listOf(vehicle.copy(archived = true))).reminders).isEmpty()
        assertThat(run("2026-12-01", listOf(due.copy(status = ReminderStatus.COMPLETATA))).reminders).isEmpty()
        assertThat(run("2026-12-01", listOf(due.copy(status = ReminderStatus.ANNULLATA))).reminders).isEmpty()
        assertThat(run("2026-12-01", listOf(reminder("2026-12-01", 100, ReminderKind.KM))).reminders).isEmpty()
        assertThat(run("2026-12-01", listOf(reminder("2026-12-01", 100, ReminderKind.DATA_O_KM))).reminders).hasSize(1)
    }

    @Test
    fun `richiesta km dopo N giorni e poi ogni N giorni`() {
        val readings = listOf(OdometerReading(1, 1, d("2026-11-01"), 1000, ReadingSource.MANUALE))
        assertThat(run("2026-11-15", readings = readings, askKm = true).kmRequests).isEmpty()
        assertThat(run("2026-11-16", readings = readings, askKm = true).kmRequests).hasSize(1)
        assertThat(run("2026-11-17", readings = readings, askKm = true).kmRequests).isEmpty()
        assertThat(run("2026-11-30", readings = readings, askKm = true).kmRequests).hasSize(1)
        assertThat(run("2026-12-20", readings = readings, askKm = false).kmRequests).isEmpty()
        assertThat(
            run("2026-12-20", vehicles = listOf(vehicle.copy(askKmEnabled = false)), readings = readings, askKm = true).kmRequests,
        ).isEmpty()
        assertThat(
            run("2026-12-20", vehicles = listOf(vehicle.copy(archived = true)), readings = readings, askKm = true).kmRequests,
        ).isEmpty()
    }
}
