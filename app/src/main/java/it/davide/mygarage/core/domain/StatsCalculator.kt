package it.davide.mygarage.core.domain

import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.model.Category
import java.time.LocalDate
import java.time.YearMonth

data class DateRange(val from: LocalDate, val to: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in from..to
}

sealed interface StatsPeriod {
    data object Last12Months : StatsPeriod
    data class Year(val year: Int) : StatsPeriod
    data object All : StatsPeriod

    /** Null significa nessun limite. Gli ultimi 12 mesi sono mesi interi, quello corrente compreso. */
    fun range(today: LocalDate): DateRange? = when (this) {
        Last12Months -> DateRange(YearMonth.from(today).minusMonths(11).atDay(1), YearMonth.from(today).atEndOfMonth())
        is Year -> DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        All -> null
    }
}

/** Spesa di un mese o di un anno. [month] è null quando la barra rappresenta un anno. */
data class SpendBucket(val year: Int, val month: Int?, val maintenanceCents: Long, val fuelCents: Long) {
    val total: Long get() = maintenanceCents + fuelCents
}

/** [category] null = "Non ripartito". */
data class CategorySpend(val category: Category?, val cents: Long)

data class StatsResult(
    val km: KmInPeriod?,
    val maintenanceCents: Long,
    val fuelCents: Long,
    /** Centesimi al km, con decimali; null se mancano i km. */
    val costPerKmCents: Double?,
    val spend: List<SpendBucket>,
    val byCategory: List<CategorySpend>,
    val kmPerYear: Map<Int, Int>,
) {
    val totalCents: Long get() = maintenanceCents + fuelCents
}

object StatsCalculator {
    fun compute(
        events: List<EventWithDetails>,
        refuels: List<RefuelWithKm>,
        readingsByVehicle: Map<Long, List<OdometerReading>>,
        categoryOf: (Long) -> Category?,
        period: StatsPeriod,
        today: LocalDate,
    ): StatsResult {
        val range = period.range(today)
        val ev = events.filter { range == null || it.event.date in range }
        val rf = refuels.filter { range == null || it.refuel.date in range }
        val maintenance = ev.sumOf { it.costCents ?: 0 }
        val fuel = rf.sumOf { it.refuel.totalCents }
        val km = kmTotal(readingsByVehicle, range, today)
        return StatsResult(
            km = km,
            maintenanceCents = maintenance,
            fuelCents = fuel,
            costPerKmCents = km?.takeIf { it.km > 0 && maintenance + fuel > 0 }?.let { (maintenance + fuel).toDouble() / it.km },
            spend = spend(ev, rf, period, today),
            byCategory = byCategory(ev, categoryOf),
            kmPerYear = kmPerYear(readingsByVehicle),
        )
    }

    private fun kmTotal(readings: Map<Long, List<OdometerReading>>, range: DateRange?, today: LocalDate): KmInPeriod? {
        val parts = readings.values.map { list ->
            if (range == null) {
                list.map { it.date }.distinct().takeIf { it.size >= 2 }
                    ?.let { OdometerMath.kmInPeriod(list, it.min().plusDays(1), it.max()) }
                    ?.copy(partial = false)
            } else {
                OdometerMath.kmInPeriod(list, range.from, minOf(range.to, today))
            }
        }
        val known = parts.filterNotNull()
        if (known.isEmpty()) return null
        return KmInPeriod(known.sumOf { it.km }, partial = known.any { it.partial } || known.size < parts.size)
    }

    private fun spend(
        events: List<EventWithDetails>,
        refuels: List<RefuelWithKm>,
        period: StatsPeriod,
        today: LocalDate,
    ): List<SpendBucket> {
        val range = period.range(today)
        if (range != null) {
            val start = YearMonth.from(range.from)
            return (0L..11L).map { start.plusMonths(it) }.map { ym ->
                SpendBucket(
                    ym.year,
                    ym.monthValue,
                    events.filter { YearMonth.from(it.event.date) == ym }.sumOf { it.costCents ?: 0 },
                    refuels.filter { YearMonth.from(it.refuel.date) == ym }.sumOf { it.refuel.totalCents },
                )
            }
        }
        val years = events.map { it.event.date.year } + refuels.map { it.refuel.date.year }
        if (years.isEmpty()) return emptyList()
        return (years.min()..years.max()).map { y ->
            SpendBucket(
                y,
                null,
                events.filter { it.event.date.year == y }.sumOf { it.costCents ?: 0 },
                refuels.filter { it.refuel.date.year == y }.sumOf { it.refuel.totalCents },
            )
        }
    }

    /** Il costo delle voci va alla loro categoria; la parte di totale non attribuita va su "Non ripartito". */
    fun byCategory(events: List<EventWithDetails>, categoryOf: (Long) -> Category?): List<CategorySpend> {
        val sums = mutableMapOf<Category?, Long>()
        events.forEach { e ->
            val total = e.costCents ?: return@forEach
            val costs = e.items.filter { it.costCents != null }
            costs.forEach { item ->
                sums.merge(categoryOf(item.interventionTypeId), item.costCents!!, Long::plus)
            }
            val rest = total - costs.sumOf { it.costCents!! }
            // Uno sconto sul totale produce un resto negativo: si sottrae, così la somma torna sempre.
            if (rest != 0L) {
                val single = e.items.singleOrNull()
                // Con una sola voce non c'è nulla da ripartire: il totale è suo.
                val key = if (single != null) categoryOf(single.interventionTypeId) else null
                sums.merge(key, rest, Long::plus)
            }
        }
        return sums.filterValues { it != 0L }.map { CategorySpend(it.key, it.value) }.sortedByDescending { it.cents }
    }

    private fun kmPerYear(readings: Map<Long, List<OdometerReading>>): Map<Int, Int> {
        val sums = sortedMapOf<Int, Int>()
        readings.values.forEach { list ->
            OdometerMath.kmPerYear(list).forEach { (year, km) -> sums.merge(year, km.km, Int::plus) }
        }
        return sums
    }
}
