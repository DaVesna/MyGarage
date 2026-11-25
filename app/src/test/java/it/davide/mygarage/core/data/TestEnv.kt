package it.davide.mygarage.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.model.VehicleType
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class MutableClock(var now: Instant = Instant.parse("2026-11-25T09:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
    override fun instant(): Instant = now
    fun advance(seconds: Long = 60) {
        now = now.plusSeconds(seconds)
    }
}

/** Repository veri su un database in memoria. */
class TestEnv(val clock: MutableClock = MutableClock()) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db: MyGarageDatabase =
        Room.inMemoryDatabaseBuilder(context, MyGarageDatabase::class.java).allowMainThreadQueries().build()
    val storage = AttachmentStorage(context)
    val odometer = OdometerRepository(db.odometerDao())
    val catalog = CatalogRepository(context, db.interventionTypeDao())
    val components = ComponentRepository(db, db.componentDao())
    val reminders = ReminderRepository(db, db.reminderDao(), db.odometerDao(), clock)
    val events = EventRepository(db, db.eventDao(), odometer, catalog, components, reminders, storage, clock)
    val refuels = RefuelRepository(db, db.refuelDao(), odometer)
    val vehicles = VehicleRepository(db, db.vehicleDao(), db.odometerDao(), db.eventDao(), storage, clock)

    suspend fun vehicle(type: VehicleType = VehicleType.MOTO, name: String = "Mezzo", km: Int? = 10000): Long =
        vehicles.save(
            Vehicle(
                name = name, type = type, illustrationId = "x", bodyColor = "#1F1F1F", labelColor = vehicles.nextLabelColor(),
                createdAt = clock.instant(), updatedAt = clock.instant(),
            ),
            km,
        )

    suspend fun typeId(key: String): Long = catalog.byKey(key)!!.id

    suspend fun event(
        vehicleId: Long,
        date: String,
        km: Int?,
        vararg items: ItemDraft,
        id: Long = 0,
        total: Long? = null,
    ): Long = events.save(
        EventDraft(id = id, vehicleId = vehicleId, date = LocalDate.parse(date), km = km, items = items.toList(), totalCostCents = total),
    ).eventId

    fun close() = db.close()
}
