package it.davide.mygarage.core.data

import androidx.room.withTransaction
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.RefuelDao
import it.davide.mygarage.core.database.RefuelWithKm
import it.davide.mygarage.core.model.ReadingSource
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RefuelRepository @Inject constructor(
    private val db: MyGarageDatabase,
    private val dao: RefuelDao,
    private val odometer: OdometerRepository,
) {
    fun observe(vehicleId: Long): Flow<List<RefuelWithKm>> = dao.observeForVehicle(vehicleId)

    fun observeAll(): Flow<List<RefuelWithKm>> = dao.observeAll()

    fun stations(): Flow<List<String>> = dao.observeStations()

    suspend fun get(id: Long): RefuelWithKm? = dao.get(id)

    suspend fun save(refuel: Refuel, km: Int): Long = db.withTransaction {
        val oldReading = refuel.odometerReadingId
        val readingId = odometer.upsertLinked(
            refuel.vehicleId, oldReading, refuel.date, km, ReadingSource.RIFORNIMENTO,
        )
        val row = refuel.copy(odometerReadingId = readingId)
        val id = if (row.id == 0L) dao.insert(row) else row.id.also { dao.update(row) }
        if (oldReading != readingId) odometer.deleteIfOrphan(oldReading)
        id
    }

    suspend fun delete(id: Long) = db.withTransaction {
        val readingId = dao.get(id)?.refuel?.odometerReadingId
        dao.delete(id)
        odometer.deleteIfOrphan(readingId)
    }
}
