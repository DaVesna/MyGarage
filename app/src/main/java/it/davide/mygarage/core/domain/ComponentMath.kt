package it.davide.mygarage.core.domain

import it.davide.mygarage.core.database.ComponentPeriod
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.VehicleType
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Durata di un componente. [km] è null se i km iniziali di un periodo sono sconosciuti. */
data class ComponentUsage(val km: Int?, val days: Long?) {
    val months: Int? get() = days?.let { (it / 30.4375).toInt() }
}

object ComponentMath {
    /** Somma di tutti i periodi; per quelli aperti si usano l'ultimo km noto e la data di oggi. */
    fun usage(periods: List<ComponentPeriod>, lastKm: Int?, today: LocalDate): ComponentUsage {
        var km: Int? = 0
        var days: Long? = 0
        periods.forEach { p ->
            val end = if (p.isOpen) lastKm else p.endKm
            km = if (km == null || p.startKm == null || end == null) null else km + (end - p.startKm).coerceAtLeast(0)
            val endDate = p.endDate ?: today
            days = if (days == null || p.startDate == null) {
                null
            } else {
                days + ChronoUnit.DAYS.between(p.startDate, endDate).coerceAtLeast(0)
            }
        }
        return if (periods.isEmpty()) ComponentUsage(null, null) else ComponentUsage(km, days)
    }

    /** Posizioni previste per un tipo di mezzo, nell'ordine in cui si mostrano. */
    fun slotsFor(type: VehicleType): List<Pair<ComponentKind, ComponentSlot>> = buildList {
        val front = ComponentSlot.ANTERIORE
        val rear = ComponentSlot.POSTERIORE
        val single = ComponentSlot.UNICO
        if (type.isCarLike) {
            add(ComponentKind.PNEUMATICO to ComponentSlot.TRENO)
        } else {
            add(ComponentKind.PNEUMATICO to front)
            add(ComponentKind.PNEUMATICO to rear)
        }
        add(ComponentKind.PASTIGLIE to front)
        add(ComponentKind.PASTIGLIE to rear)
        add(ComponentKind.DISCHI to front)
        add(ComponentKind.DISCHI to rear)
        if (type.isCarLike) {
            add(ComponentKind.AMMORTIZZATORI to front)
            add(ComponentKind.AMMORTIZZATORI to rear)
        }
        add(ComponentKind.BATTERIA to single)
        if (type == VehicleType.MOTO) add(ComponentKind.CATENA to single)
        if (!type.isCarLike) add(ComponentKind.CINGHIA_TRASMISSIONE to single)
        if (type != VehicleType.SCOOTER) add(ComponentKind.FRIZIONE to single)
        if (type != VehicleType.SCOOTER) add(ComponentKind.CINGHIA_DISTRIBUZIONE to single)
        if (type.isCarLike) add(ComponentKind.CINGHIA_SERVIZI to single)
    }

    /** Periodo che copre una data in una posizione: iniziato prima (o chissà quando) e non ancora finito. */
    fun covering(periods: List<ComponentPeriod>, date: LocalDate): ComponentPeriod? =
        periods
            .filter { p -> (p.startDate == null || p.startDate <= date) && (p.endDate == null || p.endDate > date) }
            .maxWithOrNull(compareBy({ it.startDate ?: LocalDate.MIN }, { it.id }))

    /** Primo periodo che inizia dopo la data: serve per gli interventi registrati a posteriori. */
    fun following(periods: List<ComponentPeriod>, date: LocalDate): ComponentPeriod? =
        periods.filter { it.startDate != null && it.startDate > date }.minByOrNull { it.startDate!! }
}
