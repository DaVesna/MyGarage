package it.davide.mygarage.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import it.davide.mygarage.R

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

val BarlowSemiCondensed = FontFamily(
    Font(R.font.barlow_semicondensed_medium, FontWeight.Medium),
    Font(R.font.barlow_semicondensed_semibold, FontWeight.SemiBold),
)

private val base = Typography()

private fun TextStyle.barlow(weight: FontWeight? = null) =
    copy(fontFamily = Barlow, fontWeight = weight ?: fontWeight)

private fun TextStyle.condensed() =
    copy(fontFamily = BarlowSemiCondensed, fontWeight = FontWeight.SemiBold)

val SobrioTypography = Typography(
    displayLarge = base.displayLarge.barlow(),
    displayMedium = base.displayMedium.barlow(),
    displaySmall = base.displaySmall.barlow(),
    headlineLarge = base.headlineLarge.barlow(FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.barlow(FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.barlow(FontWeight.SemiBold),
    titleLarge = base.titleLarge.barlow(FontWeight.SemiBold),
    titleMedium = base.titleMedium.barlow(FontWeight.SemiBold),
    titleSmall = base.titleSmall.barlow(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.barlow(),
    bodyMedium = base.bodyMedium.barlow(),
    bodySmall = base.bodySmall.barlow(),
    labelLarge = base.labelLarge.barlow(FontWeight.SemiBold),
    labelMedium = base.labelMedium.barlow(FontWeight.Medium),
    labelSmall = base.labelSmall.barlow(FontWeight.Medium),
)

val SportivoTypography = SobrioTypography.copy(
    displayLarge = base.displayLarge.condensed(),
    displayMedium = base.displayMedium.condensed(),
    displaySmall = base.displaySmall.condensed(),
    headlineLarge = base.headlineLarge.condensed(),
    headlineMedium = base.headlineMedium.condensed(),
    headlineSmall = base.headlineSmall.condensed(),
    titleLarge = base.titleLarge.condensed(),
    titleMedium = base.titleMedium.condensed(),
    titleSmall = base.titleSmall.condensed(),
)

/** Cifre tabulari, per incolonnare i numeri in tabelle e statistiche. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
