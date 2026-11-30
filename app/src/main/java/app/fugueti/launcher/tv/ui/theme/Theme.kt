package app.fugueti.launcher.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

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

@Composable
fun FuguetiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ColorScheme, content = content)
}
