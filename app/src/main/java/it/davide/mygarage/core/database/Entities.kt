package it.davide.mygarage.core.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelType
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.ReadingSource
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.model.VehicleType
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "vehicle")
data class Vehicle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: VehicleType,
    val brand: String? = null,
    val model: String? = null,
    val version: String? = null,
    val year: Int? = null,
    val plate: String? = null,
    val vin: String? = null,
    @ColumnInfo(name = "fuel_type") val fuelType: FuelType? = null,
    @ColumnInfo(name = "displacement_cc") val displacementCc: Int? = null,
    @ColumnInfo(name = "first_registration_date") val firstRegistrationDate: LocalDate? = null,
    @ColumnInfo(name = "purchase_date") val purchaseDate: LocalDate? = null,
    @ColumnInfo(name = "purchase_km") val purchaseKm: Int? = null,
    @ColumnInfo(name = "illustration_id") val illustrationId: String,
    @ColumnInfo(name = "body_color") val bodyColor: String,
    @ColumnInfo(name = "label_color") val labelColor: String,
    val notes: String? = null,
    val archived: Boolean = false,
    @ColumnInfo(name = "archived_at") val archivedAt: Instant? = null,
    @ColumnInfo(name = "ask_km_enabled") val askKmEnabled: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
) {
    /** "Yamaha Ténéré 700", oppure null se non c'è nulla. */
    val brandAndModel: String? get() = listOfNotNull(brand, model).joinToString(" ").ifBlank { null }
}

@Entity(
    tableName = "odometer_reading",
    foreignKeys = [
        ForeignKey(Vehicle::class, ["id"], ["vehicle_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("vehicle_id", "date")],
)
data class OdometerReading(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    val date: LocalDate,
    val km: Int,
    val source: ReadingSource,
    val note: String? = null,
)

@Entity(
    tableName = "intervention_type",
    indices = [Index("catalog_key", unique = true)],
)
data class InterventionType(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "catalog_key") val catalogKey: String? = null,
    @ColumnInfo(name = "custom_name") val customName: String? = null,
    @ColumnInfo(name = "category_code") val categoryCode: Category,
    @ColumnInfo(name = "vehicle_types") val vehicleTypes: String,
    @ColumnInfo(name = "component_kind") val componentKind: ComponentKind? = null,
    @ColumnInfo(name = "component_slot") val componentSlot: ComponentSlot? = null,
    val hidden: Boolean = false,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Instant? = null,
    @ColumnInfo(name = "use_count") val useCount: Int = 0,
)

@Entity(
    tableName = "maintenance_event",
    foreignKeys = [
        ForeignKey(Vehicle::class, ["id"], ["vehicle_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(OdometerReading::class, ["id"], ["odometer_reading_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("vehicle_id", "date"), Index("odometer_reading_id")],
)
data class MaintenanceEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    val date: LocalDate,
    @ColumnInfo(name = "odometer_reading_id") val odometerReadingId: Long? = null,
    val title: String? = null,
    @ColumnInfo(name = "total_cost_cents") val totalCostCents: Long? = null,
    val execution: Execution? = null,
    @ColumnInfo(name = "workshop_name") val workshopName: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "event_item",
    foreignKeys = [
        ForeignKey(MaintenanceEvent::class, ["id"], ["event_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(InterventionType::class, ["id"], ["intervention_type_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("event_id"), Index("intervention_type_id")],
)
data class EventItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_id") val eventId: Long,
    @ColumnInfo(name = "intervention_type_id") val interventionTypeId: Long,
    @ColumnInfo(name = "cost_cents") val costCents: Long? = null,
    @ColumnInfo(name = "part_brand") val partBrand: String? = null,
    @ColumnInfo(name = "part_model") val partModel: String? = null,
    @ColumnInfo(name = "part_spec") val partSpec: String? = null,
    /** In millesimi, come tutte le quantità. */
    val quantity: Long? = null,
    @ColumnInfo(name = "quantity_unit") val quantityUnit: String? = null,
    val notes: String? = null,
    val sort: Int = 0,
) {
    val partLabel: String? get() = listOfNotNull(partBrand, partModel, partSpec).joinToString(" ").ifBlank { null }
}

@Entity(
    tableName = "attachment",
    foreignKeys = [
        ForeignKey(MaintenanceEvent::class, ["id"], ["event_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("event_id")],
)
data class Attachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_id") val eventId: Long,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "original_name") val originalName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

@Entity(
    tableName = "component",
    foreignKeys = [
        ForeignKey(Vehicle::class, ["id"], ["vehicle_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(EventItem::class, ["id"], ["created_by_item_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(EventItem::class, ["id"], ["closed_by_item_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("vehicle_id"), Index("created_by_item_id"), Index("closed_by_item_id")],
)
data class VehicleComponent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    val kind: ComponentKind,
    val slot: ComponentSlot,
    val season: Season? = null,
    val brand: String? = null,
    val model: String? = null,
    val spec: String? = null,
    @ColumnInfo(name = "production_info") val productionInfo: String? = null,
    val status: ComponentStatus,
    val notes: String? = null,
    @ColumnInfo(name = "created_by_item_id") val createdByItemId: Long? = null,
    @ColumnInfo(name = "closed_by_item_id") val closedByItemId: Long? = null,
) {
    val label: String? get() = listOfNotNull(brand, model).joinToString(" ").ifBlank { null }
}

@Entity(
    tableName = "component_period",
    foreignKeys = [
        ForeignKey(VehicleComponent::class, ["id"], ["component_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(EventItem::class, ["id"], ["start_item_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(EventItem::class, ["id"], ["end_item_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("component_id"), Index("start_item_id"), Index("end_item_id")],
)
data class ComponentPeriod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "component_id") val componentId: Long,
    /** Null quando non si sa da quando il componente è montato. */
    @ColumnInfo(name = "start_date") val startDate: LocalDate? = null,
    @ColumnInfo(name = "start_km") val startKm: Int? = null,
    @ColumnInfo(name = "start_item_id") val startItemId: Long? = null,
    @ColumnInfo(name = "end_date") val endDate: LocalDate? = null,
    @ColumnInfo(name = "end_km") val endKm: Int? = null,
    @ColumnInfo(name = "end_item_id") val endItemId: Long? = null,
) {
    val isOpen: Boolean get() = endDate == null
}

@Entity(
    tableName = "reminder",
    foreignKeys = [
        ForeignKey(Vehicle::class, ["id"], ["vehicle_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(InterventionType::class, ["id"], ["intervention_type_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(MaintenanceEvent::class, ["id"], ["completed_event_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("vehicle_id", "due_date"), Index("intervention_type_id"), Index("completed_event_id"), Index("series_id"),
    ],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    /** Le occorrenze della stessa ricorrenza condividono l'id della prima. */
    @ColumnInfo(name = "series_id") val seriesId: Long = 0,
    val template: ReminderTemplate,
    val title: String,
    @ColumnInfo(name = "intervention_type_id") val interventionTypeId: Long? = null,
    val kind: ReminderKind,
    @ColumnInfo(name = "due_date") val dueDate: LocalDate? = null,
    @ColumnInfo(name = "due_km") val dueKm: Int? = null,
    @ColumnInfo(name = "interval_months") val intervalMonths: Int? = null,
    @ColumnInfo(name = "interval_km") val intervalKm: Int? = null,
    @ColumnInfo(name = "recurrence_base") val recurrenceBase: RecurrenceBase = RecurrenceBase.NESSUNA,
    @ColumnInfo(name = "notify_offsets") val notifyOffsets: String = "",
    @ColumnInfo(name = "repeat_after_due") val repeatAfterDue: Boolean = true,
    val status: ReminderStatus = ReminderStatus.ATTIVA,
    @ColumnInfo(name = "completed_date") val completedDate: LocalDate? = null,
    @ColumnInfo(name = "completed_km") val completedKm: Int? = null,
    @ColumnInfo(name = "completed_event_id") val completedEventId: Long? = null,
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: LocalDate? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
)

@Entity(
    tableName = "notification_log",
    foreignKeys = [
        ForeignKey(Reminder::class, ["id"], ["reminder_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Vehicle::class, ["id"], ["vehicle_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("reminder_id"), Index("vehicle_id")],
)
data class NotificationLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "reminder_id") val reminderId: Long? = null,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long? = null,
    val key: String,
    @ColumnInfo(name = "sent_date") val sentDate: LocalDate,
)

@Entity(
    tableName = "refuel",
    foreignKeys = [
        ForeignKey(Vehicle::class, ["id"], ["vehicle_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(OdometerReading::class, ["id"], ["odometer_reading_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("vehicle_id", "date"), Index("odometer_reading_id")],
)
data class Refuel(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    val date: LocalDate,
    @ColumnInfo(name = "odometer_reading_id") val odometerReadingId: Long? = null,
    val fuel: Fuel,
    @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
    val unit: FuelUnit,
    @ColumnInfo(name = "unit_price_milli") val unitPriceMilli: Long,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
    @ColumnInfo(name = "is_full") val isFull: Boolean = true,
    @ColumnInfo(name = "missed_previous") val missedPrevious: Boolean = false,
    val station: String? = null,
    val notes: String? = null,
)

// --- Relazioni ---

data class EventWithDetails(
    @Embedded val event: MaintenanceEvent,
    @Relation(parentColumn = "odometer_reading_id", entityColumn = "id") val reading: OdometerReading?,
    @Relation(parentColumn = "id", entityColumn = "event_id") val items: List<EventItem>,
    @Relation(parentColumn = "id", entityColumn = "event_id") val attachments: List<Attachment>,
) {
    val km: Int? get() = reading?.km
    val sortedItems: List<EventItem> get() = items.sortedBy { it.sort }

    /** Costo totale; se manca, somma delle voci; null se non c'è nessun importo. */
    val costCents: Long?
        get() = event.totalCostCents ?: items.mapNotNull { it.costCents }.takeIf { it.isNotEmpty() }?.sum()
}

data class RefuelWithKm(
    @Embedded val refuel: Refuel,
    @Relation(parentColumn = "odometer_reading_id", entityColumn = "id") val reading: OdometerReading?,
) {
    val km: Int? get() = reading?.km
}

data class ComponentWithPeriods(
    @Embedded val component: VehicleComponent,
    @Relation(parentColumn = "id", entityColumn = "component_id") val periods: List<ComponentPeriod>,
)
