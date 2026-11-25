package it.davide.mygarage.feature.event

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.data.AttachmentStorage
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.ComponentDraft
import it.davide.mygarage.core.data.ComponentRepository
import it.davide.mygarage.core.data.EventDraft
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.InspectionService
import it.davide.mygarage.core.data.ItemDraft
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.StoredFile
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Attachment
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.domain.KmConflict
import it.davide.mygarage.core.domain.OdometerMath
import it.davide.mygarage.core.domain.catalog.CatalogKeys
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.navigation.EventFormRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Voce nel form. [key] è solo locale e resta stabile mentre si modifica. */
data class ItemUi(
    val key: Long,
    val id: Long = 0,
    val type: InterventionInfo,
    val cost: String = "",
    val brand: String = "",
    val model: String = "",
    val spec: String = "",
    val quantity: String = "",
    val unit: String = "",
    val notes: String = "",
    val season: Season? = null,
    val productionInfo: String = "",
    val oldToStorage: Boolean = false,
    val mountExistingId: Long? = null,
    /** Treni in deposito tra cui scegliere nel cambio stagionale. */
    val stored: List<ComponentWithPeriods> = emptyList(),
    /** Componente montato adesso nella posizione, che verrà sostituito. */
    val mounted: ComponentWithPeriods? = null,
) {
    val isComponent: Boolean get() = type.kind != null
    val isTyreSet: Boolean get() = type.kind == ComponentKind.PNEUMATICO &&
        (type.slot == ComponentSlot.TRENO || type.slot == ComponentSlot.CAMBIO_STAGIONALE)
    val mountsNew: Boolean get() = mountExistingId == null
}

data class EventFormState(
    val loading: Boolean = true,
    val vehicle: Vehicle? = null,
    val eventId: Long = 0,
    val date: LocalDate = LocalDate.now(),
    val km: String = "",
    val lastKm: String = "",
    val kmTouched: Boolean = false,
    val title: String = "",
    val total: String = "",
    val totalTouched: Boolean = false,
    val execution: Execution? = null,
    val workshop: String = "",
    val notes: String = "",
    val items: List<ItemUi> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val newFiles: List<StoredFile> = emptyList(),
    val removedIds: Set<Long> = emptySet(),
    val importing: Boolean = false,
    val kmError: Boolean = false,
    val itemsError: Boolean = false,
    val conflicts: List<KmConflict> = emptyList(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
    /** Scadenze da proporre per la chiusura dopo il salvataggio, una alla volta. */
    val proposals: List<Reminder> = emptyList(),
    val offerInspection: Boolean = false,
    val done: Boolean = false,
    val savedEventId: Long = 0,
) {
    val isNew: Boolean get() = eventId == 0L
    val kmRequired: Boolean get() = items.isEmpty() || items.any { it.type.category != Category.PRATICHE }
    val itemsSum: Long? get() = items.mapNotNull { Parse.cents(it.cost) }.takeIf { it.isNotEmpty() }?.sum()
    val visibleAttachments: List<Attachment> get() = attachments.filter { it.id !in removedIds }
}

@HiltViewModel
class EventFormViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val vehicles: VehicleRepository,
    private val events: EventRepository,
    private val odometer: OdometerRepository,
    private val catalog: CatalogRepository,
    private val components: ComponentRepository,
    private val reminders: ReminderRepository,
    private val inspections: InspectionService,
    private val storage: AttachmentStorage,
    private val messages: AppMessages,
    private val clock: Clock,
) : ViewModel() {
    private val route = savedState.toRoute<EventFormRoute>()
    private val _state = MutableStateFlow(EventFormState())
    val state = _state.asStateFlow()
    val types = catalog.types.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val workshops = events.workshops().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var nextKey = 1L

    /** Voci con componente appena aggiunte: per ognuna si apre da sola la scheda della voce. */
    private val _editQueue = MutableStateFlow<List<Long>>(emptyList())
    val editQueue = _editQueue.asStateFlow()

    private var initialTypeIds: Set<Long> = emptySet()

    init {
        viewModelScope.launch {
            val existing = if (route.eventId != 0L) events.get(route.eventId) else null
            val vehicle = vehicles.get(existing?.event?.vehicleId ?: route.vehicleId)
            if (existing != null) {
                val items = existing.sortedItems.mapNotNull { loadItem(it) }
                initialTypeIds = items.map { it.type.id }.toSet()
                val sum = existing.items.mapNotNull { it.costCents }.takeIf { it.isNotEmpty() }?.sum()
                _state.value = EventFormState(
                    loading = false, vehicle = vehicle, eventId = existing.event.id, date = existing.event.date,
                    km = existing.km?.toString().orEmpty(), title = existing.event.title.orEmpty(),
                    total = Parse.centsToInput(existing.event.totalCostCents),
                    totalTouched = existing.event.totalCostCents != sum, execution = existing.event.execution,
                    workshop = existing.event.workshopName.orEmpty(), notes = existing.event.notes.orEmpty(),
                    items = items, attachments = existing.attachments,
                )
            } else {
                val reminder = if (route.reminderId != 0L) reminders.get(route.reminderId) else null
                val type = reminder?.interventionTypeId?.let { catalog.get(it) }
                val lastKm = odometer.last(route.vehicleId)?.km?.toString().orEmpty()
                _state.value = EventFormState(
                    loading = false, vehicle = vehicle,
                    date = route.date?.let(LocalDate::parse) ?: clock.today(),
                    km = lastKm, lastKm = lastKm,
                    title = if (reminder != null && type == null) reminder.title else "",
                )
                if (type != null) addTypes(listOf(type), markDirty = false)
            }
        }
    }

    private suspend fun loadItem(item: EventItem): ItemUi? {
        val type = catalog.get(item.interventionTypeId) ?: return null
        val created = components.createdBy(item.id)
        val mounted = if (type.isSeasonalChange) components.mountedBy(item.id) else created
        return ItemUi(
            key = nextKey++, id = item.id, type = type, cost = Parse.centsToInput(item.costCents),
            brand = item.partBrand.orEmpty(), model = item.partModel.orEmpty(), spec = item.partSpec.orEmpty(),
            quantity = Parse.milliToInput(item.quantity), unit = item.quantityUnit.orEmpty(),
            notes = item.notes.orEmpty(), season = created?.season,
            productionInfo = created?.productionInfo.orEmpty(),
            mountExistingId = mounted?.id?.takeIf { created == null },
        )
    }

    private suspend fun newItem(type: InterventionInfo): ItemUi {
        val vehicleId = _state.value.vehicle?.id ?: route.vehicleId
        val kind = type.kind
        val slot = type.slot
        if (kind == null || slot == null) {
            val last = events.lastItemWithPart(vehicleId, type.id)
            return ItemUi(
                key = nextKey++, type = type, brand = last?.partBrand.orEmpty(), model = last?.partModel.orEmpty(),
                spec = last?.partSpec.orEmpty(),
            )
        }
        val realSlot = if (type.isSeasonalChange) ComponentSlot.TRENO else slot
        val inSlot = components.inSlot(vehicleId, kind, realSlot)
        val stored = inSlot.filter { it.component.status == ComponentStatus.IN_DEPOSITO }
        val mounted = inSlot.firstOrNull { it.component.status == ComponentStatus.MONTATO }
        val latest = components.latestInSlot(vehicleId, kind, realSlot)
        if (type.isSeasonalChange) {
            return ItemUi(
                key = nextKey++, type = type, stored = stored, mounted = mounted,
                mountExistingId = stored.firstOrNull()?.component?.id,
            )
        }
        return ItemUi(
            key = nextKey++, type = type, brand = latest?.brand.orEmpty(), model = latest?.model.orEmpty(),
            spec = latest?.spec.orEmpty(), season = latest?.season, productionInfo = latest?.productionInfo.orEmpty(),
            stored = stored, mounted = mounted,
        )
    }

    fun edit(transform: (EventFormState) -> EventFormState) =
        _state.update { transform(it).copy(dirty = true, kmError = false, itemsError = false).withDefaults() }

    /**
     * Valori proposti finché l'utente non li tocca: il totale segue la somma delle voci; i km sono gli ultimi noti,
     * ma restano vuoti per le sole pratiche, altrimenti un pagamento creerebbe una lettura falsa.
     */
    private fun EventFormState.withDefaults(): EventFormState = copy(
        total = if (totalTouched) total else Parse.centsToInput(itemsSum),
        km = if (!isNew || kmTouched) km else lastKm.takeIf { kmRequired }.orEmpty(),
    )

    fun addTypes(list: List<InterventionInfo>, markDirty: Boolean = true) {
        viewModelScope.launch {
            val present = _state.value.items.map { it.type.id }.toSet()
            val added = list.filter { it.id !in present }.map { newItem(it) }
            _state.update {
                it.copy(items = it.items + added, dirty = it.dirty || markDirty, itemsError = false, kmError = false)
                    .withDefaults()
            }
            _editQueue.update { q -> q + added.filter { it.isComponent }.map { it.key } }
        }
    }

    fun consumeQueued(key: Long) = _editQueue.update { it - key }

    suspend fun createCustom(name: String, category: Category): InterventionInfo = catalog.addCustom(name, category)

    fun updateItem(item: ItemUi) = edit { s -> s.copy(items = s.items.map { if (it.key == item.key) item else it }) }

    fun removeItem(key: Long) = edit { s -> s.copy(items = s.items.filter { it.key != key }) }

    // --- Allegati ---

    fun newCameraFile(): File = storage.newCameraFile()

    fun importFiles(uris: List<Uri>, fallbackName: String) {
        if (uris.isEmpty()) return
        _state.update { it.copy(importing = true) }
        viewModelScope.launch {
            uris.forEach { uri ->
                runCatching { storage.import(uri, fallbackName) }
                    .onSuccess { f -> _state.update { it.copy(newFiles = it.newFiles + f, dirty = true) } }
                    .onFailure { messages.show(R.string.attachment_error) }
            }
            _state.update { it.copy(importing = false) }
        }
    }

    fun removeNewFile(file: StoredFile) {
        storage.delete(file.fileName)
        edit { it.copy(newFiles = it.newFiles - file) }
    }

    fun removeAttachment(a: Attachment) = edit { it.copy(removedIds = it.removedIds + a.id) }

    fun file(name: String): File = storage.file(name)

    /** Uscita senza salvare: i file copiati non servono più. */
    fun discard() = _state.value.newFiles.forEach { storage.delete(it.fileName) }

    // --- Salvataggio ---

    fun dismissConflicts() = _state.update { it.copy(conflicts = emptyList()) }

    fun save(force: Boolean = false) {
        val s = _state.value
        val vehicle = s.vehicle ?: return
        val km = Parse.km(s.km)
        val kmError = km == null && s.kmRequired
        if (s.items.isEmpty() || kmError) {
            _state.update { it.copy(itemsError = s.items.isEmpty(), kmError = kmError) }
            return
        }
        if (s.saving) return
        viewModelScope.launch {
            if (!force && km != null) {
                val readingId = if (s.isNew) null else events.get(s.eventId)?.event?.odometerReadingId
                val conflicts = OdometerMath.conflicts(odometer.list(vehicle.id), s.date, km, readingId)
                if (conflicts.isNotEmpty()) {
                    _state.update { it.copy(conflicts = conflicts) }
                    return@launch
                }
            }
            _state.update { it.copy(saving = true, conflicts = emptyList()) }
            runCatching { events.save(draft(s, vehicle, km)) }
                .onSuccess { r ->
                    if (r.componentsKept) {
                        messages.show(R.string.event_components_kept)
                    } else {
                        messages.show(if (s.isNew) R.string.event_registered else R.string.event_saved)
                    }
                    afterSave(s, vehicle, km, r.eventId)
                }
                .onFailure {
                    messages.show(R.string.error_generic)
                    _state.update { it.copy(saving = false) }
                }
        }
    }

    private fun draft(s: EventFormState, vehicle: Vehicle, km: Int?) = EventDraft(
        id = s.eventId,
        vehicleId = vehicle.id,
        date = s.date,
        km = km,
        title = s.title.clean(),
        totalCostCents = Parse.cents(s.total),
        execution = s.execution,
        workshopName = s.workshop.clean(),
        notes = s.notes.clean(),
        items = s.items.map { i ->
            ItemDraft(
                id = i.id,
                typeId = i.type.id,
                costCents = Parse.cents(i.cost),
                // Un treno rimontato ha già la sua marca: la voce non la ripete.
                partBrand = i.brand.clean().takeIf { i.mountsNew },
                partModel = i.model.clean().takeIf { i.mountsNew },
                partSpec = i.spec.clean().takeIf { i.mountsNew },
                quantity = Parse.milli(i.quantity),
                quantityUnit = i.unit.clean(),
                notes = i.notes.clean(),
                component = ComponentDraft(i.season, i.productionInfo.clean(), i.oldToStorage, i.mountExistingId),
            )
        },
        newAttachments = s.newFiles,
        removedAttachmentIds = s.removedIds,
    )

    private fun String.clean(): String? = trim().ifEmpty { null }

    private suspend fun afterSave(s: EventFormState, vehicle: Vehicle, km: Int?, eventId: Long) {
        if (route.reminderId != 0L) reminders.complete(route.reminderId, s.date, km, eventId)
        val newTypes = s.items.map { it.type.id }.toSet() - initialTypeIds
        val matching = reminders.matching(vehicle.id, newTypes).filter { it.id != route.reminderId }
            .filter { r -> route.reminderId == 0L || reminders.get(route.reminderId)?.seriesId != r.seriesId }
        val inspected = s.items.any { it.type.key == CatalogKeys.INSPECTION && it.type.id in newTypes }
        val offer = inspected && matching.isEmpty() && !inspections.hasActive(vehicle.id)
        _state.update {
            it.copy(
                savedEventId = eventId, proposals = matching, offerInspection = offer,
                done = matching.isEmpty() && !offer, dirty = false, newFiles = emptyList(),
            )
        }
    }

    /** Risposta a "Chiudere la scadenza «X»?". */
    fun answerProposal(close: Boolean) {
        val s = _state.value
        val first = s.proposals.firstOrNull() ?: return
        viewModelScope.launch {
            if (close) {
                reminders.complete(first.id, s.date, Parse.km(s.km), s.savedEventId)
                messages.show(R.string.reminder_completed)
            }
            val rest = s.proposals.drop(1)
            _state.update { it.copy(proposals = rest, done = rest.isEmpty()) }
        }
    }

    fun answerInspection(create: Boolean) {
        val s = _state.value
        viewModelScope.launch {
            if (create) {
                inspections.createAfter(s.vehicle!!.id, s.date)
                messages.show(R.string.reminder_added)
            }
            _state.update { it.copy(offerInspection = false, done = true) }
        }
    }
}
