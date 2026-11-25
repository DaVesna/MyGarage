package it.davide.mygarage.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ConsumptionUnit
import it.davide.mygarage.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SISTEMA,
    val style: AppStyle = AppStyle.SOBRIO,
    val notificationTime: LocalTime = LocalTime.of(9, 0),
    val defaultOffsets: List<Int> = listOf(30, 7, 0),
    val repeatAfterDue: Boolean = true,
    val nearKmThreshold: Int = 1000,
    val consumptionUnit: ConsumptionUnit = ConsumptionUnit.KM_L,
    val askKmEnabled: Boolean = true,
    val askKmDays: Int = 14,
    val lastExportAt: Instant? = null,
    val backupBannerHiddenUntil: LocalDate? = null,
    val onboardingDone: Boolean = false,
)

@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val style = stringPreferencesKey("style")
        val notificationTime = stringPreferencesKey("notification_time")
        val defaultOffsets = stringPreferencesKey("default_offsets")
        val repeatAfterDue = booleanPreferencesKey("repeat_after_due")
        val nearKmThreshold = intPreferencesKey("near_km_threshold")
        val consumptionUnit = stringPreferencesKey("consumption_unit")
        val askKmEnabled = booleanPreferencesKey("ask_km_enabled")
        val askKmDays = intPreferencesKey("ask_km_days")
        val lastExportAt = longPreferencesKey("last_export_at")
        val bannerHiddenUntil = stringPreferencesKey("backup_banner_hidden_until")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<AppSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val s = transform(prefs.toSettings())
            prefs[Keys.theme] = s.theme.name
            prefs[Keys.style] = s.style.name
            prefs[Keys.notificationTime] = s.notificationTime.toString()
            prefs[Keys.defaultOffsets] = s.defaultOffsets.joinToString(",")
            prefs[Keys.repeatAfterDue] = s.repeatAfterDue
            prefs[Keys.nearKmThreshold] = s.nearKmThreshold
            prefs[Keys.consumptionUnit] = s.consumptionUnit.name
            prefs[Keys.askKmEnabled] = s.askKmEnabled
            prefs[Keys.askKmDays] = s.askKmDays
            s.lastExportAt?.let { prefs[Keys.lastExportAt] = it.toEpochMilli() } ?: prefs.remove(Keys.lastExportAt)
            s.backupBannerHiddenUntil?.let { prefs[Keys.bannerHiddenUntil] = it.toString() }
                ?: prefs.remove(Keys.bannerHiddenUntil)
            prefs[Keys.onboardingDone] = s.onboardingDone
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = enumOr(this[Keys.theme], d.theme),
            style = enumOr(this[Keys.style], d.style),
            notificationTime = this[Keys.notificationTime]
                ?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: d.notificationTime,
            defaultOffsets = this[Keys.defaultOffsets]?.let(::parseOffsets) ?: d.defaultOffsets,
            repeatAfterDue = this[Keys.repeatAfterDue] ?: d.repeatAfterDue,
            nearKmThreshold = this[Keys.nearKmThreshold] ?: d.nearKmThreshold,
            consumptionUnit = enumOr(this[Keys.consumptionUnit], d.consumptionUnit),
            askKmEnabled = this[Keys.askKmEnabled] ?: d.askKmEnabled,
            askKmDays = this[Keys.askKmDays] ?: d.askKmDays,
            lastExportAt = this[Keys.lastExportAt]?.let(Instant::ofEpochMilli),
            backupBannerHiddenUntil = this[Keys.bannerHiddenUntil]
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            onboardingDone = this[Keys.onboardingDone] ?: d.onboardingDone,
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(value: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: default
}

/** "30,7,0" → [30, 7, 0], senza duplicati e dal più lontano al più vicino. */
fun parseOffsets(text: String): List<Int> =
    text.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it >= 0 }.distinct().sortedDescending()
