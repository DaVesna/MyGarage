package it.davide.mygarage.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.model.VehicleType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VehicleArtTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `24 illustrazioni, 6 per tipo, con carrozzeria e ruote`() {
        val all = VehicleArt.all(context)
        assertThat(all).hasSize(24)
        VehicleType.entries.forEach { type ->
            assertThat(VehicleArt.idsFor(context, type)).hasSize(6)
            assertThat(all).containsKey(VehicleArt.defaultFor(type))
        }
        all.values.forEach { art ->
            assertThat(art.elements.any { it is ArtElement.Fill && it.role == "body" }).isTrue()
            assertThat(art.elements.count { it is ArtElement.Wheel }).isAtLeast(2)
        }
    }

    /** Foglio di controllo da guardare a occhio: build/art/<nome>.png. */
    @Test
    fun `foglio di controllo`() {
        sheet("chiaro", Color(0xFFE4EDF7), listOf("#B3202A", "#F2F2F2", "#1F1F1F", "#4FA3D9"))
        sheet("scuro", Color(0xFF1B2025), listOf("#1F1F1F", "#B8BCC0", "#E9B824", "#4A4F55"))
    }

    private fun sheet(name: String, background: Color, colors: List<String>) {
        val arts = VehicleArt.all(context).values.toList()
        val w = 360
        val h = 195
        val image = ImageBitmap(w * 4, h * 6)
        CanvasDrawScope().draw(
            Density(1f), LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat()),
        ) {
            drawRect(background)
            arts.forEachIndexed { i, art ->
                val col = i / 6
                val row = i % 6
                translate((col * w).toFloat(), (row * h).toFloat()) {
                    val scope = CanvasDrawScope()
                    scope.draw(this, layoutDirection, drawContext.canvas, Size(w.toFloat(), h.toFloat())) {
                        drawVehicleArt(art, parseHexColor(colors[(row + col) % colors.size]))
                    }
                }
            }
        }
        val out = File("build/art").apply { mkdirs() }.resolve("$name.png")
        out.outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertThat(out.length()).isGreaterThan(1000L)
    }
}
