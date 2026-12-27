package app.fugueti.launcher.tv.ui.components

import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.CoroutineScope

/**
 * For the motions that follow the remote (scrolling, the focus zoom): never faster than designed. Many TV
 * owners set the system's animation scale to 0.5x; a scroll then took two or three frames, and looked
 * like a jump. Animations turned off (0) stay off.
 */
internal fun CoroutineScope.fullMotion(): MotionDurationScale {
    val system = coroutineContext[MotionDurationScale]
    return object : MotionDurationScale {
        override val scaleFactor: Float get() = system?.scaleFactor?.let { if (it == 0f) 0f else maxOf(1f, it) } ?: 1f
    }
}
