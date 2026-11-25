package it.davide.mygarage.core.domain

import it.davide.mygarage.core.database.OdometerReading
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Conflitto tra i km inseriti e una lettura esistente. */
data class KmConflict(val reading: OdometerReading, val readingIsEarlier: Boolean)

/** Km percorsi in un periodo; [partial] se le letture non coprono tutto il periodo. */
data class KmInPeriod(val km: Int, val partial: Boolean)

object OdometerMath {
    private const val MIN_SPAN_DAYS = 30L
    private const val WINDOW_DAYS = 365L

    private val byDateThenKm = compareBy<OdometerReading>({ it.date }, { it.km })

    /** La lettura con la data più recente; a parità di data quella con più km. */
    fun lastKnown(readings: List<OdometerReading>): OdometerReading? = readings.maxWithOrNull(byDateThenKm)

    /** Stima dei km di oggi, o null se mancano i dati o se non direbbe nulla di nuovo. */
    fun estimateToday(readings: List<OdometerReading>, today: LocalDate): Int? {
        val last = lastKnown(readings) ?: return null
        val daysSinceLast = ChronoUnit.DAYS.between(last.date, today)
        if (daysSinceLast <= 0) return null
        val rate = kmPerDay(readings, today) ?: return null
        val estimate = last.km + (rate * daysSinceLast).roundToInt()
        return estimate.takeIf { it > last.km }
    }

    /** Media km/giorno degli ultimi 365 giorni, oppure di tutto il periodo disponibile. */
    fun kmPerDay(readings: List<OdometerReading>, today: LocalDate): Double? {
        val sorted = readings.sortedWith(byDateThenKm)
        return rate(sorted.filter { it.date >= today.minusDays(WINDOW_DAYS) }) ?: rate(sorted)
    }

    private fun rate(sorted: List<OdometerReading>): Double? {
        if (sorted.size < 2) return null
        val days = ChronoUnit.DAYS.between(sorted.first().date, sorted.last().date)
        if (days < MIN_SPAN_DAYS) return null
        val km = sorted.last().km - sorted.first().km
        return if (km < 0) null else km.toDouble() / days
    }

    /**
     * Letture incoerenti con i km inseriti: una precedente con più km o una successiva con meno km.
     * Si riportano al massimo la più significativa prima e la più significativa dopo.
     */
    fun conflicts(readings: List<OdometerReading>, date: LocalDate, km: Int, excludeId: Long? = null): List<KmConflict> {
        val others = readings.filter { it.id != excludeId }
        val before = others.filter { it.date < date && it.km > km }.maxByOrNull { it.km }
        val after = others.filter { it.date > date && it.km < km }.minByOrNull { it.km }
        return listOfNotNull(before?.let { KmConflict(it, true) }, after?.let { KmConflict(it, false) })
    }

    /** Km interpolati a una data interna all'intervallo coperto dalle letture; fuori dall'intervallo null. */
    fun interpolate(readings: List<OdometerReading>, date: LocalDate): Double? {
        val sorted = readings.sortedWith(byDateThenKm)
        val before = sorted.lastOrNull { it.date <= date } ?: return null
        if (before.date == date) return before.km.toDouble()
        val after = sorted.firstOrNull { it.date > date } ?: return null
        val span = ChronoUnit.DAYS.between(before.date, after.date).toDouble()
        val done = ChronoUnit.DAYS.between(before.date, date)
        return before.km + (after.km - before.km) * (done / span)
    }

    /**
     * Km percorsi tra l'inizio del giorno [from] e la fine del giorno [to].
     * L'inizio di [from] coincide con la fine del giorno precedente.
     */
    fun kmInPeriod(readings: List<OdometerReading>, from: LocalDate, to: LocalDate): KmInPeriod? {
        if (readings.map { it.date }.distinct().size < 2) return null
        val sorted = readings.sortedWith(byDateThenKm)
        val first = sorted.first()
        val last = sorted.last()
        val start = from.minusDays(1)
        if (to < first.date || start >= last.date) return null
        val startKm = interpolate(sorted, start) ?: first.km.toDouble()
        val endKm = interpolate(sorted, to) ?: last.km.toDouble()
        val partial = start < first.date || to > last.date
        return KmInPeriod((endKm - startKm).roundToInt().coerceAtLeast(0), partial)
    }

    /** Km per anno solare, dal primo all'ultimo anno coperto dalle letture. */
    fun kmPerYear(readings: List<OdometerReading>): Map<Int, KmInPeriod> {
        if (readings.isEmpty()) return emptyMap()
        val first = readings.minOf { it.date }.year
        val last = readings.maxOf { it.date }.year
        return (first..last).mapNotNull { year ->
            kmInPeriod(readings, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))?.let { year to it }
        }.toMap()
    }
}
