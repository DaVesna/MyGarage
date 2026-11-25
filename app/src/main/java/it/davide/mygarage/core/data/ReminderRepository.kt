package it.davide.mygarage.core.data

import androidx.room.withTransaction
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.database.OdometerDao
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.ReminderDao
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.model.ReminderStatus
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderRepository @Inject constructor(
    private val db: MyGarageDatabase,
    private val dao: ReminderDao,
    private val odometerDao: OdometerDao,
    private val clock: Clock,
) {
    fun observe(vehicleId: Long): Flow<List<Reminder>> = dao.observeForVehicle(vehicleId)

    fun observeAll(): Flow<List<Reminder>> = dao.observeAll()

    fun observeOne(id: Long): Flow<Reminder?> = dao.observe(id)

    suspend fun get(id: Long): Reminder? = dao.get(id)

    suspend fun active(vehicleId: Long): List<Reminder> = dao.active(vehicleId)

    suspend fun activeOfActiveVehicles(): List<Reminder> = dao.activeOfActiveVehicles()

    suspend fun save(reminder: Reminder): Long = db.withTransaction {
        val now = clock.nowMillis()
        if (reminder.id == 0L) {
            insertWithSeries(reminder.copy(createdAt = now, updatedAt = now))
        } else {
            // Un cambio di data annulla un eventuale rinvio. L'istante di modifica deve differire dalla creazione.
            val updated = if (now > reminder.createdAt) now else reminder.createdAt.plusMillis(1)
            dao.update(reminder.copy(updatedAt = updated, snoozedUntil = null))
            reminder.id
        }
    }

    private suspend fun insertWithSeries(reminder: Reminder): Long {
        val id = dao.insert(reminder)
        if (reminder.seriesId == 0L) dao.update(reminder.copy(id = id, seriesId = id))
        return id
    }

    suspend fun delete(id: Long) {
        dao.get(id)?.let { dao.delete(it) }
    }

    suspend fun cancel(id: Long) {
        dao.get(id)?.let { dao.update(it.copy(status = ReminderStatus.ANNULLATA, updatedAt = clock.nowMillis())) }
    }

    suspend fun snooze(id: Long, until: LocalDate) = dao.snooze(id, until)

    /** Chiude la scadenza e, se è ricorrente, crea l'occorrenza successiva, che viene restituita. */
    suspend fun complete(id: Long, date: LocalDate, km: Int?, eventId: Long?): Reminder? = db.withTransaction {
        val reminder = dao.get(id) ?: return@withTransaction null
        if (reminder.status != ReminderStatus.ATTIVA) return@withTransaction null
        val now = clock.nowMillis()
        dao.update(
            reminder.copy(
                status = ReminderStatus.COMPLETATA,
                completedDate = date,
                completedKm = km,
                completedEventId = eventId,
                snoozedUntil = null,
                updatedAt = now,
            ),
        )
        val next = ReminderRules.next(reminder, date, km, odometerDao.last(reminder.vehicleId)?.km, now)
        next?.let { it.copy(id = insertWithSeries(it)) }
    }

    private suspend fun followers(reminder: Reminder): List<Reminder> =
        dao.series(reminder.seriesId).filter { it.id > reminder.id }

    /** True se, eliminando l'evento, tutte le scadenze che aveva chiuso possono tornare attive. */
    suspend fun canReopenAllCompletedBy(eventId: Long): Boolean =
        dao.completedBy(eventId).all { r -> followers(r).all { ReminderRules.isUntouched(it) } }

    suspend fun hasCompletedBy(eventId: Long): Boolean = dao.completedBy(eventId).isNotEmpty()

    /** Riapre le scadenze chiuse dall'evento; quelle con un'occorrenza successiva modificata restano come sono. */
    suspend fun reopenCompletedBy(eventId: Long) {
        dao.completedBy(eventId).forEach { r ->
            val next = followers(r)
            if (next.all { ReminderRules.isUntouched(it) }) {
                next.forEach { dao.delete(it) }
                dao.update(
                    r.copy(
                        status = ReminderStatus.ATTIVA,
                        completedDate = null,
                        completedKm = null,
                        completedEventId = null,
                        updatedAt = clock.nowMillis(),
                    ),
                )
            }
        }
    }

    /** Scadenze attive del mezzo collegate a uno dei tipi di intervento indicati. */
    suspend fun matching(vehicleId: Long, typeIds: Set<Long>): List<Reminder> =
        dao.active(vehicleId).filter { it.interventionTypeId in typeIds }
}
