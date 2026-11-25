package it.davide.mygarage.dev

import android.content.Context

/** Nella build release non esistono strumenti di prova né dati di esempio. */
@Suppress("UNUSED_PARAMETER")
object DevTools {
    const val AVAILABLE = false

    suspend fun loadSample(context: Context) = Unit

    suspend fun loadBulk(context: Context) = Unit
}
