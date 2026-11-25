package it.davide.mygarage.dev

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.ComponentDraft
import it.davide.mygarage.core.data.EventDraft
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.InspectionService
import it.davide.mygarage.core.data.ItemDraft
import it.davide.mygarage.core.data.OdometerRepository
import it.davide.mygarage.core.data.RefuelRepository
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Refuel
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.domain.RefuelMath
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelType
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.model.VehicleType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** Strumenti di prova, presenti solo nella build debug. */
object DevTools {
    /** Voci del menu sviluppatore, in fondo alle Impostazioni. */
    @Composable
    fun Section() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        Column(Modifier.padding(horizontal = 16.dp)) {
            ListRow("Carica dati di prova", onClick = { scope.launch { loadSample(context) } })
            ListRow("Carica 500 interventi", onClick = { scope.launch { loadBulk(context) } })
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun vehicles(): VehicleRepository
        fun events(): EventRepository
        fun odometer(): OdometerRepository
        fun catalog(): CatalogRepository
        fun reminders(): ReminderRepository
        fun refuels(): RefuelRepository
        fun inspections(): InspectionService
    }

    private fun deps(context: Context) = EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java)

    private suspend fun loadSample(context: Context) {
        val d = deps(context)
        val today = LocalDate.now()
        suspend fun type(key: String) = d.catalog().byKey(key)!!.id
        suspend fun vehicle(
            name: String, type: VehicleType, brand: String, model: String, art: String, body: String, fuel: FuelType,
            registered: LocalDate?,
        ): Long {
            val now = Instant.now()
            return d.vehicles().save(
                Vehicle(
                    name = name, type = type, brand = brand, model = model, illustrationId = art, bodyColor = body,
                    labelColor = d.vehicles().nextLabelColor(), fuelType = fuel, firstRegistrationDate = registered,
                    createdAt = now, updatedAt = now,
                ),
                null,
            )
        }
        val moto = vehicle(
            "Ténéré", VehicleType.MOTO, "Yamaha", "Ténéré 700", "MOTO_ENDURO", "#1F4E9A", FuelType.BENZINA,
            today.minusYears(3).minusMonths(5),
        )
        val auto = vehicle(
            "Familiare", VehicleType.AUTO, "Skoda", "Octavia", "AUTO_STATION", "#B8BCC0", FuelType.GPL_BENZINA,
            today.minusYears(6),
        )
        val scooter = vehicle(
            "Vespino", VehicleType.SCOOTER, "Piaggio", "Vespa Primavera 125", "SCOOTER_CLASSICO", "#E9B824",
            FuelType.BENZINA, null,
        )
        suspend fun event(
            v: Long, monthsAgo: Long, km: Int?, total: Long?, vararg items: ItemDraft, title: String? = null,
            shop: String? = null, notes: String? = null,
        ) = d.events().save(
            EventDraft(
                vehicleId = v, date = today.minusMonths(monthsAgo).withDayOfMonth(12), km = km, totalCostCents = total,
                title = title, execution = if (shop == null) Execution.FAI_DA_TE else Execution.OFFICINA,
                workshopName = shop, notes = notes, items = items.toList(),
            ),
        ).eventId

        val rear = type("rear_tyre_replacement")
        val oil = type("engine_oil_change")
        val filter = type("oil_filter")
        event(moto, 36, 1000, 15000, ItemDraft(typeId = type("general_service")), title = "Tagliando dei 1.000", shop = "Moto Center Rossi")
        event(moto, 26, 9800, 21000, ItemDraft(typeId = rear, partBrand = "Pirelli", partModel = "Scorpion Rally", partSpec = "150/70 R18"), shop = "Gomme Verdi")
        event(
            moto, 20, 14200, 24500, ItemDraft(typeId = oil, costCents = 6500, partBrand = "Motul", partModel = "7100", partSpec = "10W-40", quantity = 2600, quantityUnit = "l"),
            ItemDraft(typeId = filter, costCents = 1200), ItemDraft(typeId = type("air_filter")), ItemDraft(typeId = type("spark_plugs")),
            title = "Tagliando 14.000", shop = "Moto Center Rossi", notes = "Controllare il gioco catena al prossimo giro.",
        )
        event(moto, 14, 19600, 19800, ItemDraft(typeId = rear, partBrand = "Michelin", partModel = "Anakee Adventure", partSpec = "150/70 R18"), shop = "Gomme Verdi")
        event(moto, 9, 24100, 22000, ItemDraft(typeId = type("chain_sprocket_kit"), partBrand = "DID", partModel = "525 VX3"))
        event(moto, 5, 29300, 21500, ItemDraft(typeId = rear, partBrand = "Metzeler", partModel = "Karoo 4", partSpec = "150/70 R18"), shop = "Gomme Verdi")
        event(moto, 3, 33100, 9800, ItemDraft(typeId = oil, costCents = 7000, partBrand = "Motul", partModel = "7100", partSpec = "10W-40"), ItemDraft(typeId = filter, costCents = 1300))
        event(moto, 1, 37400, null, ItemDraft(typeId = type("front_brake_pads"), costCents = 5400, partBrand = "Brembo"))

        val change = type("seasonal_tyre_change")
        event(auto, 30, 60100, 48000, ItemDraft(typeId = type("tyre_set_replacement"), partBrand = "Michelin", partModel = "Primacy 4", partSpec = "205/55 R16", component = ComponentDraft(Season.ESTIVO, "DOT 1124")), shop = "Gomme Verdi")
        event(auto, 24, 66800, 52000, ItemDraft(typeId = change, partBrand = "Nokian", partModel = "WR D4", component = ComponentDraft(Season.INVERNALE)), shop = "Gomme Verdi")
        event(auto, 8, 84000, 32000, ItemDraft(typeId = type("general_service")), ItemDraft(typeId = type("cabin_filter")), title = "Tagliando 84.000", shop = "Autofficina Bianchi")
        event(auto, 6, null, 41250, ItemDraft(typeId = type("insurance_renewal")))
        event(scooter, 7, 11800, 8000, ItemDraft(typeId = type("drive_belt"), partBrand = "Malossi"), ItemDraft(typeId = type("variator_rollers")))

        d.odometer().saveManual(moto, 0, today.minusDays(18), 38200, null)
        d.odometer().saveManual(auto, 0, today.minusDays(3), 92350, "Letti al distributore")
        d.odometer().saveManual(scooter, 0, today.minusDays(40), 13100, null)

        suspend fun reminder(
            v: Long, template: ReminderTemplate, title: String, kind: ReminderKind, due: LocalDate?, km: Int?,
            months: Int?, everyKm: Int?, base: RecurrenceBase, key: String?,
        ) = d.reminders().save(
            Reminder(
                vehicleId = v, template = template, title = title, interventionTypeId = key?.let { type(it) }, kind = kind,
                dueDate = due, dueKm = km, intervalMonths = months, intervalKm = everyKm, recurrenceBase = base,
                notifyOffsets = "30,7,0", createdAt = Instant.now(), updatedAt = Instant.now(),
            ),
        )
        reminder(moto, ReminderTemplate.ASSICURAZIONE, "Assicurazione", ReminderKind.DATA, today.plusDays(7), null, 12, null, RecurrenceBase.DA_SCADENZA, "insurance_renewal")
        reminder(moto, ReminderTemplate.PERSONALIZZATA, "Cambio olio", ReminderKind.KM, null, 39000, null, 6000, RecurrenceBase.DA_COMPLETAMENTO, "engine_oil_change")
        reminder(moto, ReminderTemplate.PERSONALIZZATA, "Gioco valvole", ReminderKind.KM, null, 40000, null, 40000, RecurrenceBase.DA_COMPLETAMENTO, "valve_clearance_check")
        reminder(auto, ReminderTemplate.BOLLO, "Bollo", ReminderKind.DATA, today.minusDays(3), null, 12, null, RecurrenceBase.DA_SCADENZA, "road_tax")
        reminder(auto, ReminderTemplate.TAGLIANDO, "Tagliando", ReminderKind.DATA_O_KM, today.plusMonths(4), 99000, 12, 15000, RecurrenceBase.DA_COMPLETAMENTO, "general_service")
        d.inspections().ensure(moto)
        d.inspections().createAfter(auto, today.minusMonths(20))

        suspend fun refuel(v: Long, daysAgo: Long, km: Int, litres: Long, price: Long, fuel: Fuel, full: Boolean = true) =
            d.refuels().save(
                Refuel(
                    vehicleId = v, date = today.minusDays(daysAgo), fuel = fuel, quantityMilli = litres, unit = FuelUnit.L,
                    unitPriceMilli = price, totalCents = RefuelMath.total(litres, price), isFull = full, station = "Q8 Tangenziale",
                ),
                km,
            )
        var km = 33200
        listOf(95L, 80L, 66L, 51L, 37L, 24L).forEachIndexed { i, days ->
            refuel(moto, days, km, 13_500L + i * 300, 1_799L + i * 12, Fuel.BENZINA, full = i != 3)
            km += 290 + i * 8 + if (i == 2) 40 else 0
        }
        km = 84500
        listOf(230L, 200L, 170L, 140L, 110L, 80L, 50L, 20L).forEachIndexed { i, days ->
            refuel(auto, days, km, 42_000L + (i % 3) * 900, 719L + i * 4, Fuel.GPL)
            km += 480 + (i % 4) * 15
        }
    }

    /** 500 interventi su un mezzo a parte, per provare la fluidità delle liste. */
    private suspend fun loadBulk(context: Context) {
        val d = deps(context)
        val now = Instant.now()
        val id = d.vehicles().save(
            Vehicle(
                name = "Prova 500", type = VehicleType.AUTO, illustrationId = "AUTO_SUV", bodyColor = "#E36414",
                labelColor = d.vehicles().nextLabelColor(), createdAt = now, updatedAt = now,
            ),
            null,
        )
        val keys = listOf("engine_oil_change", "oil_filter", "wheel_balancing", "washing", "spark_plugs", "wiper_blades")
            .map { d.catalog().byKey(it)!!.id }
        val start = LocalDate.now().minusDays(500L * 9)
        repeat(500) { i ->
            d.events().save(
                EventDraft(
                    vehicleId = id, date = start.plusDays(i * 9L), km = 1000 + i * 320, totalCostCents = 2000L + i * 37,
                    workshopName = "Officina ${i % 7}", execution = Execution.OFFICINA,
                    items = listOf(ItemDraft(typeId = keys[i % keys.size]), ItemDraft(typeId = keys[(i + 1) % keys.size])),
                ),
            )
        }
    }
}
