package it.davide.mygarage.feature.event

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import it.davide.mygarage.BuildConfig
import java.io.File

/** Condivisione dei file interni con altre app, tramite FileProvider. */
object AppFiles {
    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.files", file)

    /** Apre il file con un'app esterna; false se nessuna app lo sa aprire. */
    fun open(context: Context, file: File, name: String, mimeType: String): Boolean = try {
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.files", file, name)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
