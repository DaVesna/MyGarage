package it.davide.mygarage.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.R
import it.davide.mygarage.core.common.today
import it.davide.mygarage.core.database.Reminder
import it.davide.mygarage.core.domain.ReminderRules
import it.davide.mygarage.core.domain.catalog.CatalogKeys
import it.davide.mygarage.core.model.RecurrenceBase
import it.davide.mygarage.core.model.ReminderKind
import it.davide.mygarage.core.model.ReminderTemplate
import it.davide.mygarage.core.settings.SettingsRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Scadenza della revisione: creazione automatica dall'immatricolazione o dall'ultima revisione. */
@Singleton
class InspectionService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vehicles: VehicleRepository,
    private val events: EventRepository,
    private val reminders: ReminderRepository,
    private val catalog: CatalogRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    suspend fun hasActive(vehicleId: Long): Boolean =
        reminders.active(vehicleId).any { it.template == ReminderTemplate.REVISIONE }

    /**
     * Da chiamare dopo aver salvato un mezzo. Crea la prossima revisione se può calcolarla;
     * restituisce AskLast se serve chiedere quando è stata fatta l'ultima.
     */
    suspend fun ensure(vehicleId: Long): ReminderRules.InspectionPlan {
        val vehicle = vehicles.get(vehicleId) ?: return ReminderRules.InspectionPlan.Nothing
        if (hasActive(vehicleId)) return ReminderRules.InspectionPlan.Nothing
        val typeId = catalog.byKey(CatalogKeys.INSPECTION)?.id
        val lastDone = typeId?.let { events.lastDateOfType(vehicleId, it) }
        val plan = ReminderRules.planInspection(vehicle.firstRegistrationDate, lastDone, clock.today())
        if (plan is ReminderRules.InspectionPlan.Create) create(vehicleId, plan.dueDate)
        return plan
    }

    suspend fun createAfter(vehicleId: Long, lastInspection: LocalDate) =
        create(vehicleId, ReminderRules.nextInspection(lastInspection))

    /** [dueDate] null quando non si sa nulla: la scadenza resta da completare a mano. */
    suspend fun create(vehicleId: Long, dueDate: LocalDate?) {
        val s = settings.current()
        val now = clock.nowMillis()
        reminders.save(
            Reminder(
                vehicleId = vehicleId,
                template = ReminderTemplate.REVISIONE,
                title = context.getString(R.string.template_revisione),
                interventionTypeId = catalog.byKey(CatalogKeys.INSPECTION)?.id,
                kind = ReminderKind.DATA,
                dueDate = dueDate,
                intervalMonths = ReminderRules.INSPECTION_NEXT_MONTHS,
                recurrenceBase = RecurrenceBase.DA_COMPLETAMENTO,
                notifyOffsets = s.defaultOffsets.joinToString(","),
                repeatAfterDue = s.repeatAfterDue,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }
}
