package it.davide.mygarage.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ThemeMode

val LocalAppStyle = staticCompositionLocalOf { AppStyle.SOBRIO }
val LocalDarkTheme = staticCompositionLocalOf { false }

/** True quando l'utente ha disattivato le animazioni di sistema. */
val LocalReduceMotion = staticCompositionLocalOf { false }

private val SobrioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val SportivoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

/** Forma dei controlli (pulsanti, campi, FAB): 12 dp nel Sobrio, 6 dp nello Sportivo. */
val controlShape: Shape
    @Composable get() = MaterialTheme.shapes.small

@Composable
fun isDarkFor(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SISTEMA -> isSystemInDarkTheme()
    ThemeMode.CHIARO -> false
    ThemeMode.SCURO -> true
}

@Composable
fun MyGarageTheme(
    style: AppStyle = AppStyle.SOBRIO,
    themeMode: ThemeMode = ThemeMode.SISTEMA,
    content: @Composable () -> Unit,
) {
    val dark = isDarkFor(themeMode)
    val scheme = when (style) {
        AppStyle.SOBRIO -> if (dark) SobrioDark else SobrioLight
        AppStyle.SPORTIVO -> if (dark) SportivoDark else SportivoLight
    }
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    CompositionLocalProvider(
        LocalAppStyle provides style,
        LocalDarkTheme provides dark,
        LocalReduceMotion provides reduceMotion,
        LocalStatusColors provides if (dark) StatusDark else StatusLight,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = if (style == AppStyle.SOBRIO) SobrioShapes else SportivoShapes,
            typography = if (style == AppStyle.SOBRIO) SobrioTypography else SportivoTypography,
            content = content,
        )
    }
}
