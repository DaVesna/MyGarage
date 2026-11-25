package it.davide.mygarage.core.navigation

import kotlinx.serialization.Serializable

// Le date viaggiano come testo ISO, gli enum come nome.

@Serializable data object OnboardingRoute

@Serializable data object GarageRoute

@Serializable data object CalendarRoute

@Serializable data object StatsRoute

@Serializable data object SettingsRoute

@Serializable data class VehicleRoute(val id: Long, val tab: Int = 0, val openKmDialog: Boolean = false)

@Serializable data class VehicleFormRoute(val id: Long = 0)

@Serializable data class ReadingsRoute(val vehicleId: Long)

@Serializable
data class EventFormRoute(
    val vehicleId: Long,
    val eventId: Long = 0,
    val reminderId: Long = 0,
    val date: String? = null,
)

@Serializable data class EventRoute(val id: Long)

@Serializable data class AttachmentRoute(val id: Long)

@Serializable
data class ReminderFormRoute(
    val vehicleId: Long = 0,
    val reminderId: Long = 0,
    val date: String? = null,
    val template: String? = null,
)

@Serializable data class ReminderRoute(val id: Long, val complete: Boolean = false)

@Serializable data class RefuelFormRoute(val vehicleId: Long, val refuelId: Long = 0, val date: String? = null)

@Serializable
data class ComponentFormRoute(
    val vehicleId: Long,
    val componentId: Long = 0,
    val kind: String? = null,
    val slot: String? = null,
)

@Serializable data class ComponentCompareRoute(val vehicleId: Long, val kind: String, val slot: String)

@Serializable data object ReliabilityRoute

@Serializable data object CustomTypesRoute

@Serializable data object BackupRoute

@Serializable data object LicensesRoute

@Serializable data object DevRoute
