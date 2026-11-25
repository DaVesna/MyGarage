package it.davide.mygarage.core.designsystem

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import it.davide.mygarage.core.model.VehicleType
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Elemento di un'illustrazione; il ruolo decide il colore al momento del disegno. */
internal sealed interface ArtElement {
    class Fill(val role: String, val path: Path) : ArtElement
    class Line(val role: String, val width: Float, val path: Path) : ArtElement
    class Circle(val role: String, val center: Offset, val radius: Float) : ArtElement
    class Wheel(val type: String, val center: Offset, val radius: Float) : ArtElement
    class Arch(val center: Offset, val radius: Float) : ArtElement
}

class VehicleArt internal constructor(val id: String, internal val elements: List<ArtElement>) {
    /** Sagoma della carrozzeria, per ritagliare i passaruota. */
    internal val silhouette: Path = Path().apply {
        elements.forEach { e ->
            if (e is ArtElement.Fill && (e.role == "body" || e.role == "dark")) addPath(e.path)
        }
    }

    companion object {
        const val WIDTH = 240f
        const val HEIGHT = 130f
        private var cache: Map<String, VehicleArt>? = null

        fun all(context: Context): Map<String, VehicleArt> = cache ?: synchronized(this) {
            cache ?: context.assets.open("art/vehicles.txt").bufferedReader().use { parse(it.readLines()) }
                .also { cache = it }
        }

        fun idsFor(context: Context, type: VehicleType): List<String> =
            all(context).keys.filter { it.startsWith(type.name + "_") }

        fun defaultFor(type: VehicleType): String = when (type) {
            VehicleType.AUTO -> "AUTO_UTILITARIA"
            VehicleType.MOTO -> "MOTO_NAKED"
            VehicleType.SCOOTER -> "SCOOTER_CLASSICO"
            VehicleType.FURGONE -> "FURGONE_MEDIO"
        }

        internal fun parse(lines: List<String>): Map<String, VehicleArt> {
            val result = linkedMapOf<String, VehicleArt>()
            var id: String? = null
            var elements = mutableListOf<ArtElement>()
            fun flush() {
                id?.let { result[it] = VehicleArt(it, elements) }
                elements = mutableListOf()
            }
            lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
                if (line.startsWith("@")) {
                    flush()
                    id = line.drop(1)
                } else {
                    elements += element(line)
                }
            }
            flush()
            return result
        }

        private fun element(line: String): ArtElement {
            val p = line.split(' ', limit = 2)
            val rest = p[1].split(' ')
            fun at(i: Int) = rest[i].toFloat()
            return when (p[0]) {
                "line" -> ArtElement.Line(rest[0], at(1), path(rest.drop(2).joinToString(" ")))
                "circle" -> ArtElement.Circle(rest[0], Offset(at(1), at(2)), at(3))
                "wheel" -> ArtElement.Wheel(rest[0], Offset(at(1), at(2)), at(3))
                "arch" -> ArtElement.Arch(Offset(at(0), at(1)), at(2))
                else -> ArtElement.Fill(p[0], path(p[1]))
            }
        }

        private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
    }
}

private val Tire = Color(0xFF22262A)
private val TireEdge = Color(0xFF565E66)
private val Rim = Color(0xFFC9CED3)
private val RimDark = Color(0xFF7B848C)

private fun roleColor(role: String, body: Color): Color = when (role) {
    "body" -> body
    "shade" -> Color.Black.copy(alpha = if (body.luminance() < 0.05f) 0.35f else 0.18f)
    "light" -> Color.White.copy(alpha = if (body.luminance() < 0.05f) 0.16f else 0.28f)
    "glass" -> Color(0xFF34434F)
    "glare" -> Color.White.copy(alpha = 0.14f)
    "dark" -> Color(0xFF2E3338)
    "metal" -> Color(0xFF9AA3AB)
    "seat" -> Color(0xFF3A3F45)
    "lamp" -> Color(0xFFFFE7A3)
    "tail" -> Color(0xFFE0392F)
    else -> Color.Magenta
}

/** Bordo della carrozzeria: più scuro sui colori chiari, più chiaro su quelli scuri, così si stacca dal fondo. */
private fun outlineFor(body: Color): Color =
    if (body.luminance() < 0.10f) lerp(body, Color.White, 0.34f) else lerp(body, Color.Black, 0.32f)

/** Disegna l'illustrazione adattandola all'area, centrata. */
fun DrawScope.drawVehicleArt(art: VehicleArt, body: Color) {
    val scale = min(size.width / VehicleArt.WIDTH, size.height / VehicleArt.HEIGHT)
    val dx = (size.width - VehicleArt.WIDTH * scale) / 2
    val dy = (size.height - VehicleArt.HEIGHT * scale) / 2
    val outline = outlineFor(body)
    withTransform({
        translate(dx, dy)
        scale(scale, scale, Offset.Zero)
    }) {
        drawOval(Color.Black.copy(alpha = 0.16f), Offset(18f, 113.5f), Size(204f, 9f))
        art.elements.forEach { e ->
            when (e) {
                is ArtElement.Fill -> {
                    drawPath(e.path, roleColor(e.role, body))
                    when (e.role) {
                        "body" -> drawPath(e.path, outline, style = Stroke(1.3f, join = StrokeJoin.Round))
                        // Parti scure: un filo più chiaro le tiene leggibili anche su fondo e carrozzeria neri.
                        "dark", "seat" -> drawPath(
                            e.path, Color(0xFF59626A), style = Stroke(0.8f, join = StrokeJoin.Round),
                        )
                        "tail", "lamp", "metal" -> drawPath(
                            e.path, Color.Black.copy(alpha = 0.35f), style = Stroke(0.7f, join = StrokeJoin.Round),
                        )
                    }
                }
                is ArtElement.Line -> {
                    val stroke = { w: Float -> Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round) }
                    if (e.width >= 3f) {
                        val edge = when (e.role) {
                            "body" -> outline
                            "dark" -> Color(0xFF59626A)
                            else -> Color(0xFF6A737B)
                        }
                        drawPath(e.path, edge, style = stroke(e.width + 1.6f))
                    }
                    drawPath(e.path, roleColor(e.role, body), style = stroke(e.width))
                }
                is ArtElement.Circle -> {
                    drawCircle(roleColor(e.role, body), e.radius, e.center)
                    drawCircle(Color(0xFF59626A), e.radius, e.center, style = Stroke(0.8f))
                }
                is ArtElement.Arch -> clipPath(art.silhouette, ClipOp.Intersect) {
                    drawCircle(Color(0xFF17191C), e.radius, e.center)
                }
                is ArtElement.Wheel -> drawWheel(e)
            }
        }
    }
}

private fun DrawScope.drawWheel(w: ArtElement.Wheel) {
    val c = w.center
    val r = w.radius
    val motorcycle = w.type == "moto" || w.type == "spoke"
    drawCircle(Tire, r, c)
    drawCircle(TireEdge, r - 0.5f, c, style = Stroke(1f))
    val rimR = r * if (motorcycle) 0.74f else 0.64f
    fun spokes(count: Int, from: Float, to: Float, width: Float, color: Color) {
        repeat(count) { i ->
            val a = (2 * Math.PI * i / count - Math.PI / 2).toFloat()
            val dir = Offset(cos(a), sin(a))
            drawLine(color, c + dir * from, c + dir * to, width, StrokeCap.Round)
        }
    }
    when (w.type) {
        "car" -> {
            drawCircle(RimDark, rimR, c)
            spokes(5, 2f, rimR - 1.5f, r * 0.20f, Rim)
            drawCircle(Rim, rimR, c, style = Stroke(1.6f))
            drawCircle(Rim, r * 0.16f, c)
            drawCircle(RimDark, r * 0.07f, c)
        }
        "sport" -> {
            drawCircle(Color(0xFF4B5259), rimR, c)
            spokes(10, 2f, rimR - 1f, r * 0.09f, Rim)
            drawCircle(Rim, rimR, c, style = Stroke(1.8f))
            drawCircle(Rim, r * 0.14f, c)
        }
        "steel" -> {
            drawCircle(Rim, rimR, c)
            drawCircle(RimDark, rimR, c, style = Stroke(1.4f))
            drawCircle(RimDark, r * 0.38f, c, style = Stroke(1.2f))
            spokes(8, r * 0.48f, r * 0.50f, r * 0.12f, Color(0xFF4B5259))
            drawCircle(RimDark, r * 0.18f, c)
        }
        "scooter" -> {
            drawCircle(Rim, rimR, c)
            drawCircle(RimDark, rimR, c, style = Stroke(1.4f))
            spokes(5, r * 0.34f, r * 0.42f, r * 0.14f, Color(0xFF59626A))
            drawCircle(RimDark, r * 0.18f, c)
        }
        "spoke" -> {
            drawCircle(Color(0xFF8D969E).copy(alpha = 0.28f), rimR, c)
            spokes(18, r * 0.12f, rimR, 0.7f, Rim)
            drawCircle(Rim, rimR, c, style = Stroke(2f))
            drawCircle(RimDark, r * 0.34f, c, style = Stroke(1.6f))
            drawCircle(RimDark, r * 0.14f, c)
        }
        else -> {
            drawCircle(Color(0xFF8D969E).copy(alpha = 0.28f), rimR, c)
            spokes(5, r * 0.12f, rimR, r * 0.11f, RimDark)
            drawCircle(RimDark, rimR, c, style = Stroke(2.2f))
            drawCircle(Rim, r * 0.36f, c, style = Stroke(2f))
            drawCircle(Rim, r * 0.13f, c)
        }
    }
}

@Composable
fun VehicleIllustration(
    illustrationId: String,
    bodyColor: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val art = remember(illustrationId) {
        val all = VehicleArt.all(context)
        all[illustrationId] ?: all.values.first()
    }
    Canvas(
        modifier
            .aspectRatio(VehicleArt.WIDTH / VehicleArt.HEIGHT)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
    ) { drawVehicleArt(art, bodyColor) }
}
