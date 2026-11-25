package it.davide.mygarage.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val SobrioLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF35607A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE4F2),
    onPrimaryContainer = Color(0xFF0E2E40),
    inversePrimary = Color(0xFF9CC3DD),
    secondary = Color(0xFF5F6B73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4EA),
    onSecondaryContainer = Color(0xFF1F292F),
    tertiary = Color(0xFFB7791F),
    onTertiary = Color(0xFF1C1000),
    tertiaryContainer = Color(0xFFFBE3BC),
    onTertiaryContainer = Color(0xFF4A2F05),
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFADAD7),
    onErrorContainer = Color(0xFF5F1412),
    background = Color(0xFFF6F7F8),
    onBackground = Color(0xFF1A1D20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1D20),
    surfaceVariant = Color(0xFFE3E8EC),
    onSurfaceVariant = Color(0xFF47515A),
    surfaceTint = Color(0xFF35607A),
    outline = Color(0xFF6F7A83),
    outlineVariant = Color(0xFFCBD2D8),
    inverseSurface = Color(0xFF2E3338),
    inverseOnSurface = Color(0xFFF0F2F4),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFD9DEE2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F3F5),
    surfaceContainer = Color(0xFFEBEEF1),
    surfaceContainerHigh = Color(0xFFE5E9ED),
    surfaceContainerHighest = Color(0xFFDFE4E8),
)

val SobrioDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF9CC3DD),
    onPrimary = Color(0xFF0B2C3E),
    primaryContainer = Color(0xFF234A62),
    onPrimaryContainer = Color(0xFFCFE4F2),
    inversePrimary = Color(0xFF35607A),
    secondary = Color(0xFFB9C3CA),
    onSecondary = Color(0xFF232D33),
    secondaryContainer = Color(0xFF3A444B),
    onSecondaryContainer = Color(0xFFDEE4E9),
    tertiary = Color(0xFFF0B44C),
    onTertiary = Color(0xFF3A2500),
    tertiaryContainer = Color(0xFF5A3C08),
    onTertiaryContainer = Color(0xFFFFDFAE),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5A0F0B),
    errorContainer = Color(0xFF7A1F1A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF131619),
    onBackground = Color(0xFFE3E6E9),
    surface = Color(0xFF1B2025),
    onSurface = Color(0xFFE3E6E9),
    surfaceVariant = Color(0xFF2B3238),
    onSurfaceVariant = Color(0xFFBCC5CC),
    surfaceTint = Color(0xFF9CC3DD),
    outline = Color(0xFF8A949D),
    outlineVariant = Color(0xFF3D464D),
    inverseSurface = Color(0xFFE3E6E9),
    inverseOnSurface = Color(0xFF2A2F34),
    surfaceBright = Color(0xFF363E45),
    surfaceDim = Color(0xFF131619),
    surfaceContainerLowest = Color(0xFF0F1215),
    surfaceContainerLow = Color(0xFF1B2025),
    surfaceContainer = Color(0xFF20262B),
    surfaceContainerHigh = Color(0xFF282F35),
    surfaceContainerHighest = Color(0xFF323A41),
)

val SportivoLight: ColorScheme = lightColorScheme(
    primary = Color(0xFFC1121F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF5C0009),
    inversePrimary = Color(0xFFFF8A88),
    secondary = Color(0xFF2F3337),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDDFE2),
    onSecondaryContainer = Color(0xFF1A1D20),
    tertiary = Color(0xFFE8A200),
    onTertiary = Color(0xFF261900),
    tertiaryContainer = Color(0xFFFFE4A8),
    onTertiaryContainer = Color(0xFF4B3400),
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFADAD7),
    onErrorContainer = Color(0xFF5F1412),
    background = Color(0xFFF2F2F2),
    onBackground = Color(0xFF1B1B1B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFFE4E4E5),
    onSurfaceVariant = Color(0xFF4A4B4E),
    surfaceTint = Color(0xFFC1121F),
    outline = Color(0xFF717376),
    outlineVariant = Color(0xFFCFCFD1),
    inverseSurface = Color(0xFF2F3133),
    inverseOnSurface = Color(0xFFF1F1F1),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFD6D6D8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDEDED),
    surfaceContainer = Color(0xFFE8E8E9),
    surfaceContainerHigh = Color(0xFFE2E2E3),
    surfaceContainerHighest = Color(0xFFDCDCDE),
)

val SportivoDark: ColorScheme = darkColorScheme(
    primary = Color(0xFFFF5A5F),
    onPrimary = Color(0xFF3B0004),
    primaryContainer = Color(0xFF8C0F19),
    onPrimaryContainer = Color(0xFFFFDAD8),
    inversePrimary = Color(0xFFC1121F),
    secondary = Color(0xFFC4C7CB),
    onSecondary = Color(0xFF2B2E32),
    secondaryContainer = Color(0xFF43474C),
    onSecondaryContainer = Color(0xFFE1E3E7),
    tertiary = Color(0xFFFFC233),
    onTertiary = Color(0xFF3F2E00),
    tertiaryContainer = Color(0xFF5C4400),
    onTertiaryContainer = Color(0xFFFFE08F),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5A0F0B),
    errorContainer = Color(0xFF7A1F1A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF17191C),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF202327),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF303439),
    onSurfaceVariant = Color(0xFFC5C7CA),
    surfaceTint = Color(0xFFFF5A5F),
    outline = Color(0xFF93969A),
    outlineVariant = Color(0xFF43474C),
    inverseSurface = Color(0xFFECECEC),
    inverseOnSurface = Color(0xFF2E3034),
    surfaceBright = Color(0xFF3D4146),
    surfaceDim = Color(0xFF17191C),
    surfaceContainerLowest = Color(0xFF121416),
    surfaceContainerLow = Color(0xFF202327),
    surfaceContainer = Color(0xFF262A2E),
    surfaceContainerHigh = Color(0xFF2E3237),
    surfaceContainerHighest = Color(0xFF383D42),
)

/** Colori di stato, uguali nei due stili. Vanno sempre accompagnati da icona e testo. */
@Immutable
data class StatusColors(val overdue: Color, val soon: Color, val ok: Color)

val StatusLight = StatusColors(Color(0xFFC62828), Color(0xFFB26A00), Color(0xFF2E7D32))
val StatusDark = StatusColors(Color(0xFFFF8A80), Color(0xFFFFB74D), Color(0xFF81C784))

val LocalStatusColors = staticCompositionLocalOf { StatusLight }

/** Palette fissa dei colori etichetta, nell'ordine di assegnazione. */
val LabelPalette = listOf(
    "#1E88E5", "#E53935", "#43A047", "#FB8C00", "#8E24AA",
    "#00ACC1", "#6D4C41", "#FDD835", "#3949AB", "#D81B60",
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFF1E88E5)): Color =
    runCatching { Color(0xFF000000L or hex.removePrefix("#").toLong(16)) }.getOrDefault(fallback)
