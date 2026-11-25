package it.davide.mygarage.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.database.ComponentWithPeriods
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.VehicleComponent
import it.davide.mygarage.core.domain.ComponentMath
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.ComponentStatus
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.ReadingSource
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.model.VehicleType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

private fun d(text: String) = LocalDate.parse(text)

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var env: TestEnv

    @Before
    fun setUp() {
        env = TestEnv()
    }

    @After
    fun tearDown() = env.close()

    // --- Mezzi, km e catalogo ---

    @Test
    fun `i km attuali generano la prima lettura e i colori si assegnano in ordine`() = runTest {
        val a = env.vehicle(km = 38200)
        val b = env.vehicle(km = null)
        assertThat(env.odometer.last(a)!!.source).isEqualTo(ReadingSource.CREAZIONE)
        assertThat(env.odometer.last(a)!!.km).isEqualTo(38200)
        assertThat(env.odometer.last(b)).isNull()
        assertThat(env.vehicles.all().map { it.labelColor }).containsExactly("#1E88E5", "#E53935").inOrder()
        env.vehicles.delete(a)
        assertThat(env.vehicles.nextLabelColor()).isEqualTo("#1E88E5")
    }

    @Test
    fun `il catalogo si carica una volta sola e i personalizzati si ritrovano`() = runTest {
        env.catalog.ensureSeeded()
        CatalogRepository(env.context, env.db.interventionTypeDao()).ensureSeeded()
        assertThat(env.catalog.types.first()).hasSize(175)
        val custom = env.catalog.addCustom(" Pulizia borse ", Category.CURA)
        assertThat(env.catalog.types.first().single { it.isCustom }.name).isEqualTo("Pulizia borse")
        assertThat(env.catalog.deleteIfUnused(custom.id)).isTrue()
        assertThat(env.catalog.types.first()).hasSize(175)
    }

    @Test
    fun `un tipo usato non si elimina e conta gli usi`() = runTest {
        val v = env.vehicle()
        val custom = env.catalog.addCustom("Test", Category.CURA)
        val e = env.event(v, "2026-01-01", 100, ItemDraft(typeId = custom.id))
        assertThat(env.catalog.get(custom.id)!!.useCount).isEqualTo(1)
        assertThat(env.catalog.get(custom.id)!!.lastUsedAt).isNotNull()
        assertThat(env.catalog.deleteIfUnused(custom.id)).isFalse()
        env.events.delete(e)
        assertThat(env.catalog.get(custom.id)!!.useCount).isEqualTo(0)
        assertThat(env.catalog.deleteIfUnused(custom.id)).isTrue()
    }

    @Test
    fun `l'evento aggiorna la timeline dei km`() = runTest {
        val v = env.vehicle(km = null)
        val oil = env.typeId("engine_oil_change")
        val e = env.event(v, "2026-01-01", 12000, ItemDraft(typeId = oil))
        assertThat(env.odometer.list(v).single().km).isEqualTo(12000)
        val item = env.events.get(e)!!.items.single()
        env.event(v, "2026-01-05", 12100, ItemDraft(id = item.id, typeId = oil), id = e)
        val r = env.odometer.list(v).single()
        assertThat(r.km to r.date).isEqualTo(12100 to d("2026-01-05"))
        // Senza km la lettura sparisce.
        env.event(v, "2026-01-05", null, ItemDraft(id = item.id, typeId = oil), id = e)
        assertThat(env.odometer.list(v)).isEmpty()
        env.event(v, "2026-01-05", 12100, ItemDraft(id = item.id, typeId = oil), id = e)
        env.events.delete(e)
        assertThat(env.odometer.list(v)).isEmpty()
    }

    @Test
    fun `eliminare un mezzo cancella tutto, file compresi`() = runTest {
        val v = env.vehicle(VehicleType.AUTO)
        val file = env.storage.file("prova.jpg").apply { writeText("x") }
        env.events.save(
            EventDraft(
                vehicleId = v, date = d("2026-01-01"), km = 100,
                items = listOf(ItemDraft(typeId = env.typeId("tyre_set_replacement"))),
                newAttachments = listOf(StoredFile("prova.jpg", "foto.jpg", "image/jpeg", 1)),
            ),
        )
        env.reminders.save(reminder(v))
        env.refuels.save(refuel(v), 200)
        env.vehicles.delete(v)
        assertThat(file.exists()).isFalse()
        assertThat(env.db.eventDao().allItems()).isEmpty()
        assertThat(env.db.componentDao().allPeriods()).isEmpty()
        assertThat(env.db.reminderDao().all()).isEmpty()
        assertThat(env.db.refuelDao().all()).isEmpty()
        assertThat(env.db.odometerDao().all()).isEmpty()
    }

    @Test
    fun `gli allegati tolti perdono anche il file`() = runTest {
        val v = env.vehicle()
        val file = env.storage.file("a.pdf").apply { writeText("x") }
        val oil = env.typeId("engine_oil_change")
        val draft = EventDraft(
            vehicleId = v, date = d("2026-01-01"), km = 100, items = listOf(ItemDraft(typeId = oil)),
            newAttachments = listOf(StoredFile("a.pdf", "Fattura.pdf", "application/pdf", 1)),
        )
        val id = env.events.save(draft).eventId
        val saved = env.events.get(id)!!
        env.events.save(
            draft.copy(
                id = id, newAttachments = emptyList(),
                items = listOf(ItemDraft(id = saved.items.single().id, typeId = oil)),
                removedAttachmentIds = setOf(saved.attachments.single().id),
            ),
        )
        assertThat(env.events.get(id)!!.attachments).isEmpty()
        assertThat(file.exists()).isFalse()
    }

    @Test
    fun `il rifornimento crea e toglie la sua lettura`() = runTest {
        val v = env.vehicle(km = null)
        val id = env.refuels.save(refuel(v), 500)
        assertThat(env.odometer.last(v)!!.source).isEqualTo(ReadingSource.RIFORNIMENTO)
        env.refuels.save(env.refuels.get(id)!!.refuel, 600)
        assertThat(env.odometer.list(v).map { it.km }).containsExactly(600)
        env.refuels.delete(id)
        assertThat(env.odometer.list(v)).isEmpty()
    }

    // --- Componenti ---

    private suspend fun slot(v: Long, slot: ComponentSlot, kind: ComponentKind = ComponentKind.PNEUMATICO) =
        env.components.inSlot(v, kind, slot)

    private fun km(c: ComponentWithPeriods, last: Int) = ComponentMath.usage(c.periods, last, d("2026-11-25")).km

    @Test
    fun `due sostituzioni della gomma posteriore danno la durata della prima`() = runTest {
        val v = env.vehicle(VehicleType.MOTO)
        val t = env.typeId("rear_tyre_replacement")
        env.event(v, "2024-03-01", 10000, ItemDraft(typeId = t, partBrand = "Michelin", partModel = "Anakee"))
        env.event(v, "2025-05-01", 18500, ItemDraft(typeId = t, partBrand = "Pirelli", partModel = "Scorpion"))
        val (old, new) = slot(v, ComponentSlot.POSTERIORE).sortedBy { it.component.id }
        assertThat(old.component.status).isEqualTo(ComponentStatus.DISMESSO)
        assertThat(km(old, 20000)).isEqualTo(8500)
        assertThat(new.component.status).isEqualTo(ComponentStatus.MONTATO)
        assertThat(km(new, 20000)).isEqualTo(1500)
        assertThat(slot(v, ComponentSlot.ANTERIORE)).isEmpty()
    }

    @Test
    fun `due cambi stagionali sommano i periodi del set estivo`() = runTest {
        val v = env.vehicle(VehicleType.AUTO)
        val set = env.typeId("tyre_set_replacement")
        val change = env.typeId("seasonal_tyre_change")
        env.event(v, "2024-04-15", 10000, ItemDraft(typeId = set, partBrand = "Estive", component = ComponentDraft(Season.ESTIVO)))
        env.event(v, "2024-11-15", 18000, ItemDraft(typeId = change, partBrand = "Invernali", component = ComponentDraft(Season.INVERNALE)))
        val summer = slot(v, ComponentSlot.TRENO).single { it.component.season == Season.ESTIVO }
        assertThat(summer.component.status).isEqualTo(ComponentStatus.IN_DEPOSITO)
        env.event(
            v, "2025-04-15", 24000,
            ItemDraft(typeId = change, component = ComponentDraft(mountExistingId = summer.component.id)),
        )
        val sets = slot(v, ComponentSlot.TRENO).associateBy { it.component.season }
        assertThat(sets).hasSize(2)
        assertThat(sets[Season.ESTIVO]!!.component.status).isEqualTo(ComponentStatus.MONTATO)
        assertThat(sets[Season.ESTIVO]!!.periods).hasSize(2)
        assertThat(km(sets[Season.ESTIVO]!!, 30000)).isEqualTo(8000 + 6000)
        assertThat(sets[Season.INVERNALE]!!.component.status).isEqualTo(ComponentStatus.IN_DEPOSITO)
        assertThat(km(sets[Season.INVERNALE]!!, 30000)).isEqualTo(6000)
    }

    @Test
    fun `il treno vecchio può andare in deposito`() = runTest {
        val v = env.vehicle(VehicleType.AUTO)
        val set = env.typeId("tyre_set_replacement")
        env.event(v, "2024-04-15", 10000, ItemDraft(typeId = set))
        env.event(v, "2025-04-15", 20000, ItemDraft(typeId = set, component = ComponentDraft(oldToStorage = true)))
        assertThat(slot(v, ComponentSlot.TRENO).map { it.component.status })
            .containsExactly(ComponentStatus.IN_DEPOSITO, ComponentStatus.MONTATO)
    }

    @Test
    fun `modificare data e km dell'evento aggiorna i periodi`() = runTest {
        val v = env.vehicle()
        val t = env.typeId("rear_tyre_replacement")
        env.event(v, "2024-03-01", 10000, ItemDraft(typeId = t))
        val e = env.event(v, "2025-05-01", 18500, ItemDraft(typeId = t))
        val item = env.events.get(e)!!.items.single()
        env.event(v, "2025-05-10", 19000, ItemDraft(id = item.id, typeId = t, partBrand = "Pirelli"), id = e)
        val (old, new) = slot(v, ComponentSlot.POSTERIORE).sortedBy { it.component.id }
        assertThat(old.periods.single().endKm to old.periods.single().endDate).isEqualTo(19000 to d("2025-05-10"))
        assertThat(new.periods.single().startKm).isEqualTo(19000)
        assertThat(new.component.brand).isEqualTo("Pirelli")
    }

    @Test
    fun `eliminare l'ultima sostituzione riapre il componente precedente`() = runTest {
        val v = env.vehicle()
        val t = env.typeId("rear_tyre_replacement")
        env.event(v, "2024-03-01", 10000, ItemDraft(typeId = t))
        val e = env.event(v, "2025-05-01", 18500, ItemDraft(typeId = t))
        assertThat(env.events.deleteImpact(e).componentsKept).isFalse()
        env.events.delete(e)
        val only = slot(v, ComponentSlot.POSTERIORE).single()
        assertThat(only.component.status).isEqualTo(ComponentStatus.MONTATO)
        assertThat(only.component.closedByItemId).isNull()
        assertThat(only.periods.single().isOpen).isTrue()
    }

    @Test
    fun `eliminare una sostituzione intermedia lascia i componenti come sono`() = runTest {
        val v = env.vehicle()
        val t = env.typeId("rear_tyre_replacement")
        val first = env.event(v, "2024-03-01", 10000, ItemDraft(typeId = t))
        env.event(v, "2025-05-01", 18500, ItemDraft(typeId = t))
        assertThat(env.events.deleteImpact(first).componentsKept).isTrue()
        env.events.delete(first)
        assertThat(slot(v, ComponentSlot.POSTERIORE).map { it.component.status })
            .containsExactly(ComponentStatus.DISMESSO, ComponentStatus.MONTATO)
    }

    @Test
    fun `annullare un cambio stagionale rimette in deposito il treno`() = runTest {
        val v = env.vehicle(VehicleType.AUTO)
        val change = env.typeId("seasonal_tyre_change")
        env.event(v, "2024-04-15", 10000, ItemDraft(typeId = change, component = ComponentDraft(Season.ESTIVO)))
        env.event(v, "2024-11-15", 18000, ItemDraft(typeId = change, component = ComponentDraft(Season.INVERNALE)))
        val summer = slot(v, ComponentSlot.TRENO).single { it.component.season == Season.ESTIVO }.component.id
        val e = env.event(v, "2025-04-15", 24000, ItemDraft(typeId = change, component = ComponentDraft(mountExistingId = summer)))
        env.events.delete(e)
        val sets = slot(v, ComponentSlot.TRENO).associateBy { it.component.season }
        assertThat(sets[Season.ESTIVO]!!.component.status).isEqualTo(ComponentStatus.IN_DEPOSITO)
        assertThat(sets[Season.ESTIVO]!!.periods).hasSize(1)
        assertThat(sets[Season.INVERNALE]!!.component.status).isEqualTo(ComponentStatus.MONTATO)
    }

    @Test
    fun `una sostituzione registrata a posteriori si inserisce nella storia`() = runTest {
        val v = env.vehicle()
        val t = env.typeId("rear_tyre_replacement")
        env.event(v, "2025-05-01", 18500, ItemDraft(typeId = t, partBrand = "B"))
        env.event(v, "2024-03-01", 10000, ItemDraft(typeId = t, partBrand = "A"))
        val byBrand = slot(v, ComponentSlot.POSTERIORE).associateBy { it.component.brand }
        assertThat(byBrand["B"]!!.component.status).isEqualTo(ComponentStatus.MONTATO)
        assertThat(byBrand["A"]!!.component.status).isEqualTo(ComponentStatus.DISMESSO)
        assertThat(km(byBrand["A"]!!, 20000)).isEqualTo(8500)
        // E una in mezzo chiude la prima e finisce dove inizia l'ultima.
        env.event(v, "2024-09-01", 13000, ItemDraft(typeId = t, partBrand = "C"))
        val again = slot(v, ComponentSlot.POSTERIORE).associateBy { it.component.brand }
        assertThat(km(again["A"]!!, 20000)).isEqualTo(3000)
        assertThat(km(again["C"]!!, 20000)).isEqualTo(5500)
        assertThat(again["C"]!!.component.status).isEqualTo(ComponentStatus.DISMESSO)
        assertThat(km(again["B"]!!, 20000)).isEqualTo(1500)
    }

    @Test
    fun `componente attuale senza km e poi sostituzione`() = runTest {
        val v = env.vehicle()
        env.components.saveCurrent(
            VehicleComponent(
                vehicleId = v, kind = ComponentKind.PNEUMATICO, slot = ComponentSlot.POSTERIORE, brand = "Vecchia",
                status = ComponentStatus.MONTATO,
            ),
            null, null,
        )
        env.event(v, "2026-03-01", 10000, ItemDraft(typeId = env.typeId("rear_tyre_replacement"), partBrand = "Nuova"))
        val list = slot(v, ComponentSlot.POSTERIORE).associateBy { it.component.brand }
        assertThat(list["Vecchia"]!!.component.status).isEqualTo(ComponentStatus.DISMESSO)
        assertThat(km(list["Vecchia"]!!, 12000)).isNull()
        assertThat(km(list["Nuova"]!!, 12000)).isEqualTo(2000)
    }

    // --- Scadenze ---

    private fun reminder(
        v: Long,
        due: String = "2026-12-10",
        base: RecurrenceBase = RecurrenceBase.DA_SCADENZA,
        typeId: Long? = null,
    ) = Reminder(
        vehicleId = v, template = ReminderTemplate.ASSICURAZIONE, title = "Assicurazione", interventionTypeId = typeId,
        kind = ReminderKind.DATA, dueDate = d(due), intervalMonths = 12, recurrenceBase = base, notifyOffsets = "30,7,0",
        createdAt = env.clock.instant(), updatedAt = env.clock.instant(),
    )

    private fun refuel(v: Long) = Refuel(
        vehicleId = v, date = d("2026-01-01"), fuel = Fuel.BENZINA, quantityMilli = 10000, unit = FuelUnit.L,
        unitPriceMilli = 1800, totalCents = 1800,
    )

    @Test
    fun `completare genera l'occorrenza successiva nella stessa serie`() = runTest {
        val v = env.vehicle()
        val id = env.reminders.save(reminder(v))
        env.clock.advance()
        val next = env.reminders.complete(id, d("2026-11-20"), null, null)!!
        assertThat(next.dueDate).isEqualTo(d("2027-12-10"))
        assertThat(next.seriesId).isEqualTo(id)
        val done = env.reminders.get(id)!!
        assertThat(done.status).isEqualTo(ReminderStatus.COMPLETATA)
        assertThat(done.completedDate).isEqualTo(d("2026-11-20"))
        // Completare due volte non crea doppioni.
        assertThat(env.reminders.complete(id, d("2026-11-21"), null, null)).isNull()
        assertThat(env.db.reminderDao().all()).hasSize(2)
    }

    @Test
    fun `eliminare l'evento riapre la scadenza se la successiva è intatta`() = runTest {
        val v = env.vehicle()
        val type = env.typeId("insurance_renewal")
        val id = env.reminders.save(reminder(v, typeId = type))
        env.clock.advance()
        val e = env.event(v, "2026-11-20", null, ItemDraft(typeId = type))
        assertThat(env.reminders.matching(v, setOf(type)).single().id).isEqualTo(id)
        env.reminders.complete(id, d("2026-11-20"), null, e)
        assertThat(env.events.deleteImpact(e).reopensReminders).isTrue()
        env.clock.advance()
        env.events.delete(e)
        val only = env.db.reminderDao().all().single()
        assertThat(only.status).isEqualTo(ReminderStatus.ATTIVA)
        assertThat(only.completedDate).isNull()
    }

    @Test
    fun `se la successiva è stata modificata resta tutto com'è`() = runTest {
        val v = env.vehicle()
        val type = env.typeId("insurance_renewal")
        val id = env.reminders.save(reminder(v, typeId = type))
        val e = env.event(v, "2026-11-20", null, ItemDraft(typeId = type))
        val next = env.reminders.complete(id, d("2026-11-20"), null, e)!!
        // Anche una modifica nello stesso millisecondo va riconosciuta.
        env.reminders.save(next.copy(title = "Assicurazione nuova"))
        assertThat(env.events.deleteImpact(e).remindersKept).isTrue()
        env.events.delete(e)
        assertThat(env.db.reminderDao().all()).hasSize(2)
        assertThat(env.reminders.get(id)!!.status).isEqualTo(ReminderStatus.COMPLETATA)
    }

    @Test
    fun `il rinvio non conta come modifica`() = runTest {
        val v = env.vehicle()
        val id = env.reminders.save(reminder(v))
        val e = env.event(v, "2026-11-20", null, ItemDraft(typeId = env.typeId("insurance_renewal")))
        val next = env.reminders.complete(id, d("2026-11-20"), null, e)!!
        env.reminders.snooze(next.id, d("2026-12-01"))
        assertThat(env.events.deleteImpact(e).reopensReminders).isTrue()
    }
}
