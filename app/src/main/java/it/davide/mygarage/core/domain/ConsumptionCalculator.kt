package it.davide.mygarage.core.domain

import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelUnit
import java.time.LocalDate

/** Consumo tra due pieni consecutivi dello stesso carburante. */
data class ConsumptionSegment(
    val refuelId: Long,
    val fuel: Fuel,
    val date: LocalDate,
    val km: Int,
    val quantityMilli: Long,
) {
    val kmPerUnit: Double get() = km * 1000.0 / quantityMilli
}

data class FuelConsumption(val fuel: Fuel, val segments: List<ConsumptionSegment>) {
    val last: ConsumptionSegment? get() = segments.lastOrNull()

    /** Somma delle quantità diviso somma dei km: in km per unità. */
    val averageKmPerUnit: Double? get() = ConsumptionCalculator.average(segments)
}

object ConsumptionCalculator {
    /** Segmenti validi di ogni carburante, in ordine di data. */
    fun byFuel(refuels: List<RefuelWithKm>): List<FuelConsumption> =
        refuels.groupBy { it.refuel.fuel }
            .map { (fuel, list) -> FuelConsumption(fuel, segments(list)) }
            .sortedByDescending { it.segments.size }

    fun segments(refuels: List<RefuelWithKm>): List<ConsumptionSegment> {
        val sorted = refuels.filter { it.km != null }
            .sortedWith(compareBy({ it.refuel.date }, { it.km }, { it.refuel.id }))
        val result = mutableListOf<ConsumptionSegment>()
        var startKm: Int? = null
        var quantity = 0L
        var broken = false
        for (r in sorted) {
            if (startKm != null) {
                quantity += r.refuel.quantityMilli
                if (r.refuel.missedPrevious) broken = true
            }
            if (r.refuel.isFull) {
                val km = startKm?.let { r.km!! - it }
                if (km != null && !broken && km > 0 && quantity > 0) {
                    result += ConsumptionSegment(r.refuel.id, r.refuel.fuel, r.refuel.date, km, quantity)
                }
                startKm = r.km
                quantity = 0
                broken = false
            }
        }
        return result
    }

    fun average(segments: List<ConsumptionSegment>): Double? {
        val quantity = segments.sumOf { it.quantityMilli }
        val km = segments.sumOf { it.km.toLong() }
        return if (quantity > 0 && km > 0) km * 1000.0 / quantity else null
    }

    /** Valore da mostrare: km/l o l/100 km secondo le impostazioni, km/kg per il metano, kWh/100 km per l'elettrico. */
    fun displayValue(kmPerUnit: Double, fuelUnit: FuelUnit, unit: ConsumptionUnit): Double = when {
        fuelUnit == FuelUnit.KWH -> 100.0 / kmPerUnit
        fuelUnit == FuelUnit.L && unit == ConsumptionUnit.L_100KM -> 100.0 / kmPerUnit
        else -> kmPerUnit
    }
}

/** I tre valori del rifornimento: bastano due, il terzo si calcola. */
object RefuelMath {
    /** quantità (millesimi) × prezzo (millesimi di euro) → centesimi. */
    fun total(quantityMilli: Long, priceMilli: Long): Long = divRound(quantityMilli * priceMilli, 10_000)

    fun quantity(totalCents: Long, priceMilli: Long): Long? =
        if (priceMilli <= 0) null else divRound(totalCents * 10_000, priceMilli)

    fun price(totalCents: Long, quantityMilli: Long): Long? =
        if (quantityMilli <= 0) null else divRound(totalCents * 10_000, quantityMilli)

    private fun divRound(a: Long, b: Long): Long = (a + b / 2) / b
}

val Refuel.year: Int get() = date.year
