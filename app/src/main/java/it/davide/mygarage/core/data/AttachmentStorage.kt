package it.davide.mygarage.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/** File già copiato nello storage interno. */
data class StoredFile(val fileName: String, val originalName: String, val mimeType: String, val sizeBytes: Long) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

@Singleton
class AttachmentStorage @Inject constructor(@ApplicationContext private val context: Context) {
    val dir: File get() = File(context.filesDir, "attachments").apply { mkdirs() }
    private val cameraDir: File get() = File(context.cacheDir, "camera").apply { mkdirs() }

    fun file(fileName: String): File = File(dir, fileName)

    fun delete(fileName: String) {
        file(fileName).delete()
    }

    fun newCameraFile(): File = File(cameraDir, "${UUID.randomUUID()}.jpg")

    /** Copia il contenuto nello storage interno; le immagini vengono ridotte a 2048 px e salvate in JPEG. */
    suspend fun import(uri: Uri, fallbackName: String): StoredFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: mimeFromName(uri.lastPathSegment.orEmpty())
        val name = displayName(uri) ?: fallbackName
        if (mime.startsWith("image/")) {
            importImage(uri, name)
        } else {
            val ext = if (mime == "application/pdf") "pdf" else name.substringAfterLast('.', "bin").take(5)
            val target = file("${UUID.randomUUID()}.$ext")
            val input = resolver.openInputStream(uri) ?: throw IOException("File non leggibile")
            input.use { i -> target.outputStream().use { o -> i.copyTo(o) } }
            StoredFile(target.name, name, mime, target.length())
        }
    }

    private fun importImage(uri: Uri, name: String): StoredFile {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        // ImageDecoder applica già l'orientamento EXIF.
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
        val target = file("${UUID.randomUUID()}.jpg")
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        bitmap.recycle()
        val base = name.substringBeforeLast('.', name)
        return StoredFile(target.name, "$base.jpg", "image/jpeg", target.length())
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun mimeFromName(name: String): String = when (name.substringAfterLast('.').lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg", "png", "webp", "heic" -> "image/jpeg"
        else -> "application/octet-stream"
    }

    /** Elimina i file che nessun allegato usa più, se vecchi di almeno un giorno (form abbandonati). */
    suspend fun cleanOrphans(inUse: Set<String>) = withContext(Dispatchers.IO) {
        val limit = System.currentTimeMillis() - DAY_MS
        dir.listFiles().orEmpty().filter { it.name !in inUse && it.lastModified() < limit }.forEach { it.delete() }
        cameraDir.listFiles().orEmpty().filter { it.lastModified() < limit }.forEach { it.delete() }
    }

    private companion object {
        const val MAX_SIDE = 2048
        const val QUALITY = 85
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
