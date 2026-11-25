package it.davide.mygarage.core.model

// I nomi degli enum di questo file finiscono in database e CSV: non rinominarli.

enum class VehicleType(val letter: Char) {
    AUTO('A'),
    MOTO('M'),
    SCOOTER('S'),
    FURGONE('F'),
    ;

    val isCarLike: Boolean get() = this == AUTO || this == FURGONE
}

enum class FuelType {
    BENZINA, DIESEL, GPL_BENZINA, METANO_BENZINA, IBRIDA_BENZINA, IBRIDA_DIESEL, IBRIDA_PLUGIN, ELETTRICA, ALTRO,
}

enum class ReadingSource { MANUALE, INTERVENTO, RIFORNIMENTO, CREAZIONE }

enum class Category {
    MOTORE, FILTRI, ALIMENTAZIONE, RAFFREDDAMENTO, DISTRIBUZIONE, TRASMISSIONE, PNEUMATICI, FRENI, SOSPENSIONI,
    ELETTRICO, LUCI, CLIMA, CARROZZERIA, SCARICO, CURA, PRATICHE, ACCESSORI, CONTROLLI,
}

enum class Execution { OFFICINA, FAI_DA_TE }

enum class ComponentKind {
    PNEUMATICO, PASTIGLIE, DISCHI, AMMORTIZZATORI, BATTERIA, FRIZIONE,
    CINGHIA_DISTRIBUZIONE, CINGHIA_SERVIZI, CATENA, CINGHIA_TRASMISSIONE,
}

enum class ComponentSlot { ANTERIORE, POSTERIORE, TRENO, UNICO, CAMBIO_STAGIONALE }

enum class Season { ESTIVO, INVERNALE, QUATTRO_STAGIONI }

enum class ComponentStatus { MONTATO, IN_DEPOSITO, DISMESSO }

enum class ReminderTemplate { ASSICURAZIONE, BOLLO, REVISIONE, TAGLIANDO, PERSONALIZZATA }

enum class ReminderKind {
    DATA, KM, DATA_O_KM;

    val hasDate: Boolean get() = this != KM
    val hasKm: Boolean get() = this != DATA
}

enum class RecurrenceBase { NESSUNA, DA_SCADENZA, DA_COMPLETAMENTO }

enum class ReminderStatus { ATTIVA, COMPLETATA, ANNULLATA }

enum class FuelUnit { L, KG, KWH }

enum class Fuel(val unit: FuelUnit) {
    BENZINA(FuelUnit.L),
    DIESEL(FuelUnit.L),
    GPL(FuelUnit.L),
    METANO(FuelUnit.KG),
    ELETTRICO(FuelUnit.KWH),
}

enum class ThemeMode { SISTEMA, CHIARO, SCURO }

enum class AppStyle { SOBRIO, SPORTIVO }

enum class ConsumptionUnit { KM_L, L_100KM }

/** Carburanti proposti nel rifornimento in base all'alimentazione; il primo è quello predefinito. */
fun FuelType?.compatibleFuels(): List<Fuel> = when (this) {
    FuelType.BENZINA, FuelType.IBRIDA_BENZINA -> listOf(Fuel.BENZINA)
    FuelType.DIESEL, FuelType.IBRIDA_DIESEL -> listOf(Fuel.DIESEL)
    FuelType.GPL_BENZINA -> listOf(Fuel.GPL, Fuel.BENZINA)
    FuelType.METANO_BENZINA -> listOf(Fuel.METANO, Fuel.BENZINA)
    FuelType.IBRIDA_PLUGIN -> listOf(Fuel.BENZINA, Fuel.ELETTRICO)
    FuelType.ELETTRICA -> listOf(Fuel.ELETTRICO)
    FuelType.ALTRO, null -> Fuel.entries
}

val FuelType?.isBifuel: Boolean get() = this != null && compatibleFuels().size == 2
