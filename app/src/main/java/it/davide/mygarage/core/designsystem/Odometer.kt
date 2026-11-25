package it.davide.mygarage.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ThemeMode

private const val ROLL_MS = 300
private const val MIN_CELLS = 6

private val CellTop = Color(0xFF0E1012)
private val CellMiddle = Color(0xFF2E3338)
private val FrameColor = Color(0xFF15181B)
private val DigitColor = Color(0xFFF3F4F5)
private val RedTop = Color(0xFF7A0B13)
private val RedMiddle = Color(0xFFC1121F)

/**
 * Contachilometri a rulli. Le cifre rotolano solo quando il valore cambia davvero,
 * mai al primo disegno e mai con le animazioni di sistema disattivate.
 */
@Composable
fun Odometer(km: Int?, modifier: Modifier = Modifier, cellHeight: Dp = 44.dp) {
    val digits = km?.toString()?.padStart(MIN_CELLS, '0') ?: "-".repeat(MIN_CELLS)
    val description = km?.let { stringResource(R.string.km_value, Format.integer(it)) }
        ?: stringResource(R.string.odometer_unknown)
    val sport = LocalAppStyle.current == AppStyle.SPORTIVO
    Row(
        modifier
            .clearAndSetSemantics { contentDescription = description }
            .clip(RoundedCornerShape(if (sport) 6.dp else 10.dp))
            .background(FrameColor)
            .border(1.dp, Color(0xFF3C4248), RoundedCornerShape(if (sport) 6.dp else 10.dp))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        digits.forEachIndexed { i, c ->
            DigitCell(c, cellHeight, red = sport && i == digits.lastIndex, leading = km != null && isLeading(digits, i))
        }
        // L'unità usa dp convertiti, come le cifre: il contachilometri non si deforma con il testo ingrandito.
        Text(
            stringResource(R.string.km_suffix),
            Modifier.padding(start = 4.dp, end = 4.dp),
            style = digitStyle(cellHeight * 0.36f),
            color = Color(0xFFB9C0C6),
        )
    }
}

/** Zeri iniziali, mostrati attenuati come su un contachilometri nuovo. */
private fun isLeading(digits: String, index: Int): Boolean =
    index < digits.lastIndex && digits.take(index + 1).all { it == '0' }

@Composable
private fun digitStyle(size: Dp): TextStyle = with(LocalDensity.current) {
    TextStyle(
        fontFamily = BarlowSemiCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = size.toSp(),
        lineHeight = size.toSp(),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun DigitCell(char: Char, height: Dp, red: Boolean, leading: Boolean) {
    val gradient = if (red) {
        Brush.verticalGradient(listOf(RedTop, RedMiddle, RedTop))
    } else {
        Brush.verticalGradient(listOf(CellTop, CellMiddle, CellTop))
    }
    Box(
        Modifier.width(height * 0.64f).height(height).clip(RoundedCornerShape(4.dp)).background(gradient).clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val style = digitStyle(height * 0.66f)
        val color = if (leading) DigitColor.copy(alpha = 0.38f) else DigitColor
        if (LocalReduceMotion.current) {
            Text(char.toString(), style = style, color = color)
        } else {
            AnimatedContent(
                targetState = char,
                transitionSpec = {
                    val up = targetState >= initialState
                    val direction = if (up) 1 else -1
                    (slideInVertically(tween(ROLL_MS)) { it * direction } togetherWith
                        slideOutVertically(tween(ROLL_MS)) { -it * direction }) using SizeTransform(clip = false)
                },
                contentAlignment = Alignment.Center,
                label = "cifra",
            ) { c ->
                Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
                    Text(c.toString(), style = style, color = color)
                }
            }
        }
    }
}

@Preview
@Composable
private fun OdometerPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppStyle.entries.forEach { style ->
            listOf(ThemeMode.CHIARO, ThemeMode.SCURO).forEach { mode ->
                MyGarageTheme(style, mode) { Odometer(38200) }
            }
        }
    }
}
