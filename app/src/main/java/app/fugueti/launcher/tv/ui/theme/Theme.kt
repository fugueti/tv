package app.fugueti.launcher.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import app.fugueti.launcher.tv.R

// Palette from the Fugueti logo (fugueti-launcher art/icon): ink outline, teal window, orange
// exhaust. On the dark TV UI the accent is a light tint of the window teal; the neutrals have no hue, so they
// go with any wallpaper.
/** Text on light surfaces. */
val FuguetiInk = Color(0xFF1A1A1A)
/** Rocket window. On dark backgrounds use [FuguetiTealLight]; this one on light surfaces. */
val FuguetiTeal = Color(0xFF00838F)
/** Accent (Teal 300): checks, switches, selection, profile. 10:1 on the panels. */
val FuguetiTealLight = Color(0xFF5FD3DE)
/** Exhaust glow: occasional highlights only. */
val FuguetiFlame = Color(0xFFFF9800)
/** Focused rows, menus and the search pill. */
val FuguetiLight = Color(0xFFF1F1F1)
val FuguetiBackground = Color(0xFF060F18)
/** Dialogs. */
val FuguetiPanel = Color(0xFF1E1E1E)
/** Keys, tiles and cards without a picture. */
val FuguetiCard = Color(0xFF262626)
/** [FuguetiCard] with the focus, where the white border shows it. */
val FuguetiBorder = Color(0xFF3A3A3A)

private val ColorScheme = darkColorScheme(
    primary = FuguetiTealLight,
    onPrimary = FuguetiInk,
    secondary = FuguetiFlame,
    onSecondary = FuguetiInk,
    background = FuguetiBackground,
    onBackground = FuguetiLight,
    surface = FuguetiPanel,
    onSurface = FuguetiLight,
    surfaceVariant = FuguetiCard,
    onSurfaceVariant = Color(0xFFA6A6A6),
    inverseSurface = FuguetiLight,
    inverseOnSurface = FuguetiInk,
    border = FuguetiBorder,
)

/**
 * Google Sans Flex (variable, SIL OFL 1.1), the same font as the Fugueti Launcher. One instance per
 * weight so FontWeight.Thin (clock) … Bold all use the real axis value.
 */
@OptIn(ExperimentalTextApi::class)
val FuguetiFont = FontFamily(
    listOf(100, 200, 300, 400, 500, 600, 700).map { w ->
        Font(R.font.google_sans_flex, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

private fun TextStyle.fugueti() = copy(fontFamily = FuguetiFont)

private val FuguetiTypography = Typography().run {
    copy(
        displayLarge = displayLarge.fugueti(), displayMedium = displayMedium.fugueti(), displaySmall = displaySmall.fugueti(),
        headlineLarge = headlineLarge.fugueti(), headlineMedium = headlineMedium.fugueti(), headlineSmall = headlineSmall.fugueti(),
        titleLarge = titleLarge.fugueti(), titleMedium = titleMedium.fugueti(), titleSmall = titleSmall.fugueti(),
        bodyLarge = bodyLarge.fugueti(), bodyMedium = bodyMedium.fugueti(), bodySmall = bodySmall.fugueti(),
        labelLarge = labelLarge.fugueti(), labelMedium = labelMedium.fugueti(), labelSmall = labelSmall.fugueti(),
    )
}

@Composable
fun FuguetiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ColorScheme, typography = FuguetiTypography, content = content)
}
