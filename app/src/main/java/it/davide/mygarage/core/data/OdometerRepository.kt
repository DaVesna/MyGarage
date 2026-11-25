package it.davide.mygarage.core.data

import it.davide.mygarage.core.database.OdometerDao
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.model.ReadingSource
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OdometerRepository @Inject constructor(private val dao: OdometerDao) {
    fun observe(vehicleId: Long): Flow<List<OdometerReading>> = dao.observe(vehicleId)

    fun observeAll(): Flow<List<OdometerReading>> = dao.observeAll()

    suspend fun list(vehicleId: Long): List<OdometerReading> = dao.list(vehicleId)

    suspend fun last(vehicleId: Long): OdometerReading? = dao.last(vehicleId)

    suspend fun get(id: Long): OdometerReading? = dao.get(id)

    suspend fun saveManual(vehicleId: Long, readingId: Long, date: LocalDate, km: Int, note: String?) {
        val existing = if (readingId != 0L) dao.get(readingId) else null
        if (existing != null) {
            dao.update(existing.copy(date = date, km = km, note = note))
        } else {
            dao.insert(
                OdometerReading(vehicleId = vehicleId, date = date, km = km, source = ReadingSource.MANUALE, note = note),
            )
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /**
     * Crea o aggiorna la lettura di un evento o rifornimento e ne restituisce l'id.
     * Una lettura condivisa (possibile dopo un import modificato a mano) non si tocca: se ne crea una nuova.
     */
    suspend fun upsertLinked(
        vehicleId: Long,
        currentId: Long?,
        date: LocalDate,
        km: Int?,
        source: ReadingSource,
    ): Long? {
        if (km == null) return null
        val current = currentId?.let { dao.get(it) }
        if (current != null) {
            if (current.date == date && current.km == km) return current.id
            if (current.source == source && dao.usages(current.id) <= 1) {
                dao.update(current.copy(date = date, km = km))
                return current.id
            }
        }
        return dao.insert(OdometerReading(vehicleId = vehicleId, date = date, km = km, source = source))
    }

    /** Da chiamare dopo aver tolto il riferimento: elimina la lettura se non la usa più nessuno. */
    suspend fun deleteIfOrphan(id: Long?) {
        val reading = id?.let { dao.get(it) } ?: return
        val owned = reading.source == ReadingSource.INTERVENTO || reading.source == ReadingSource.RIFORNIMENTO
        if (owned && dao.usages(reading.id) == 0) dao.delete(reading.id)
    }
}
