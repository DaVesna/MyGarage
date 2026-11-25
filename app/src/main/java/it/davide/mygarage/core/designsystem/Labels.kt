package it.davide.mygarage.core.designsystem

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import it.davide.mygarage.R
import it.davide.mygarage.core.domain.Urgency
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.model.Fuel
import it.davide.mygarage.core.model.FuelType
import it.davide.mygarage.core.model.FuelUnit
import it.davide.mygarage.core.model.Season
import it.davide.mygarage.core.model.VehicleType

// Nomi e icone dei codici usati nell'app.

@get:StringRes
val VehicleType.label: Int
    get() = when (this) {
        VehicleType.AUTO -> R.string.type_auto
        VehicleType.MOTO -> R.string.type_moto
        VehicleType.SCOOTER -> R.string.type_scooter
        VehicleType.FURGONE -> R.string.type_furgone
    }

@get:DrawableRes
val VehicleType.icon: Int
    get() = when (this) {
        VehicleType.AUTO -> R.drawable.ic_directions_car
        VehicleType.MOTO -> R.drawable.ic_two_wheeler
        VehicleType.SCOOTER -> R.drawable.ic_electric_moped
        VehicleType.FURGONE -> R.drawable.ic_airport_shuttle
    }

@get:StringRes
val FuelType.label: Int
    get() = when (this) {
        FuelType.BENZINA -> R.string.fuel_type_benzina
        FuelType.DIESEL -> R.string.fuel_type_diesel
        FuelType.GPL_BENZINA -> R.string.fuel_type_gpl_benzina
        FuelType.METANO_BENZINA -> R.string.fuel_type_metano_benzina
        FuelType.IBRIDA_BENZINA -> R.string.fuel_type_ibrida_benzina
        FuelType.IBRIDA_DIESEL -> R.string.fuel_type_ibrida_diesel
        FuelType.IBRIDA_PLUGIN -> R.string.fuel_type_ibrida_plugin
        FuelType.ELETTRICA -> R.string.fuel_type_elettrica
        FuelType.ALTRO -> R.string.fuel_type_altro
    }

@get:StringRes
val Fuel.label: Int
    get() = when (this) {
        Fuel.BENZINA -> R.string.fuel_benzina
        Fuel.DIESEL -> R.string.fuel_diesel
        Fuel.GPL -> R.string.fuel_gpl
        Fuel.METANO -> R.string.fuel_metano
        Fuel.ELETTRICO -> R.string.fuel_elettrico
    }

@get:StringRes
val FuelUnit.label: Int
    get() = when (this) {
        FuelUnit.L -> R.string.unit_l
        FuelUnit.KG -> R.string.unit_kg
        FuelUnit.KWH -> R.string.unit_kwh
    }

@get:StringRes
val Category.label: Int
    get() = when (this) {
        Category.MOTORE -> R.string.category_motore
        Category.FILTRI -> R.string.category_filtri
        Category.ALIMENTAZIONE -> R.string.category_alimentazione
        Category.RAFFREDDAMENTO -> R.string.category_raffreddamento
        Category.DISTRIBUZIONE -> R.string.category_distribuzione
        Category.TRASMISSIONE -> R.string.category_trasmissione
        Category.PNEUMATICI -> R.string.category_pneumatici
        Category.FRENI -> R.string.category_freni
        Category.SOSPENSIONI -> R.string.category_sospensioni
        Category.ELETTRICO -> R.string.category_elettrico
        Category.LUCI -> R.string.category_luci
        Category.CLIMA -> R.string.category_clima
        Category.CARROZZERIA -> R.string.category_carrozzeria
        Category.SCARICO -> R.string.category_scarico
        Category.CURA -> R.string.category_cura
        Category.PRATICHE -> R.string.category_pratiche
        Category.ACCESSORI -> R.string.category_accessori
        Category.CONTROLLI -> R.string.category_controlli
    }

@get:DrawableRes
val Category.icon: Int
    get() = when (this) {
        Category.MOTORE -> R.drawable.ic_oil_barrel
        Category.FILTRI -> R.drawable.ic_filter_alt
        Category.ALIMENTAZIONE -> R.drawable.ic_bolt
        Category.RAFFREDDAMENTO -> R.drawable.ic_thermostat
        Category.DISTRIBUZIONE -> R.drawable.ic_timeline
        Category.TRASMISSIONE -> R.drawable.ic_link
        Category.PNEUMATICI -> R.drawable.ic_tire_repair
        Category.FRENI -> R.drawable.ic_trip_origin
        Category.SOSPENSIONI -> R.drawable.ic_height
        Category.ELETTRICO -> R.drawable.ic_battery_charging_full
        Category.LUCI -> R.drawable.ic_lightbulb
        Category.CLIMA -> R.drawable.ic_ac_unit
        Category.CARROZZERIA -> R.drawable.ic_format_paint
        Category.SCARICO -> R.drawable.ic_air
        Category.CURA -> R.drawable.ic_cleaning_services
        Category.PRATICHE -> R.drawable.ic_description
        Category.ACCESSORI -> R.drawable.ic_extension
        Category.CONTROLLI -> R.drawable.ic_fact_check
    }

@get:StringRes
val Execution.label: Int
    get() = when (this) {
        Execution.OFFICINA -> R.string.execution_officina
        Execution.FAI_DA_TE -> R.string.execution_fai_da_te
    }

@get:StringRes
val ComponentKind.label: Int
    get() = when (this) {
        ComponentKind.PNEUMATICO -> R.string.kind_pneumatico
        ComponentKind.PASTIGLIE -> R.string.kind_pastiglie
        ComponentKind.DISCHI -> R.string.kind_dischi
        ComponentKind.AMMORTIZZATORI -> R.string.kind_ammortizzatori
        ComponentKind.BATTERIA -> R.string.kind_batteria
        ComponentKind.FRIZIONE -> R.string.kind_frizione
        ComponentKind.CINGHIA_DISTRIBUZIONE -> R.string.kind_cinghia_distribuzione
        ComponentKind.CINGHIA_SERVIZI -> R.string.kind_cinghia_servizi
        ComponentKind.CATENA -> R.string.kind_catena
        ComponentKind.CINGHIA_TRASMISSIONE -> R.string.kind_cinghia_trasmissione
    }

@get:DrawableRes
val ComponentKind.icon: Int
    get() = when (this) {
        ComponentKind.PNEUMATICO -> Category.PNEUMATICI.icon
        ComponentKind.PASTIGLIE, ComponentKind.DISCHI -> Category.FRENI.icon
        ComponentKind.AMMORTIZZATORI -> Category.SOSPENSIONI.icon
        ComponentKind.BATTERIA -> Category.ELETTRICO.icon
        ComponentKind.FRIZIONE, ComponentKind.CATENA, ComponentKind.CINGHIA_TRASMISSIONE -> Category.TRASMISSIONE.icon
        ComponentKind.CINGHIA_DISTRIBUZIONE, ComponentKind.CINGHIA_SERVIZI -> Category.DISTRIBUZIONE.icon
    }

@get:StringRes
val Season.label: Int
    get() = when (this) {
        Season.ESTIVO -> R.string.season_estivo
        Season.INVERNALE -> R.string.season_invernale
        Season.QUATTRO_STAGIONI -> R.string.season_quattro_stagioni
    }

/** "Pneumatico, posteriore", "Treno di pneumatici", "Batteria". */
@Composable
fun slotLabel(kind: ComponentKind, slot: ComponentSlot): String = when (slot) {
    ComponentSlot.TRENO, ComponentSlot.CAMBIO_STAGIONALE -> stringResource(R.string.slot_treno)
    ComponentSlot.UNICO -> stringResource(kind.label)
    ComponentSlot.ANTERIORE -> stringResource(
        R.string.kind_with_slot, stringResource(kind.label), stringResource(R.string.slot_anteriore).lowercase(),
    )
    ComponentSlot.POSTERIORE -> stringResource(
        R.string.kind_with_slot, stringResource(kind.label), stringResource(R.string.slot_posteriore).lowercase(),
    )
}

@Composable
fun urgencyColor(urgency: Urgency): Color = when (urgency) {
    Urgency.SCADUTA -> LocalStatusColors.current.overdue
    Urgency.IN_SCADENZA, Urgency.VICINA -> LocalStatusColors.current.soon
    Urgency.OK -> LocalStatusColors.current.ok
}

@get:DrawableRes
val Urgency.icon: Int
    get() = when (this) {
        Urgency.SCADUTA -> R.drawable.ic_error
        Urgency.IN_SCADENZA -> R.drawable.ic_schedule
        Urgency.VICINA -> R.drawable.ic_speed
        Urgency.OK -> R.drawable.ic_check_circle
    }

/** Colori della carrozzeria della SPEC §14, con il nome letto da TalkBack. */
val BodyColors: List<Pair<String, Int>> = listOf(
    "#F2F2F2" to R.string.color_bianco,
    "#1F1F1F" to R.string.color_nero,
    "#4A4F55" to R.string.color_grafite,
    "#B8BCC0" to R.string.color_argento,
    "#1F4E9A" to R.string.color_blu,
    "#4FA3D9" to R.string.color_azzurro,
    "#B3202A" to R.string.color_rosso,
    "#2E6B3F" to R.string.color_verde,
    "#5B6340" to R.string.color_verde_militare,
    "#E9B824" to R.string.color_giallo,
    "#E36414" to R.string.color_arancione,
    "#C9B48A" to R.string.color_sabbia,
)
