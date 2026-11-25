package it.davide.mygarage

import android.app.Application
import android.app.LocaleManager
import android.os.LocaleList
import dagger.hilt.android.HiltAndroidApp
import java.util.Locale

@HiltAndroidApp
class MyGarageApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // L'app è solo in italiano: così anche calendari e testi di sistema lo sono, qualunque sia la lingua del telefono.
        val localeManager = getSystemService(LocaleManager::class.java)
        if (localeManager.applicationLocales.isEmpty) localeManager.applicationLocales = LocaleList(Locale.ITALY)
    }
}
