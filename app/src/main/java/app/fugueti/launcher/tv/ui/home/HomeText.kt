package app.fugueti.launcher.tv.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import kotlin.math.roundToInt

/** Size of the home screen's names and titles: 1 is 100% (Fugueti > Text & focus > Text size). */
val LocalHomeTextScale = staticCompositionLocalOf { 1f }

/** A line of a name or a title at 100%, whatever its font size. */
private val HomeLine = 24.dp

/** How much taller (or shorter) than at 100% such a line is. */
internal fun homeLineGrowth(scale: Float): Dp = HomeLine * (scale - 1f)

/** "Apps" and the rows' titles: quieter than the names. */
internal val HomeTitleColor = Color.White.copy(alpha = 0.85f)

/** One line, [HomeLine] tall, with its letters at the same height with or without a "…" (which has a font of its own). */
@Composable
internal fun Modifier.homeNameLine(size: Int): Modifier {
    val scale = LocalHomeTextScale.current
    return layout { measurable, constraints ->
        val p = measurable.measure(constraints)
        val line = (HomeLine * scale).roundToPx()
        val baseline = p[FirstBaseline]
        layout(p.width, line) {
            p.place(0, if (baseline == AlignmentLine.Unspecified) 0 else (line / 2f + (size * scale).sp.toPx() * 0.36f).roundToInt() - baseline)
        }
    }
}

/** Names and titles over the wallpaper, [size] sp at 100%: a soft shadow keeps white readable on light pictures. */
@Composable
internal fun homeTextStyle(size: Int): TextStyle {
    val scale = LocalHomeTextScale.current
    val shadow = with(LocalDensity.current) { Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1.dp.toPx()), 4.dp.toPx()) }
    return LocalTextStyle.current.copy(fontSize = (size * scale).sp, lineHeight = (HomeLine.value * scale).sp, shadow = shadow)
}
