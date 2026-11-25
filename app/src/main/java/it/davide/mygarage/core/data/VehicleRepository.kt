package it.davide.mygarage.core.data

import androidx.room.withTransaction
import it.davide.mygarage.core.database.EventDao
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.database.OdometerDao
import it.davide.mygarage.core.database.OdometerReading
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.database.VehicleDao
import it.davide.mygarage.core.designsystem.LabelPalette
import it.davide.mygarage.core.model.ReadingSource
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Adesso, con la precisione che il database conserva. */
fun Clock.nowMillis(): Instant = instant().truncatedTo(ChronoUnit.MILLIS)

@Singleton
class VehicleRepository @Inject constructor(
    private val db: MyGarageDatabase,
    private val dao: VehicleDao,
    private val odometerDao: OdometerDao,
    private val eventDao: EventDao,
    private val attachments: AttachmentStorage,
    private val clock: Clock,
) {
    fun observeAll(): Flow<List<Vehicle>> = dao.observeAll()

    fun observe(id: Long): Flow<Vehicle?> = dao.observe(id)

    suspend fun get(id: Long): Vehicle? = dao.get(id)

    suspend fun all(): List<Vehicle> = dao.all()

    /** Salva il mezzo; in creazione i km attuali generano la prima lettura. */
    suspend fun save(vehicle: Vehicle, initialKm: Int?): Long {
        val now = clock.nowMillis()
        return db.withTransaction {
            if (vehicle.id != 0L) {
                dao.update(vehicle.copy(updatedAt = now))
                vehicle.id
            } else {
                val id = dao.insert(vehicle.copy(createdAt = now, updatedAt = now))
                if (initialKm != null) {
                    odometerDao.insert(
                        OdometerReading(
                            vehicleId = id,
                            date = LocalDate.now(clock),
                            km = initialKm,
                            source = ReadingSource.CREAZIONE,
                        ),
                    )
                }
                id
            }
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val v = dao.get(id) ?: return
        val now = clock.nowMillis()
        dao.update(v.copy(archived = archived, archivedAt = if (archived) now else null, updatedAt = now))
    }

    suspend fun setAskKm(id: Long, enabled: Boolean) = dao.setAskKm(id, enabled)

    /** Cancella il mezzo, tutto ciò che gli appartiene e i file allegati. */
    suspend fun delete(id: Long) {
        val files = eventDao.attachmentsOfVehicle(id).map { it.fileName }
        dao.delete(id)
        files.forEach { attachments.delete(it) }
    }

    /** Primo colore della palette non usato dai mezzi esistenti; se sono finiti, il meno usato. */
    suspend fun nextLabelColor(): String {
        val used = dao.all().groupingBy { it.labelColor }.eachCount()
        return LabelPalette.minBy { used[it] ?: 0 }
    }
}
