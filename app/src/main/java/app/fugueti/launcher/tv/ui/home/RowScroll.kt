package app.fugueti.launcher.tv.ui.home

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Scrolls the home screen to the suggestion row that gets focus. Left to Compose, the focused card
 * and its whole row each asked for a different position, and which one won depended on the frames
 * drawn: the screen stopped at another height every time, sometimes slicing a title under the bar.
 */
@Stable
class RowScroll(
    private val scope: CoroutineScope,
    private val grid: LazyGridState,
    private val pivot: BringIntoViewSpec,
    /** The grid's top edge in the window. */
    private val gridTop: () -> Float,
    /** How far down what comes before row [index] (the row above, or "Apps") is from the line under the top bar; null if unknown. */
    private val above: (index: Int) -> Float?,
    /** The line under the top bar, when row [index] or the one above has cards larger than usual; null: TV's usual place. */
    private val underBar: (index: Int) -> Float?,
    /** Leaving the spotlight: slower, so its text is seen fading. */
    private val soft: () -> Boolean,
) {
    private var job: Job? = null
    private var left = 0f
    private var velocity = 0f
    /** Going back to the top: until it is there, a late request from the row just left must not undo it. */
    private var toTop: Job? = null

    /** Focus entered a row that scrolls into view by itself. */
    fun enter() { toTop?.cancel() }

    /** Back to the very top (the spotlight or the first apps), over any scroll to a row still running. */
    fun toTop(animate: Boolean) {
        job?.cancel()
        toTop?.cancel()
        toTop = scope.launch {
            if (animate) grid.animateScrollToItem(0) else grid.scrollToItem(0)
            // Requests made in the frame focus moved arrive up to one later.
            repeat(2) { withFrameNanos { } }
        }
    }

    /** Nothing to do for a row that is (or, once the current scroll ends, will be) whole on screen. */
    fun bring(row: LayoutCoordinates, index: Int) {
        if (toTop?.isActive == true) return
        val running = job?.isActive == true
        val ahead = if (running) left else 0f
        val top = row.positionInWindow().y - gridTop() - ahead
        val height = row.size.height.toFloat()
        val view = grid.layoutInfo.viewportSize.height.toFloat()
        if (top >= 0f && top + height <= view) return
        // First choice: the row above (or every line of apps) whole too, right under the top bar.
        // Otherwise TV's usual 30 % down; large cards go right under the bar, as the row above would
        // be mostly gone and leave a hole there.
        val whole = above(index)?.minus(ahead)?.takeIf { top - it >= 0f && top - it + height <= view }
        val distance = ahead + (whole ?: (if (index > 0) underBar(index) else null)?.let { top - it } ?: pivot.calculateScrollDistance(top, height, view))
        val speed = if (running) velocity else 0f
        val spec: AnimationSpec<Float> = if (soft()) spring(stiffness = SOFT) else spring(stiffness = NORMAL)
        job?.cancel()
        left = distance
        job = scope.launch {
            run(distance, speed, spec)
            // The spotlight closing (or the clock shrinking) meanwhile moved the goal: land on it.
            if (whole != null) above(index)?.takeIf { abs(it) > 1f }?.let { run(it, 0f, spring(stiffness = NORMAL)) }
        }
    }

    private suspend fun run(distance: Float, speed: Float, spec: AnimationSpec<Float>) {
        left = distance
        grid.scroll {
            var done = 0f
            animate(0f, distance, speed, spec) { value, v ->
                scrollBy(value - done)
                done = value
                left = distance - value
                velocity = v
            }
        }
    }

    private companion object {
        const val SOFT = 170f
        /** Compose's own for focus scrolling. */
        const val NORMAL = 1500f
    }
}

/** Requests to show anything inside this row scroll to the whole row, through [scroll]. */
internal fun Modifier.bringsRow(scroll: RowScroll, index: Int): Modifier = this then BringsRowElement(scroll, index)

private data class BringsRowElement(val scroll: RowScroll, val index: Int) : ModifierNodeElement<BringsRowNode>() {
    override fun create() = BringsRowNode(scroll, index)
    override fun update(node: BringsRowNode) { node.scroll = scroll; node.index = index }
}

private class BringsRowNode(var scroll: RowScroll, var index: Int) : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        if (isAttached) scroll.bring(requireLayoutCoordinates(), index)
    }
}
