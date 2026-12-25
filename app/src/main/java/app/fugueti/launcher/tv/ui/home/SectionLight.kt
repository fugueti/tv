package app.fugueti.launcher.tv.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The part of the home screen in use (the apps, one row) stays bright and the others are dimmed, so it
 * shows from the sofa where the focus is (Fugueti > Text & focus, off by default). Only drawing reads it: a focus move recomposes nothing.
 */
@Stable
internal class SectionLight(private val scope: CoroutineScope, private var current: String, val on: Boolean) {
    private val levels = mutableMapOf<String, Animatable<Float, *>>()

    private fun rest(key: String) = if (key == current) 1f else SECTION_DIM
    private fun level(key: String) = levels.getOrPut(key) { Animatable(rest(key)) }

    fun alpha(key: String): Float = level(key).value

    /** The section in use, to carry on from when the setting changes. */
    val section: String get() = current

    /** Never on losing the focus: an open menu holds it meanwhile. */
    fun focus(key: String) {
        if (key == current) return
        current = key
        levels.forEach { (k, level) -> if (level.targetValue != rest(k)) scope.launch { level.animateTo(rest(k), tween(SECTION_FADE_MS)) } }
    }
}

/** Part of section [key]: lit with the focus anywhere in the section. [atRest] is how see-through its items already are. */
internal fun Modifier.section(light: SectionLight, key: String, atRest: Float = 1f): Modifier =
    onFocusChanged { if (it.hasFocus) light.focus(key) }.then(if (!light.on) Modifier else Modifier.graphicsLayer {
        // Apps made see-through in the settings are not dimmed twice.
        alpha = (light.alpha(key) / atRest).coerceAtMost(1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    })

/** For a solid part (a row's title) of a [section] with see-through items: takes the dimming they were spared. */
internal fun Modifier.sectionSolid(light: SectionLight, key: String, atRest: Float): Modifier =
    if (!light.on || atRest == 1f) this else graphicsLayer {
        val level = light.alpha(key)
        alpha = level / (level / atRest).coerceAtMost(1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }

private const val SECTION_DIM = 0.55f
private const val SECTION_FADE_MS = 200
