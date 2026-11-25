package it.davide.mygarage.core.data

import androidx.room.withTransaction
import it.davide.mygarage.core.database.ComponentDao
import it.davide.mygarage.core.database.ComponentPeriod
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.database.VehicleComponent
import it.davide.mygarage.core.domain.ComponentMath
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.Season
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Dati del componente che accompagnano una voce di evento. */
data class ComponentDraft(
    val season: Season? = null,
    val productionInfo: String? = null,
    /** Solo treni di auto e furgoni: il vecchio va in deposito invece che dismesso. */
    val oldToStorage: Boolean = false,
    /** Solo cambio stagionale: treno già in deposito da rimontare; null = treno nuovo. */
    val mountExistingId: Long? = null,
)

@Singleton
class ComponentRepository @Inject constructor(
    private val db: MyGarageDatabase,
    private val dao: ComponentDao,
) {
    fun observe(vehicleId: Long): Flow<List<ComponentWithPeriods>> = dao.observeForVehicle(vehicleId)

    fun observeAll(): Flow<List<ComponentWithPeriods>> = dao.observeAll()

    suspend fun get(id: Long): ComponentWithPeriods? = dao.getWithPeriods(id)

    suspend fun inSlot(vehicleId: Long, kind: ComponentKind, slot: ComponentSlot): List<ComponentWithPeriods> =
        dao.inSlot(vehicleId, kind, slot)

    suspend fun createdBy(itemId: Long): VehicleComponent? = dao.createdBy(itemId)

    /** Treno montato da una voce di cambio stagionale. */
    suspend fun mountedBy(itemId: Long): VehicleComponent? =
        dao.periodsStartedBy(itemId).firstOrNull()?.let { dao.get(it.componentId) }

    /** Ultimo componente della posizione: serve a precompilare il prossimo. */
    suspend fun latestInSlot(vehicleId: Long, kind: ComponentKind, slot: ComponentSlot): VehicleComponent? =
        dao.inSlot(vehicleId, kind, slot)
            .maxWithOrNull(
                compareBy<ComponentWithPeriods>(
                    { it.component.status == ComponentStatus.MONTATO },
                    { c -> c.periods.mapNotNull { it.startDate }.maxOrNull() ?: LocalDate.MIN },
                    { it.component.id },
                ),
            )?.component

    /**
     * Applica una sostituzione o un cambio stagionale. Va chiamata dentro una transazione.
     *
     * Funziona anche per interventi registrati a posteriori: il nuovo periodo si inserisce al suo posto
     * nella storia della posizione, senza toccare ciò che è successo dopo.
     */
    suspend fun apply(
        vehicleId: Long,
        item: EventItem,
        kind: ComponentKind,
        slot: ComponentSlot,
        date: LocalDate,
        km: Int?,
        draft: ComponentDraft,
    ) {
        val seasonal = slot == ComponentSlot.CAMBIO_STAGIONALE
        val realSlot = if (seasonal) ComponentSlot.TRENO else slot
        val inSlot = dao.inSlot(vehicleId, kind, realSlot)
        val periods = inSlot.flatMap { it.periods }
        val covering = ComponentMath.covering(periods, date)
        if (covering != null && covering.componentId == draft.mountExistingId) return

        val endDate: LocalDate?
        val endKm: Int?
        val endItem: Long?
        if (covering != null) {
            endDate = covering.endDate
            endKm = covering.endKm
            endItem = covering.endItemId
            dao.updatePeriod(covering.copy(endDate = date, endKm = km, endItemId = item.id))
            retire(inSlot, covering, toStorage = seasonal || draft.oldToStorage, itemId = item.id)
        } else {
            val following = ComponentMath.following(periods, date)
            endDate = following?.startDate
            endKm = following?.startKm
            endItem = following?.startItemId
        }

        val existing = draft.mountExistingId?.let { dao.get(it) }
        val componentId = if (existing != null) {
            if (endDate == null) dao.update(existing.copy(status = ComponentStatus.MONTATO, closedByItemId = null))
            existing.id
        } else {
            dao.insert(
                VehicleComponent(
                    vehicleId = vehicleId,
                    kind = kind,
                    slot = realSlot,
                    season = draft.season,
                    brand = item.partBrand,
                    model = item.partModel,
                    spec = item.partSpec,
                    productionInfo = draft.productionInfo,
                    status = when {
                        endDate == null -> ComponentStatus.MONTATO
                        seasonal -> ComponentStatus.IN_DEPOSITO
                        else -> ComponentStatus.DISMESSO
                    },
                    createdByItemId = item.id,
                    closedByItemId = if (endDate == null || seasonal) null else endItem,
                ),
            )
        }
        dao.insertPeriod(
            ComponentPeriod(
                componentId = componentId,
                startDate = date,
                startKm = km,
                startItemId = item.id,
                endDate = endDate,
                endKm = endKm,
                endItemId = endItem,
            ),
        )
    }

    /** Cambia lo stato del componente smontato, a meno che sia stato rimontato più avanti. */
    private suspend fun retire(
        inSlot: List<ComponentWithPeriods>,
        closed: ComponentPeriod,
        toStorage: Boolean,
        itemId: Long,
    ) {
        val owner = inSlot.first { it.component.id == closed.componentId }
        val remounted = owner.periods.any { it.id != closed.id && closed.startDate != null && (it.startDate ?: LocalDate.MIN) > closed.startDate }
        if (remounted) return
        dao.update(
            owner.component.copy(
                status = if (toStorage) ComponentStatus.IN_DEPOSITO else ComponentStatus.DISMESSO,
                closedByItemId = if (toStorage) null else itemId,
            ),
        )
    }

    /** True se la voce non ha toccato componenti o se è l'ultima operazione sulla posizione. */
    suspend fun canUndo(itemId: Long): Boolean {
        val started = dao.periodsStartedBy(itemId)
        val ended = dao.periodsEndedBy(itemId)
        if (started.isEmpty() && ended.isEmpty()) return true
        val startedOpen = started.all { p ->
            p.isOpen && dao.get(p.componentId)?.status == ComponentStatus.MONTATO
        }
        if (!startedOpen) return false
        // Dopo l'annullamento la posizione deve poter tornare al componente precedente.
        return ended.all { p ->
            val c = dao.get(p.componentId) ?: return@all false
            dao.inSlot(c.vehicleId, c.kind, c.slot)
                .flatMap { it.periods }
                .none { other -> other.isOpen && started.none { it.id == other.id } }
        }
    }

    /** Annulla l'operazione della voce: riapre il componente precedente ed elimina quello creato. */
    suspend fun undo(itemId: Long): Boolean {
        if (!canUndo(itemId)) return false
        dao.periodsStartedBy(itemId).forEach { p ->
            dao.deletePeriod(p.id)
            val c = dao.getWithPeriods(p.componentId) ?: return@forEach
            if (c.component.createdByItemId == itemId && c.periods.isEmpty()) {
                dao.delete(c.component.id)
            } else {
                dao.update(c.component.copy(status = ComponentStatus.IN_DEPOSITO))
            }
        }
        dao.periodsEndedBy(itemId).forEach { p ->
            dao.updatePeriod(p.copy(endDate = null, endKm = null, endItemId = null))
            dao.get(p.componentId)?.let {
                dao.update(it.copy(status = ComponentStatus.MONTATO, closedByItemId = null))
            }
        }
        return true
    }

    /** Data o km dell'evento sono cambiati: si aggiornano i periodi collegati. */
    suspend fun propagate(itemId: Long, date: LocalDate, km: Int?) {
        dao.periodsStartedBy(itemId).forEach { dao.updatePeriod(it.copy(startDate = date, startKm = km)) }
        dao.periodsEndedBy(itemId).forEach { dao.updatePeriod(it.copy(endDate = date, endKm = km)) }
    }

    /** I dati del ricambio sono cambiati nella voce che ha creato il componente. */
    suspend fun updateFromItem(item: EventItem, draft: ComponentDraft) {
        dao.createdBy(item.id)?.let {
            dao.update(
                it.copy(
                    brand = item.partBrand,
                    model = item.partModel,
                    spec = item.partSpec,
                    season = draft.season,
                    productionInfo = draft.productionInfo,
                ),
            )
        }
    }

    /** Registra o modifica un componente montato adesso, senza passare da un evento. */
    suspend fun saveCurrent(component: VehicleComponent, startDate: LocalDate?, startKm: Int?): Long = db.withTransaction {
        if (component.id == 0L) {
            // La posizione può avere un solo componente montato: quello di prima viene dismesso.
            if (component.status == ComponentStatus.MONTATO) {
                dao.inSlot(component.vehicleId, component.kind, component.slot)
                    .filter { it.component.status == ComponentStatus.MONTATO }
                    .forEach { old ->
                        old.periods.filter { it.isOpen }.forEach { p ->
                            dao.updatePeriod(p.copy(endDate = startDate ?: LocalDate.now(), endKm = startKm))
                        }
                        dao.update(old.component.copy(status = ComponentStatus.DISMESSO))
                    }
            }
            val id = dao.insert(component)
            if (component.status == ComponentStatus.MONTATO) {
                dao.insertPeriod(ComponentPeriod(componentId = id, startDate = startDate, startKm = startKm))
            }
            id
        } else {
            dao.update(component)
            val first = dao.getWithPeriods(component.id)?.periods
                ?.filter { it.startItemId == null }
                ?.minByOrNull { it.id }
            if (first != null) dao.updatePeriod(first.copy(startDate = startDate, startKm = startKm))
            component.id
        }
    }

    /** Smonta senza un evento, per esempio per un treno venduto o un componente tolto. */
    suspend fun dismiss(id: Long, date: LocalDate, km: Int?) = db.withTransaction {
        val c = dao.getWithPeriods(id) ?: return@withTransaction
        c.periods.filter { it.isOpen }.forEach { dao.updatePeriod(it.copy(endDate = date, endKm = km)) }
        dao.update(c.component.copy(status = ComponentStatus.DISMESSO))
    }

    suspend fun delete(id: Long) = dao.delete(id)
}
