package it.davide.mygarage.core.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.core.common.ApplicationScope
import it.davide.mygarage.core.data.ReminderRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.NotificationLog
import it.davide.mygarage.core.database.NotificationLogDao
import it.davide.mygarage.core.database.OdometerDao
import it.davide.mygarage.core.domain.NotificationPlanner
import it.davide.mygarage.core.model.ReminderStatus
import it.davide.mygarage.core.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "MyGarageNotifiche"

/** Programma l'allarme giornaliero e il worker che fa da rete di sicurezza. */
@Singleton
class DailyScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    @SuppressLint("MissingPermission") // USE_EXACT_ALARM è nel manifest e il permesso si verifica qui sotto.
    suspend fun schedule() {
        val time = settings.current().notificationTime
        val next = nextRun(LocalDateTime.now(clock), time).atZone(clock.zone)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = pendingIntent(context)
        val at = next.toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
        Log.i(TAG, "Prossimo controllo: $next")
        ensureWorker(next)
    }

    private fun ensureWorker(nextAlarm: ZonedDateTime) {
        // Parte un'ora dopo l'allarme: se l'allarme ha funzionato, il registro gli impedisce di ripetere.
        val delay = Duration.between(ZonedDateTime.now(clock), nextAlarm.plusHours(1))
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "controllo-giornaliero",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SafetyWorker>(Duration.ofHours(24)).setInitialDelay(delay).build(),
        )
    }

    companion object {
        fun nextRun(now: LocalDateTime, time: LocalTime): LocalDateTime {
            val today = now.toLocalDate().atTime(time)
            return if (today > now) today else today.plusDays(1)
        }

        fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Calcola cosa notificare, lo mostra e lo scrive nel registro. Le esecuzioni non si sovrappongono mai. */
@Singleton
class DailyCheck @Inject constructor(
    private val vehicles: VehicleRepository,
    private val reminders: ReminderRepository,
    private val odometer: OdometerDao,
    private val log: NotificationLogDao,
    private val settings: SettingsRepository,
    private val notifier: Notifier,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    suspend fun run() = mutex.withLock {
        val s = settings.current()
        val now = LocalDateTime.now(clock)
        // Prima dell'orario scelto non si disturba; senza permesso non si segna nulla come inviato.
        if (now.toLocalTime() < s.notificationTime || !notifier.canNotify()) return@withLock
        val today = now.toLocalDate()
        val plan = NotificationPlanner.plan(
            today = today,
            reminders = reminders.activeOfActiveVehicles(),
            vehicles = vehicles.all(),
            readings = odometer.all().groupBy { it.vehicleId },
            log = log.all(),
            askKmEnabled = s.askKmEnabled,
            askKmDays = s.askKmDays,
            zone = clock.zone,
        )
        val rows = plan.reminders.flatMap { p -> p.keys.map { NotificationLog(0, p.reminder.id, null, it, today) } } +
            plan.kmRequests.map { NotificationLog(0, null, it.vehicle.id, it.key, today) }
        // Il registro si scrive prima di mostrare: meglio un avviso perso che lo stesso avviso due volte.
        if (rows.isNotEmpty()) log.insertAll(rows)
        log.deleteOlderThan(today.minusDays(LOG_DAYS))
        notifier.show(plan, today)
        Log.i(TAG, "Controllo $today: ${plan.reminders.size} scadenze, ${plan.kmRequests.size} richieste km")
    }

    private companion object {
        const val LOG_DAYS = 800L
    }
}

/** Riprogramma a ogni modifica di scadenze o impostazioni, finché il processo è vivo. */
@Singleton
class NotificationStarter @Inject constructor(
    private val scheduler: DailyScheduler,
    private val reminders: ReminderRepository,
    private val settings: SettingsRepository,
    private val notifier: Notifier,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        notifier.createChannels()
        val active = reminders.observeAll().map { list ->
            list.filter { it.status == ReminderStatus.ATTIVA }.map { it.id to it.dueDate }
        }
        val time = settings.settings.map { it.notificationTime }
        combine(active, time) { a, t -> a to t }
            .distinctUntilChanged()
            .onEach { (a, _) ->
                notifier.cancelInactive(a.map { it.first }.toSet())
                scheduler.schedule()
            }
            .launchIn(scope)
    }
}

/** Esegue un blocco sospeso dentro un BroadcastReceiver. */
private fun BroadcastReceiver.async(scope: CoroutineScope, block: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            block()
        } catch (e: Exception) {
            Log.e(TAG, "Controllo notifiche non riuscito", e)
        } finally {
            pending.finish()
        }
    }
}

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var check: DailyCheck

    @Inject lateinit var scheduler: DailyScheduler

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) = async(scope) {
        // Prima si riprogramma: un errore nel controllo non deve fermare la catena.
        scheduler.schedule()
        check.run()
    }
}

/** Riavvio, aggiornamento dell'app, cambio di ora o di fuso: si riprogramma e si recupera ciò che manca. */
@AndroidEntryPoint
class SystemEventReceiver : BroadcastReceiver() {
    @Inject lateinit var check: DailyCheck

    @Inject lateinit var scheduler: DailyScheduler

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        async(scope) {
            scheduler.schedule()
            check.run()
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}

/** Pulsanti delle notifiche che non aprono l'app. */
@AndroidEntryPoint
class ActionReceiver : BroadcastReceiver() {
    @Inject lateinit var reminders: ReminderRepository

    @Inject lateinit var vehicles: VehicleRepository

    @Inject lateinit var notifier: Notifier

    @Inject lateinit var clock: Clock

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            SNOOZE -> {
                val id = intent.getLongExtra(Notifier.EXTRA_REMINDER, 0)
                async(scope) {
                    reminders.snooze(id, LocalDate.now(clock).plusDays(1))
                    notifier.cancel(Notifier.reminderId(id))
                }
            }
            STOP_KM -> {
                val id = intent.getLongExtra(Notifier.EXTRA_VEHICLE_KM, 0)
                async(scope) {
                    vehicles.setAskKm(id, false)
                    notifier.cancel(Notifier.kmId(id))
                }
            }
        }
    }

    companion object {
        const val SNOOZE = "it.davide.mygarage.SNOOZE"
        const val STOP_KM = "it.davide.mygarage.STOP_KM"
    }
}

@HiltWorker
class SafetyWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scheduler: DailyScheduler,
    private val check: DailyCheck,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        scheduler.schedule()
        check.run()
        return Result.success()
    }
}
