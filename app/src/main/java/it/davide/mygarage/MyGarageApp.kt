package it.davide.mygarage

import android.app.Application
import android.app.LocaleManager
import android.os.LocaleList
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import it.davide.mygarage.core.common.ApplicationScope
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.notifications.NotificationStarter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltAndroidApp
class MyGarageApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var notifications: NotificationStarter

    @Inject lateinit var catalog: CatalogRepository

    @Inject lateinit var events: EventRepository

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // L'app è solo in italiano: così anche calendari e testi di sistema lo sono, qualunque sia la lingua del telefono.
        val localeManager = getSystemService(LocaleManager::class.java)
        if (localeManager.applicationLocales.isEmpty) localeManager.applicationLocales = LocaleList(Locale.ITALY)
        notifications.start()
        scope.launch {
            catalog.ensureSeeded()
            events.cleanOrphanFiles()
        }
    }
}
