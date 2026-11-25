package it.davide.mygarage.core.data

import androidx.room.withTransaction
import it.davide.mygarage.core.database.Attachment
import it.davide.mygarage.core.database.EventDao
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.MaintenanceEvent
import it.davide.mygarage.core.database.MyGarageDatabase
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.ReadingSource
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class ItemDraft(
    val id: Long = 0,
    val typeId: Long,
    val costCents: Long? = null,
    val partBrand: String? = null,
    val partModel: String? = null,
    val partSpec: String? = null,
    val quantity: Long? = null,
    val quantityUnit: String? = null,
    val notes: String? = null,
    val component: ComponentDraft = ComponentDraft(),
)

data class EventDraft(
    val id: Long = 0,
    val vehicleId: Long,
    val date: LocalDate,
    val km: Int?,
    val title: String? = null,
    val totalCostCents: Long? = null,
    val execution: Execution? = null,
    val workshopName: String? = null,
    val notes: String? = null,
    val items: List<ItemDraft>,
    val newAttachments: List<StoredFile> = emptyList(),
    val removedAttachmentIds: Set<Long> = emptySet(),
)

/** [componentsKept] true se una voce tolta aveva agito su componenti che non si possono più annullare. */
data class SaveEventResult(val eventId: Long, val componentsKept: Boolean)

/** Cosa succede eliminando un evento: serve al dialog di conferma. */
data class DeleteImpact(val componentsKept: Boolean, val reopensReminders: Boolean, val remindersKept: Boolean)

@Singleton
class EventRepository @Inject constructor(
    private val db: MyGarageDatabase,
    private val dao: EventDao,
    private val odometer: OdometerRepository,
    private val catalog: CatalogRepository,
    private val components: ComponentRepository,
    private val reminders: ReminderRepository,
    private val attachments: AttachmentStorage,
    private val clock: Clock,
) {
    fun observe(vehicleId: Long): Flow<List<EventWithDetails>> = dao.observeForVehicle(vehicleId)

    fun observeAll(): Flow<List<EventWithDetails>> = dao.observeAll()

    fun observeOne(id: Long): Flow<EventWithDetails?> = dao.observe(id)

    fun workshops(): Flow<List<String>> = dao.observeWorkshops()

    suspend fun get(id: Long): EventWithDetails? = dao.get(id)

    suspend fun attachment(id: Long): Attachment? = dao.attachment(id)

    suspend fun lastItemWithPart(vehicleId: Long, typeId: Long): EventItem? = dao.lastItemWithPart(vehicleId, typeId)

    suspend fun lastDateOfType(vehicleId: Long, typeId: Long): LocalDate? =
        dao.listForVehicle(vehicleId).firstOrNull { e -> e.items.any { it.interventionTypeId == typeId } }?.event?.date

    suspend fun save(draft: EventDraft): SaveEventResult {
        catalog.ensureSeeded()
        var componentsKept = false
        val filesToDelete = mutableListOf<String>()
        val eventId = db.withTransaction {
            val now = clock.nowMillis()
            val old = if (draft.id != 0L) dao.get(draft.id) else null
            val readingId = odometer.upsertLinked(
                draft.vehicleId, old?.event?.odometerReadingId, draft.date, draft.km, ReadingSource.INTERVENTO,
            )
            val event = MaintenanceEvent(
                id = draft.id,
                vehicleId = draft.vehicleId,
                date = draft.date,
                odometerReadingId = readingId,
                title = draft.title,
                totalCostCents = draft.totalCostCents,
                execution = draft.execution,
                workshopName = draft.workshopName,
                notes = draft.notes,
                createdAt = old?.event?.createdAt ?: now,
                updatedAt = now,
            )
            val id = if (old == null) dao.insertEvent(event) else draft.id.also { dao.updateEvent(event) }
            if (old?.event?.odometerReadingId != readingId) odometer.deleteIfOrphan(old?.event?.odometerReadingId)

            val oldItems = old?.items.orEmpty().associateBy { it.id }
            val keptIds = draft.items.map { it.id }.toSet()
            oldItems.values.filter { it.id !in keptIds }.sortedByDescending { it.sort }.forEach { removed ->
                if (!components.undo(removed.id)) componentsKept = true
                dao.deleteItem(removed.id)
            }
            draft.items.forEachIndexed { index, d -> saveItem(id, index, d, draft, isNew = d.id !in oldItems) }

            draft.newAttachments.forEach { f ->
                dao.insertAttachment(
                    Attachment(
                        eventId = id,
                        fileName = f.fileName,
                        originalName = f.originalName,
                        mimeType = f.mimeType,
                        sizeBytes = f.sizeBytes,
                        createdAt = now,
                    ),
                )
            }
            old?.attachments.orEmpty().filter { it.id in draft.removedAttachmentIds }.forEach {
                dao.deleteAttachment(it.id)
                filesToDelete += it.fileName
            }
            catalog.refreshUsage()
            id
        }
        // I file si toccano solo a transazione riuscita.
        filesToDelete.forEach { attachments.delete(it) }
        return SaveEventResult(eventId, componentsKept)
    }

    private suspend fun saveItem(eventId: Long, index: Int, d: ItemDraft, draft: EventDraft, isNew: Boolean) {
        val type = catalog.get(d.typeId) ?: return
        val item = EventItem(
            id = if (isNew) 0 else d.id,
            eventId = eventId,
            interventionTypeId = d.typeId,
            costCents = d.costCents,
            partBrand = d.partBrand,
            partModel = d.partModel,
            partSpec = d.partSpec,
            quantity = d.quantity,
            quantityUnit = d.quantityUnit,
            notes = d.notes,
            sort = index,
        )
        if (isNew) {
            val saved = item.copy(id = dao.insertItem(item))
            if (type.kind != null && type.slot != null) {
                components.apply(draft.vehicleId, saved, type.kind, type.slot, draft.date, draft.km, d.component)
            }
        } else {
            dao.updateItem(item)
            components.updateFromItem(item, d.component)
            components.propagate(item.id, draft.date, draft.km)
        }
    }

    suspend fun deleteImpact(eventId: Long): DeleteImpact {
        val items = dao.items(eventId)
        val hasReminders = reminders.hasCompletedBy(eventId)
        val canReopen = reminders.canReopenAllCompletedBy(eventId)
        return DeleteImpact(
            componentsKept = items.any { !components.canUndo(it.id) },
            reopensReminders = hasReminders && canReopen,
            remindersKept = hasReminders && !canReopen,
        )
    }

    suspend fun delete(eventId: Long) {
        val files = mutableListOf<String>()
        db.withTransaction {
            val e = dao.get(eventId) ?: return@withTransaction
            e.items.sortedByDescending { it.sort }.forEach { components.undo(it.id) }
            reminders.reopenCompletedBy(eventId)
            files += e.attachments.map { it.fileName }
            dao.deleteEvent(eventId)
            odometer.deleteIfOrphan(e.event.odometerReadingId)
            catalog.refreshUsage()
        }
        files.forEach { attachments.delete(it) }
    }

    suspend fun cleanOrphanFiles() = attachments.cleanOrphans(dao.allAttachments().map { it.fileName }.toSet())
}
