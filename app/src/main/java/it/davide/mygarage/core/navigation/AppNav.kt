package it.davide.mygarage.core.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController

/** Navigazione usata dalle schermate, senza passare il NavController in giro. */
class AppNav(private val controller: NavController) {
    fun go(route: Any) = controller.navigate(route) { launchSingleTop = true }

    /** Sostituisce la schermata corrente: dopo un salvataggio il form non resta nella cronologia. */
    fun replace(route: Any) {
        controller.popBackStack()
        controller.navigate(route) { launchSingleTop = true }
    }

    /** Ignora i tocchi doppi: si torna indietro solo da una schermata attiva. */
    fun back() {
        if (controller.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
            controller.popBackStack()
        }
    }

    /** Chiude un form già salvato: non dipende dallo stato della schermata, quindi non può restare aperto. */
    fun close() {
        controller.popBackStack()
    }

    /** Apre la schermata chiesta da una notifica, con il Garage sotto. */
    fun deepLink(route: Any) = controller.navigate(route) { popUpTo<GarageRoute>() }

    /** Torna al Garage svuotando la cronologia, per esempio dopo aver eliminato un mezzo. */
    fun toGarage() {
        controller.navigate(GarageRoute) {
            popUpTo(controller.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}

val LocalAppNav = staticCompositionLocalOf<AppNav> { error("AppNav non disponibile") }
