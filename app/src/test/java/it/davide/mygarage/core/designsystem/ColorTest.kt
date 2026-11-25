package it.davide.mygarage.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Contrasto AA delle quattro combinazioni e distinguibilità dei colori dei grafici, anche con daltonismo. */
class ColorTest {
    private val schemes = mapOf(
        "Sobrio chiaro" to (SobrioLight to StatusLight),
        "Sobrio scuro" to (SobrioDark to StatusDark),
        "Sportivo chiaro" to (SportivoLight to StatusLight),
        "Sportivo scuro" to (SportivoDark to StatusDark),
    )

    private fun contrast(a: Color, b: Color): Double {
        val hi = max(a.luminance(), b.luminance())
        val lo = min(a.luminance(), b.luminance())
        return ((hi + 0.05f) / (lo + 0.05f)).toDouble()
    }

    private fun check(name: String, fg: Color, bg: Color, min: Double) =
        assertWithMessage("$name: contrasto").that(contrast(fg, bg)).isAtLeast(min)

    private fun surfaces(s: ColorScheme) = listOf(
        s.background, s.surface, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest,
    )

    @Test
    fun `il testo rispetta il contrasto AA`() {
        schemes.forEach { (name, pair) ->
            val s = pair.first
            listOf(
                "primary" to (s.onPrimary to s.primary),
                "primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
                "secondary" to (s.onSecondary to s.secondary),
                "secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
                "tertiary" to (s.onTertiary to s.tertiary),
                "tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
                "error" to (s.onError to s.error),
                "errorContainer" to (s.onErrorContainer to s.errorContainer),
                "inverse" to (s.inverseOnSurface to s.inverseSurface),
            ).forEach { (role, c) -> check("$name $role", c.first, c.second, 4.5) }
            surfaces(s).forEach { bg ->
                check("$name onSurface", s.onSurface, bg, 4.5)
                check("$name onSurfaceVariant", s.onSurfaceVariant, bg, 4.5)
            }
            // Testo nei colori primario ed errore su fondo e superfici (pulsanti di testo, titoli di sezione, dialog).
            listOf(s.background, s.surface, s.surfaceContainerHigh).forEach { bg ->
                check("$name primary come testo", s.primary, bg, 4.5)
                check("$name error come testo", s.error, bg, 4.5)
            }
        }
    }

    @Test
    fun `bordi e icone rispettano il contrasto di 3 a 1`() {
        schemes.forEach { (name, pair) ->
            val (s, status) = pair
            listOf(s.background, s.surface).forEach { bg ->
                check("$name outline", s.outline, bg, 3.0)
                // I colori di stato sono fissati dalla SPEC e stanno sempre accanto a icona e testo.
                listOf(status.overdue, status.soon, status.ok).forEach { check("$name stato", it, bg, 3.0) }
            }
        }
    }

    @Test
    fun `le serie dei grafici si distinguono anche con daltonismo`() {
        schemes.forEach { (name, pair) ->
            val s = pair.first
            check("$name serie manutenzione", s.primary, s.surface, 3.0)
            assertWithMessage("$name visione normale").that(deltaE(s.primary, s.tertiary)).isAtLeast(15.0)
            listOf("protanopia" to PROTAN, "deuteranopia" to DEUTAN, "tritanopia" to TRITAN).forEach { (kind, m) ->
                assertWithMessage("$name $kind")
                    .that(deltaE(simulate(s.primary, m), simulate(s.tertiary, m)))
                    .isAtLeast(8.0)
            }
        }
    }

    // Distanza in OKLab × 100.
    private fun deltaE(a: Color, b: Color): Double {
        val x = oklab(a)
        val y = oklab(b)
        return 100 * sqrt((0..2).sumOf { (x[it] - y[it]).pow(2) })
    }

    private fun lin(v: Float): Double = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

    private fun gamma(v: Double): Float =
        (if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055).coerceIn(0.0, 1.0).toFloat()

    private fun oklab(c: Color): DoubleArray {
        val r = lin(c.red)
        val g = lin(c.green)
        val b = lin(c.blue)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        )
    }

    private fun simulate(c: Color, m: List<List<Double>>): Color {
        val rgb = listOf(lin(c.red), lin(c.green), lin(c.blue))
        val out = m.map { row -> row.zip(rgb).sumOf { it.first * it.second } }
        return Color(gamma(out[0]), gamma(out[1]), gamma(out[2]))
    }

    private companion object {
        // Matrici di Machado et al. (2009), severità 1.
        val PROTAN = listOf(
            listOf(0.152286, 1.052583, -0.204868), listOf(0.114503, 0.786281, 0.099216), listOf(-0.003882, -0.048116, 1.051998),
        )
        val DEUTAN = listOf(
            listOf(0.367322, 0.860646, -0.227968), listOf(0.280085, 0.672501, 0.047413), listOf(-0.011820, 0.042940, 0.968881),
        )
        val TRITAN = listOf(
            listOf(1.255528, -0.076749, -0.178779), listOf(-0.078411, 0.930809, 0.147602), listOf(0.004733, 0.691367, 0.303900),
        )
    }
}
