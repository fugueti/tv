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

val FuguetiOrange = Color(0xFFFF8A3D)
val FuguetiBackground = Color(0xFF0E1116)
val FuguetiSurface = Color(0xFF1A1F27)

private val ColorScheme = darkColorScheme(
    primary = FuguetiOrange,
    onPrimary = Color.Black,
    background = FuguetiBackground,
    onBackground = Color(0xFFE8EAED),
    surface = FuguetiSurface,
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF252B35),
    onSurfaceVariant = Color(0xFFB0B6BF),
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
