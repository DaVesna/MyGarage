package it.davide.mygarage.core.domain

import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.database.ComponentPeriod
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.MaintenanceEvent
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.ReadingSource
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private fun d(text: String) = LocalDate.parse(text)

private var nextId = 1L

private fun reading(date: String, km: Int, vehicle: Long = 1) =
    OdometerReading(nextId++, vehicle, d(date), km, ReadingSource.MANUALE)

class OdometerMathTest {
    @Test
    fun `ultimo km noto per data poi per km`() {
        val list = listOf(reading("2026-10-12", 38200), reading("2026-10-12", 38250), reading("2026-09-01", 99999))
        assertThat(OdometerMath.lastKnown(list)!!.km).isEqualTo(38250)
        assertThat(OdometerMath.lastKnown(emptyList())).isNull()
    }

    @Test
    fun `stima di oggi dalla media giornaliera`() {
        val list = listOf(reading("2026-01-01", 10000), reading("2026-04-11", 11000))
        assertThat(OdometerMath.estimateToday(list, d("2026-04-21"))).isEqualTo(11100)
    }

    @Test
    fun `la stima richiede due letture distanti almeno 30 giorni`() {
        assertThat(OdometerMath.estimateToday(listOf(reading("2026-01-01", 10)), d("2026-06-01"))).isNull()
        val close = listOf(reading("2026-01-01", 10000), reading("2026-01-30", 11000))
        assertThat(OdometerMath.estimateToday(close, d("2026-06-01"))).isNull()
        val enough = listOf(reading("2026-01-01", 10000), reading("2026-01-31", 11000))
        assertThat(OdometerMath.estimateToday(enough, d("2026-02-03"))).isEqualTo(11100)
    }

    @Test
    fun `la stima usa gli ultimi 365 giorni e non il passato remoto`() {
        val list = listOf(reading("2020-01-01", 0), reading("2025-12-01", 50000), reading("2026-03-11", 51000))
        assertThat(OdometerMath.estimateToday(list, d("2026-03-21"))).isEqualTo(51100)
    }

    @Test
    fun `nessuna stima se la lettura è di oggi`() {
        val list = listOf(reading("2026-01-01", 10000), reading("2026-04-11", 11000))
        assertThat(OdometerMath.estimateToday(list, d("2026-04-11"))).isNull()
    }

    @Test
    fun `conflitti con letture precedenti e successive`() {
        val list = listOf(reading("2026-01-01", 10000), reading("2026-03-01", 12000))
        assertThat(OdometerMath.conflicts(list, d("2026-02-01"), 11000)).isEmpty()
        val low = OdometerMath.conflicts(list, d("2026-02-01"), 9000).single()
        assertThat(low.readingIsEarlier).isTrue()
        assertThat(low.reading.km).isEqualTo(10000)
        val high = OdometerMath.conflicts(list, d("2026-02-01"), 13000).single()
        assertThat(high.readingIsEarlier).isFalse()
        assertThat(OdometerMath.conflicts(list, d("2026-03-01"), 11000)).isEmpty()
        assertThat(OdometerMath.conflicts(list, d("2026-02-01"), 9000, excludeId = list[0].id)).isEmpty()
    }

    @Test
    fun `interpolazione lineare e periodo parziale`() {
        val list = listOf(reading("2026-01-01", 1000), reading("2026-01-11", 2000))
        assertThat(OdometerMath.interpolate(list, d("2026-01-06"))).isEqualTo(1500.0)
        assertThat(OdometerMath.interpolate(list, d("2025-12-31"))).isNull()
        assertThat(OdometerMath.interpolate(list, d("2026-01-12"))).isNull()

        val inside = OdometerMath.kmInPeriod(list, d("2026-01-03"), d("2026-01-07"))!!
        assertThat(inside).isEqualTo(KmInPeriod(500, partial = false))
        val wide = OdometerMath.kmInPeriod(list, d("2025-01-01"), d("2026-12-31"))!!
        assertThat(wide).isEqualTo(KmInPeriod(1000, partial = true))
        assertThat(OdometerMath.kmInPeriod(list, d("2027-01-01"), d("2027-12-31"))).isNull()
        assertThat(OdometerMath.kmInPeriod(list.take(1), d("2026-01-01"), d("2026-12-31"))).isNull()
    }

    @Test
    fun `km per anno con lettura a cavallo`() {
        // 100 giorni tra le letture, 10 km al giorno: 31/12 compreso nel 2025.
        val list = listOf(reading("2025-11-11", 0), reading("2026-02-19", 1000))
        val years = OdometerMath.kmPerYear(list)
        assertThat(years.keys).containsExactly(2025, 2026)
        assertThat(years.values.sumOf { it.km }).isEqualTo(1000)
        assertThat(years[2025]!!.km).isEqualTo(500)
    }
}

class ComponentMathTest {
    private fun period(start: String?, startKm: Int?, end: String? = null, endKm: Int? = null, id: Long = nextId++) =
        ComponentPeriod(id, 1, start?.let(::d), startKm, null, end?.let(::d), endKm, null)

    private val today = d("2026-11-01")

    @Test
    fun `i set stagionali sommano i periodi`() {
        val periods = listOf(
            period("2025-04-15", 40000, "2025-11-15", 48000),
            period("2026-04-15", 55000, "2026-10-15", 62500),
        )
        val u = ComponentMath.usage(periods, 70000, today)
        assertThat(u.km).isEqualTo(15500)
        assertThat(u.days).isEqualTo(214 + 183)
    }

    @Test
    fun `il periodo aperto usa l'ultimo km noto`() {
        val u = ComponentMath.usage(listOf(period("2026-10-01", 10000)), 10800, today)
        assertThat(u).isEqualTo(ComponentUsage(800, 31))
        assertThat(ComponentMath.usage(listOf(period("2026-10-01", 10000)), null, today).km).isNull()
        // Un ultimo km noto più basso non produce durate negative.
        assertThat(ComponentMath.usage(listOf(period("2026-10-01", 10000)), 9000, today).km).isEqualTo(0)
    }

    @Test
    fun `km iniziali sconosciuti`() {
        val u = ComponentMath.usage(listOf(period("2026-10-01", null, "2026-10-11", 500)), 800, today)
        assertThat(u.km).isNull()
        assertThat(u.days).isEqualTo(10)
        assertThat(ComponentMath.usage(listOf(period(null, 5)), 10, today)).isEqualTo(ComponentUsage(5, null))
        assertThat(ComponentMath.usage(emptyList(), 10, today).km).isNull()
    }

    @Test
    fun `periodo che copre una data e periodo seguente`() {
        val a = period("2024-01-01", 0, "2025-01-01", 100)
        val b = period("2025-01-01", 100)
        assertThat(ComponentMath.covering(listOf(a, b), d("2024-06-01"))).isEqualTo(a)
        assertThat(ComponentMath.covering(listOf(a, b), d("2025-01-01"))).isEqualTo(b)
        assertThat(ComponentMath.covering(listOf(a, b), d("2023-01-01"))).isNull()
        assertThat(ComponentMath.following(listOf(a, b), d("2023-01-01"))).isEqualTo(a)
    }
}

class ConsumptionTest {
    private fun refuel(
        date: String,
        km: Int,
        litres: Double,
        full: Boolean = true,
        missed: Boolean = false,
        fuel: Fuel = Fuel.BENZINA,
    ): RefuelWithKm {
        val id = nextId++
        return RefuelWithKm(
            Refuel(id, 1, d(date), id, fuel, (litres * 1000).toLong(), fuel.unit, 1800, 5000, full, missed),
            OdometerReading(id, 1, d(date), km, ReadingSource.RIFORNIMENTO),
        )
    }

    @Test
    fun `tre pieni con un parziale in mezzo`() {
        // Segmento 1: 10 l per 200 km. Segmento 2: 5 + 12 = 17 l per 340 km.
        val list = listOf(
            refuel("2026-01-01", 1000, 12.0),
            refuel("2026-01-10", 1200, 10.0),
            refuel("2026-01-20", 1300, 5.0, full = false),
            refuel("2026-01-30", 1540, 12.0),
        )
        val s = ConsumptionCalculator.segments(list)
        assertThat(s.map { it.kmPerUnit }).containsExactly(20.0, 20.0).inOrder()
        assertThat(s.map { it.quantityMilli }).containsExactly(10000L, 17000L).inOrder()
        assertThat(ConsumptionCalculator.average(s)).isEqualTo(540 * 1000.0 / 27000)
    }

    @Test
    fun `il primo pieno e i parziali finali non fanno segmento`() {
        assertThat(ConsumptionCalculator.segments(listOf(refuel("2026-01-01", 1000, 12.0)))).isEmpty()
        val list = listOf(
            refuel("2026-01-01", 1000, 5.0, full = false),
            refuel("2026-01-05", 1100, 10.0),
            refuel("2026-01-10", 1300, 5.0, full = false),
        )
        assertThat(ConsumptionCalculator.segments(list)).isEmpty()
    }

    @Test
    fun `il precedente non registrato esclude il segmento ma non i successivi`() {
        val list = listOf(
            refuel("2026-01-01", 1000, 10.0),
            refuel("2026-01-10", 1500, 10.0, missed = true),
            refuel("2026-01-20", 1700, 10.0),
        )
        assertThat(ConsumptionCalculator.segments(list).map { it.km }).containsExactly(200)
        val partialMissed = listOf(
            refuel("2026-01-01", 1000, 10.0),
            refuel("2026-01-05", 1200, 4.0, full = false, missed = true),
            refuel("2026-01-10", 1500, 10.0),
        )
        assertThat(ConsumptionCalculator.segments(partialMissed)).isEmpty()
    }

    @Test
    fun `i bifuel si calcolano per carburante`() {
        val list = listOf(
            refuel("2026-01-01", 1000, 40.0, fuel = Fuel.GPL),
            refuel("2026-01-02", 1010, 30.0, fuel = Fuel.BENZINA),
            refuel("2026-01-10", 1400, 40.0, fuel = Fuel.GPL),
            refuel("2026-02-10", 1610, 20.0, fuel = Fuel.BENZINA),
        )
        val byFuel = ConsumptionCalculator.byFuel(list).associateBy { it.fuel }
        assertThat(byFuel[Fuel.GPL]!!.averageKmPerUnit).isEqualTo(10.0)
        assertThat(byFuel[Fuel.BENZINA]!!.averageKmPerUnit).isEqualTo(30.0)
    }

    @Test
    fun `l'ordine di inserimento non conta e i km incoerenti si ignorano`() {
        val list = listOf(refuel("2026-01-10", 1200, 10.0), refuel("2026-01-01", 1000, 12.0))
        assertThat(ConsumptionCalculator.segments(list).single().kmPerUnit).isEqualTo(20.0)
        val bad = listOf(refuel("2026-01-01", 1000, 12.0), refuel("2026-01-10", 900, 10.0))
        assertThat(ConsumptionCalculator.segments(bad)).isEmpty()
    }

    @Test
    fun `unità di visualizzazione`() {
        fun v(unit: FuelUnit, c: ConsumptionUnit) = ConsumptionCalculator.displayValue(20.0, unit, c)
        assertThat(v(FuelUnit.L, ConsumptionUnit.KM_L)).isEqualTo(20.0)
        assertThat(v(FuelUnit.L, ConsumptionUnit.L_100KM)).isEqualTo(5.0)
        assertThat(v(FuelUnit.KG, ConsumptionUnit.L_100KM)).isEqualTo(20.0)
        assertThat(v(FuelUnit.KWH, ConsumptionUnit.KM_L)).isEqualTo(5.0)
    }

    @Test
    fun `due valori su tre danno il terzo`() {
        assertThat(RefuelMath.total(12340, 1849)).isEqualTo(2282)
        assertThat(RefuelMath.quantity(2000, 1800)).isEqualTo(11111)
        assertThat(RefuelMath.price(2282, 12340)).isEqualTo(1849)
        assertThat(RefuelMath.price(2282, 0)).isNull()
        assertThat(RefuelMath.quantity(2282, 0)).isNull()
    }
}

class StatsTest {
    private val today = d("2026-11-25")
    private val categories = mapOf(1L to Category.MOTORE, 2L to Category.FILTRI, 3L to Category.FRENI)

    private fun event(date: String, total: Long?, vararg items: Pair<Long, Long?>): EventWithDetails {
        val id = nextId++
        return EventWithDetails(
            MaintenanceEvent(id, 1, d(date), null, null, total, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH),
            null,
            items.map { (type, cost) -> EventItem(nextId++, id, type, cost) },
            emptyList(),
        )
    }

    private fun refuel(date: String, cents: Long) = RefuelWithKm(
        Refuel(nextId++, 1, d(date), null, Fuel.BENZINA, 10000, FuelUnit.L, 1800, cents), null,
    )

    private fun compute(
        events: List<EventWithDetails>,
        refuels: List<RefuelWithKm> = emptyList(),
        readings: Map<Long, List<OdometerReading>> = emptyMap(),
        period: StatsPeriod = StatsPeriod.All,
    ) = StatsCalculator.compute(events, refuels, readings, categories::get, period, today)

    @Test
    fun `i totali coincidono con la somma di eventi e rifornimenti del periodo`() {
        val events = listOf(event("2026-01-10", 10000, 1L to null), event("2025-12-31", 5000, 1L to null))
        val refuels = listOf(refuel("2026-06-01", 3000), refuel("2024-06-01", 999))
        val year = compute(events, refuels, period = StatsPeriod.Year(2026))
        assertThat(year.maintenanceCents).isEqualTo(10000)
        assertThat(year.fuelCents).isEqualTo(3000)
        assertThat(year.spend.sumOf { it.total }).isEqualTo(13000)
        assertThat(year.spend).hasSize(12)
        val all = compute(events, refuels)
        assertThat(all.totalCents).isEqualTo(18999)
        assertThat(all.spend.map { it.year }).containsExactly(2024, 2025, 2026).inOrder()
        val last12 = compute(events, refuels, period = StatsPeriod.Last12Months)
        assertThat(last12.totalCents).isEqualTo(18000)
        assertThat(last12.spend.first().month).isEqualTo(12)
    }

    @Test
    fun `senza totale si sommano le voci`() {
        assertThat(compute(listOf(event("2026-01-10", null, 1L to 1000L, 2L to 500L))).maintenanceCents).isEqualTo(1500)
        assertThat(compute(listOf(event("2026-01-10", null, 1L to null))).maintenanceCents).isEqualTo(0)
    }

    @Test
    fun `spesa per categoria con parte non ripartita`() {
        val r = compute(
            listOf(
                event("2026-01-10", 20000, 1L to 5000L, 2L to null),
                event("2026-02-10", 3000, 3L to null),
                event("2026-03-10", null, 1L to 1000L),
            ),
        )
        assertThat(r.byCategory).containsExactly(
            CategorySpend(null, 15000),
            CategorySpend(Category.MOTORE, 6000),
            CategorySpend(Category.FRENI, 3000),
        ).inOrder()
        assertThat(r.byCategory.sumOf { it.cents }).isEqualTo(r.maintenanceCents)
    }

    @Test
    fun `costo al km`() {
        val readings = mapOf(1L to listOf(reading("2025-12-31", 10000), reading("2026-11-25", 12000)))
        val r = compute(listOf(event("2026-01-10", 10000, 1L to null)), listOf(refuel("2026-02-01", 10000)), readings, StatsPeriod.Year(2026))
        assertThat(r.km).isEqualTo(KmInPeriod(2000, partial = false))
        assertThat(r.costPerKmCents).isEqualTo(10.0)
        assertThat(compute(listOf(event("2026-01-10", 10000, 1L to null))).costPerKmCents).isNull()
    }

    @Test
    fun `più mezzi sommano i km e segnalano il dato parziale`() {
        val readings = mapOf(
            1L to listOf(reading("2025-12-31", 0), reading("2026-11-25", 1000)),
            2L to listOf(reading("2026-06-01", 500, 2), reading("2026-11-25", 900, 2)),
            3L to listOf(reading("2026-06-01", 500, 3)),
        )
        val r = compute(emptyList(), readings = readings, period = StatsPeriod.Year(2026))
        assertThat(r.km).isEqualTo(KmInPeriod(1400, partial = true))
        assertThat(compute(emptyList(), readings = readings).kmPerYear[2026]).isEqualTo(1400)
    }
}
