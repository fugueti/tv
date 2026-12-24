package app.fugueti.launcher.tv.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * "I See Stars Live": the default wallpaper ("I See Stars" by haven1, Fedora 30, CC0 1.0) with the
 * sky following the local time (dawn, day, dusk, night). Nothing animates: the colored artwork is
 * baked into a bitmap every couple of minutes, so it costs the same as a still picture on slow TVs.
 * (Twinkling stars, ISS passes and SpaceX launches were tried and dropped: too heavy for TVs.)
 */

private const val ART_W = 2000f
private const val ART_H = 1125f


private fun smooth(a: Float, b: Float, v: Float): Float {
    val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Sky amounts for an hour of the day (0–24): night (0 day … 1 night), dawn and dusk glows. */
private data class Phase(val night: Float, val dawn: Float, val dusk: Float)

private fun phase(h: Float): Phase {
    val night = max(1 - smooth(5f, 6.6f, h), smooth(17.4f, 19.2f, h))
    val dawn = exp(-((h - 6f) * (h - 6f)) / 0.7f)
    val dusk = exp(-((h - 18.1f) * (h - 18.1f)) / 0.9f)
    return Phase(night, dawn, dusk)
}

/** The same number while the sky keeps its colors (to 1%); it changes every 2 min at most. */
internal fun skyStep(hour: Float): Int {
    val (night, dawn, dusk) = phase((hour * 60).toInt() / 2 * 2 / 60f)
    fun percent(v: Float) = (v * 100).roundToInt()
    return (percent(night) * 101 + percent(dawn)) * 101 + percent(dusk)
}

/** Hour of the day (0–24) for the sky, refreshed every 30 s; [override] pins it (debug). */
@Composable
fun rememberSkyHour(override: Float?): Float {
    val hour by produceState(override ?: clockHour(), override) {
        while (true) {
            value = override ?: clockHour()
            delay(30_000)
        }
    }
    return hour
}

private fun clockHour(): Float = LocalTime.now().let { it.hour + it.minute / 60f + it.second / 3600f }

/**
 * The artwork with the day/night colors, baked into a bitmap whenever the sky changes (every
 * 2 min at most) instead of blending full-screen veils on every frame, which slow TVs cannot afford.
 * Null until [base] is decoded; [base] itself is returned while the first bake runs.
 */
@Composable
fun rememberLiveSky(base: ImageBitmap?, hour: Float): ImageBitmap? {
    // Only when the colors visibly change: most of the day and of the night they do not.
    val step = skyStep(hour)
    val baked by produceState<ImageBitmap?>(null, base, step) {
        if (base != null) value = withContext(Dispatchers.Default) { bake(base, hour) }
    }
    return baked ?: base
}

private fun bake(base: ImageBitmap, hour: Float): ImageBitmap {
    val out = ImageBitmap(base.width, base.height)
    val canvas = androidx.compose.ui.graphics.Canvas(out)
    val size = Size(base.width.toFloat(), base.height.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, size) {
        drawImage(base)
        drawSkyColors(hour)
    }
    return out
}

/** Day, dawn (pink), dusk (orange) and night veils over the artwork. */
private fun DrawScope.drawSkyColors(hour: Float) {
    val (night, dawn, dusk) = phase(hour)
    val day = (1 - night) * (1 - max(dawn, dusk))
    // Day: sky slightly brighter.
    if (day > 0.01f) drawRect(
        Brush.verticalGradient(
            0f to Color(120, 170, 220).copy(alpha = 0.18f * day),
            0.7f to Color.White.copy(alpha = 0.06f * day),
            1f to Color.Transparent,
        ),
        blendMode = BlendMode.Screen,
    )
    // Dawn: lilac on top fading into a rosy horizon.
    if (dawn > 0.01f) {
        drawRect(
            Brush.verticalGradient(
                0f to Color(120, 70, 150).copy(alpha = 0.5f * dawn),
                0.45f to Color(245, 130, 175).copy(alpha = 0.55f * dawn),
                0.75f to Color(255, 165, 190).copy(alpha = 0.7f * dawn),
                1f to Color(240, 150, 170).copy(alpha = 0.3f * dawn),
            ),
            blendMode = BlendMode.Overlay,
        )
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.55f to Color(250, 150, 190).copy(alpha = 0.22f * dawn),
                0.8f to Color(255, 170, 195).copy(alpha = 0.32f * dawn),
                1f to Color(230, 140, 170).copy(alpha = 0.2f * dawn),
            ),
        )
    }
    // Dusk: purple on top, strong orange horizon.
    if (dusk > 0.01f) {
        drawRect(
            Brush.verticalGradient(
                0f to Color(100, 45, 110).copy(alpha = 0.5f * dusk),
                0.45f to Color(255, 115, 45).copy(alpha = 0.6f * dusk),
                0.75f to Color(255, 135, 25).copy(alpha = 0.85f * dusk),
                1f to Color(255, 115, 30).copy(alpha = 0.45f * dusk),
            ),
            blendMode = BlendMode.Overlay,
        )
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.5f to Color(255, 120, 50).copy(alpha = 0.22f * dusk),
                0.78f to Color(255, 140, 40).copy(alpha = 0.38f * dusk),
                1f to Color(230, 100, 40).copy(alpha = 0.25f * dusk),
            ),
        )
    }
    // Night: deep navy, strongest at the top; held back while the dawn/dusk glow is strong.
    val dark = night * (1 - 0.7f * max(dawn, dusk))
    if (dark > 0.01f) drawRect(
        Brush.verticalGradient(
            0f to Color(4, 7, 26).copy(alpha = 0.95f * dark),
            0.6f to Color(10, 18, 50).copy(alpha = 0.85f * dark),
            0.82f to Color(18, 26, 54).copy(alpha = 0.78f * dark),
            1f to Color(8, 10, 22).copy(alpha = 0.8f * dark),
        ),
        blendMode = BlendMode.Multiply,
    )
}
