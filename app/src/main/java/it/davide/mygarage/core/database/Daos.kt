package it.davide.mygarage.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface VehicleDao {
    @Query("SELECT * FROM vehicle ORDER BY archived, name COLLATE NOCASE")
    fun observeAll(): Flow<List<Vehicle>>

    @Query("SELECT * FROM vehicle ORDER BY id")
    suspend fun all(): List<Vehicle>

    @Query("SELECT * FROM vehicle WHERE id = :id")
    fun observe(id: Long): Flow<Vehicle?>

    @Query("SELECT * FROM vehicle WHERE id = :id")
    suspend fun get(id: Long): Vehicle?

    @Insert
    suspend fun insert(vehicle: Vehicle): Long

    @Update
    suspend fun update(vehicle: Vehicle)

    @Query("DELETE FROM vehicle WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE vehicle SET ask_km_enabled = :enabled WHERE id = :id")
    suspend fun setAskKm(id: Long, enabled: Boolean)
}

@Dao
interface OdometerDao {
    @Query("SELECT * FROM odometer_reading WHERE vehicle_id = :vehicleId ORDER BY date DESC, km DESC")
    fun observe(vehicleId: Long): Flow<List<OdometerReading>>

    @Query("SELECT * FROM odometer_reading ORDER BY date DESC, km DESC")
    fun observeAll(): Flow<List<OdometerReading>>

    @Query("SELECT * FROM odometer_reading WHERE vehicle_id = :vehicleId ORDER BY date DESC, km DESC")
    suspend fun list(vehicleId: Long): List<OdometerReading>

    @Query("SELECT * FROM odometer_reading ORDER BY id")
    suspend fun all(): List<OdometerReading>

    @Query("SELECT * FROM odometer_reading WHERE id = :id")
    suspend fun get(id: Long): OdometerReading?

    @Query("SELECT * FROM odometer_reading WHERE vehicle_id = :vehicleId ORDER BY date DESC, km DESC LIMIT 1")
    suspend fun last(vehicleId: Long): OdometerReading?

    @Query(
        "SELECT (SELECT COUNT(*) FROM maintenance_event WHERE odometer_reading_id = :id) + " +
            "(SELECT COUNT(*) FROM refuel WHERE odometer_reading_id = :id)",
    )
    suspend fun usages(id: Long): Int

    @Insert
    suspend fun insert(reading: OdometerReading): Long

    @Update
    suspend fun update(reading: OdometerReading)

    @Query("DELETE FROM odometer_reading WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface InterventionTypeDao {
    @Query("SELECT * FROM intervention_type")
    fun observeAll(): Flow<List<InterventionType>>

    @Query("SELECT * FROM intervention_type ORDER BY id")
    suspend fun all(): List<InterventionType>

    @Query("SELECT * FROM intervention_type WHERE id = :id")
    suspend fun get(id: Long): InterventionType?

    @Query("SELECT * FROM intervention_type WHERE catalog_key = :key")
    suspend fun byKey(key: String): InterventionType?

    @Insert
    suspend fun insert(type: InterventionType): Long

    @Insert
    suspend fun insertAll(types: List<InterventionType>)

    @Update
    suspend fun update(type: InterventionType)

    @Query("DELETE FROM intervention_type WHERE id = :id AND catalog_key IS NULL")
    suspend fun deleteCustom(id: Long)

    @Query("DELETE FROM intervention_type WHERE catalog_key IS NULL")
    suspend fun deleteAllCustom()

    @Query(
        "SELECT (SELECT COUNT(*) FROM event_item WHERE intervention_type_id = :id) + " +
            "(SELECT COUNT(*) FROM reminder WHERE intervention_type_id = :id)",
    )
    suspend fun usages(id: Long): Int

    /** Contatori ricavati dagli eventi: restano corretti anche dopo cancellazioni e import. */
    @Query(
        "UPDATE intervention_type SET " +
            "use_count = (SELECT COUNT(*) FROM event_item i WHERE i.intervention_type_id = intervention_type.id), " +
            "last_used_at = (SELECT MAX(e.created_at) FROM maintenance_event e " +
            "JOIN event_item i ON i.event_id = e.id WHERE i.intervention_type_id = intervention_type.id)",
    )
    suspend fun refreshUsage()
}

@Dao
interface EventDao {
    @Transaction
    @Query("SELECT * FROM maintenance_event WHERE vehicle_id = :vehicleId ORDER BY date DESC, id DESC")
    fun observeForVehicle(vehicleId: Long): Flow<List<EventWithDetails>>

    @Transaction
    @Query("SELECT * FROM maintenance_event ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<EventWithDetails>>

    @Transaction
    @Query("SELECT * FROM maintenance_event WHERE id = :id")
    fun observe(id: Long): Flow<EventWithDetails?>

    @Transaction
    @Query("SELECT * FROM maintenance_event WHERE id = :id")
    suspend fun get(id: Long): EventWithDetails?

    @Transaction
    @Query("SELECT * FROM maintenance_event WHERE vehicle_id = :vehicleId ORDER BY date DESC, id DESC")
    suspend fun listForVehicle(vehicleId: Long): List<EventWithDetails>

    @Query("SELECT * FROM maintenance_event ORDER BY id")
    suspend fun allEvents(): List<MaintenanceEvent>

    @Query("SELECT * FROM event_item ORDER BY id")
    suspend fun allItems(): List<EventItem>

    @Query("SELECT * FROM attachment ORDER BY id")
    suspend fun allAttachments(): List<Attachment>

    @Query("SELECT * FROM attachment WHERE id = :id")
    suspend fun attachment(id: Long): Attachment?

    @Query(
        "SELECT a.* FROM attachment a JOIN maintenance_event e ON e.id = a.event_id WHERE e.vehicle_id = :vehicleId",
    )
    suspend fun attachmentsOfVehicle(vehicleId: Long): List<Attachment>

    @Insert
    suspend fun insertEvent(event: MaintenanceEvent): Long

    @Update
    suspend fun updateEvent(event: MaintenanceEvent)

    @Query("DELETE FROM maintenance_event WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM event_item WHERE event_id = :eventId ORDER BY sort")
    suspend fun items(eventId: Long): List<EventItem>

    @Query("SELECT * FROM event_item WHERE id = :id")
    suspend fun item(id: Long): EventItem?

    @Insert
    suspend fun insertItem(item: EventItem): Long

    @Update
    suspend fun updateItem(item: EventItem)

    @Query("DELETE FROM event_item WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Insert
    suspend fun insertAttachment(attachment: Attachment): Long

    @Query("DELETE FROM attachment WHERE id = :id")
    suspend fun deleteAttachment(id: Long)

    /** Ultima volta che lo stesso tipo è stato usato su quel mezzo con un ricambio indicato. */
    @Query(
        "SELECT i.* FROM event_item i JOIN maintenance_event e ON e.id = i.event_id " +
            "WHERE e.vehicle_id = :vehicleId AND i.intervention_type_id = :typeId " +
            "AND (i.part_brand IS NOT NULL OR i.part_model IS NOT NULL OR i.part_spec IS NOT NULL) " +
            "ORDER BY e.date DESC, i.id DESC LIMIT 1",
    )
    suspend fun lastItemWithPart(vehicleId: Long, typeId: Long): EventItem?

    @Query(
        "SELECT workshop_name FROM maintenance_event WHERE workshop_name IS NOT NULL AND workshop_name != '' " +
            "GROUP BY workshop_name COLLATE NOCASE ORDER BY MAX(date) DESC",
    )
    fun observeWorkshops(): Flow<List<String>>
}

@Dao
interface ComponentDao {
    @Transaction
    @Query("SELECT * FROM component WHERE vehicle_id = :vehicleId")
    fun observeForVehicle(vehicleId: Long): Flow<List<ComponentWithPeriods>>

    @Transaction
    @Query("SELECT * FROM component")
    fun observeAll(): Flow<List<ComponentWithPeriods>>

    @Transaction
    @Query("SELECT * FROM component WHERE vehicle_id = :vehicleId AND kind = :kind AND slot = :slot")
    suspend fun inSlot(vehicleId: Long, kind: ComponentKind, slot: ComponentSlot): List<ComponentWithPeriods>

    @Transaction
    @Query("SELECT * FROM component WHERE id = :id")
    suspend fun getWithPeriods(id: Long): ComponentWithPeriods?

    @Query("SELECT * FROM component WHERE id = :id")
    suspend fun get(id: Long): VehicleComponent?

    @Query("SELECT * FROM component WHERE created_by_item_id = :itemId")
    suspend fun createdBy(itemId: Long): VehicleComponent?

    @Query("SELECT * FROM component ORDER BY id")
    suspend fun all(): List<VehicleComponent>

    @Query("SELECT * FROM component_period ORDER BY id")
    suspend fun allPeriods(): List<ComponentPeriod>

    @Query("SELECT * FROM component_period WHERE start_item_id = :itemId")
    suspend fun periodsStartedBy(itemId: Long): List<ComponentPeriod>

    @Query("SELECT * FROM component_period WHERE end_item_id = :itemId")
    suspend fun periodsEndedBy(itemId: Long): List<ComponentPeriod>

    @Insert
    suspend fun insert(component: VehicleComponent): Long

    @Update
    suspend fun update(component: VehicleComponent)

    @Query("DELETE FROM component WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertPeriod(period: ComponentPeriod): Long

    @Update
    suspend fun updatePeriod(period: ComponentPeriod)

    @Query("DELETE FROM component_period WHERE id = :id")
    suspend fun deletePeriod(id: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder WHERE vehicle_id = :vehicleId")
    fun observeForVehicle(vehicleId: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder")
    fun observeAll(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder WHERE id = :id")
    fun observe(id: Long): Flow<Reminder?>

    @Query("SELECT * FROM reminder WHERE id = :id")
    suspend fun get(id: Long): Reminder?

    @Query("SELECT * FROM reminder ORDER BY id")
    suspend fun all(): List<Reminder>

    @Query("SELECT * FROM reminder WHERE vehicle_id = :vehicleId AND status = 'ATTIVA'")
    suspend fun active(vehicleId: Long): List<Reminder>

    @Query(
        "SELECT r.* FROM reminder r JOIN vehicle v ON v.id = r.vehicle_id WHERE r.status = 'ATTIVA' AND v.archived = 0",
    )
    suspend fun activeOfActiveVehicles(): List<Reminder>

    @Query("SELECT * FROM reminder WHERE completed_event_id = :eventId")
    suspend fun completedBy(eventId: Long): List<Reminder>

    @Query("SELECT * FROM reminder WHERE series_id = :seriesId ORDER BY id")
    suspend fun series(seriesId: Long): List<Reminder>

    @Insert
    suspend fun insert(reminder: Reminder): Long

    @Update
    suspend fun update(reminder: Reminder)

    @Delete
    suspend fun delete(reminder: Reminder)

    @Query("UPDATE reminder SET snoozed_until = :until WHERE id = :id")
    suspend fun snooze(id: Long, until: LocalDate?)
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_log")
    suspend fun all(): List<NotificationLog>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(rows: List<NotificationLog>)

    @Query("DELETE FROM notification_log WHERE sent_date < :before")
    suspend fun deleteOlderThan(before: LocalDate)

    @Query("DELETE FROM notification_log")
    suspend fun clear()
}

@Dao
interface RefuelDao {
    @Transaction
    @Query("SELECT * FROM refuel WHERE vehicle_id = :vehicleId ORDER BY date DESC, id DESC")
    fun observeForVehicle(vehicleId: Long): Flow<List<RefuelWithKm>>

    @Transaction
    @Query("SELECT * FROM refuel ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<RefuelWithKm>>

    @Transaction
    @Query("SELECT * FROM refuel WHERE id = :id")
    suspend fun get(id: Long): RefuelWithKm?

    @Query("SELECT * FROM refuel ORDER BY id")
    suspend fun all(): List<Refuel>

    @Insert
    suspend fun insert(refuel: Refuel): Long

    @Update
    suspend fun update(refuel: Refuel)

    @Query("DELETE FROM refuel WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        "SELECT station FROM refuel WHERE station IS NOT NULL AND station != '' " +
            "GROUP BY station COLLATE NOCASE ORDER BY MAX(date) DESC",
    )
    fun observeStations(): Flow<List<String>>
}

/** Cancellazione completa, usata solo dall'import dentro la sua transazione. */
@Dao
interface WipeDao {
    @Query("DELETE FROM vehicle")
    suspend fun vehicles()

    @Query("DELETE FROM notification_log")
    suspend fun notificationLog()

    @Query("DELETE FROM intervention_type WHERE catalog_key IS NULL")
    suspend fun customTypes()
}

/** Inserimenti in blocco dell'import, con gli id del backup. */
@Dao
interface BackupDao {
    @Insert
    suspend fun vehicles(rows: List<Vehicle>)

    @Insert
    suspend fun readings(rows: List<OdometerReading>)

    @Insert
    suspend fun events(rows: List<MaintenanceEvent>)

    @Insert
    suspend fun items(rows: List<EventItem>)

    @Insert
    suspend fun attachments(rows: List<Attachment>)

    @Insert
    suspend fun components(rows: List<VehicleComponent>)

    @Insert
    suspend fun periods(rows: List<ComponentPeriod>)

    @Insert
    suspend fun reminders(rows: List<Reminder>)

    @Insert
    suspend fun refuels(rows: List<Refuel>)
}
