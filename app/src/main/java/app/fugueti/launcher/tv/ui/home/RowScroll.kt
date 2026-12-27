package app.fugueti.launcher.tv.ui.home

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import app.fugueti.launcher.tv.ui.components.fullMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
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
    /** How far down what comes before row [index] (the row above, or "Apps") is from the line under the top bar; null if unknown. rowTop: the row's own place in the grid, if known. */
    private val above: (index: Int, rowTop: Float?) -> Float?,
    /** The line under the top bar, when row [index] or the one above has cards larger than usual; null: TV's usual place. */
    private val underBar: (index: Int) -> Float?,
    /** Where row [index] is from the grid's top edge while it is composed off screen; null: on screen. */
    private val offScreen: (index: Int) -> Float?,
    /** The grid's height on screen. */
    private val screen: () -> Int,
    /** Leaving the spotlight: slower, so its text is seen fading. */
    private val soft: () -> Boolean,
) {
    private val motion = scope.fullMotion()
    private var job: Job? = null
    private var left = 0f
    private var velocity = 0f
    /** Going back to the top: until it is there, a late request from the row just left must not undo it. */
    private var toTop: Job? = null
    private var toLine: Job? = null

    /** Where each grid item on screen is while the grid is at its very top, by item number. */
    private var atTop = emptyMap<Int, Int>()

    /** To be called at rest too: the last chance before a scroll is [bring]. */
    fun noteTop() {
        if (grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0) atTop = grid.layoutInfo.visibleItemsInfo.associate { it.index to it.offset.y }
    }

    /** How far the grid is from its top; null if unknown. */
    private fun fromTop(): Float? = grid.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item -> atTop[item.index]?.let { (it - item.offset.y).toFloat() } }

    /** Focus entered a row that scrolls into view by itself. */
    fun enter() { toTop?.cancel(); toLine?.cancel() }

    /** Back to the very top (the spotlight or the first apps), over any scroll to a row still running. */
    fun toTop(animate: Boolean) {
        job?.cancel()
        toTop?.cancel()
        toLine?.cancel()
        toTop = scope.launch(motion) {
            // The grid's own scroll to the tile that got focus (just above the screen) can interrupt this
            // one: it starts over, or the spotlight would stay away.
            for (attempt in 1..TOP_ATTEMPTS) {
                try {
                    // Compose's own animateScrollToItem does not know the distance to an item off screen and
                    // aims far past it: it was there in two frames.
                    if (animate) fromTop()?.let { if (it > 0f) run(-it, 0f, spring(stiffness = NORMAL, visibilityThreshold = THERE)) } ?: grid.animateScrollToItem(0)
                    if (grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0) grid.scrollToItem(0)
                    break
                } catch (e: CancellationException) {
                    // Canceled itself (focus went elsewhere): over.
                    ensureActive()
                    if (attempt == TOP_ATTEMPTS) throw e
                }
            }
            // Requests made in the frame focus moved arrive up to one later.
            repeat(2) { withFrameNanos { } }
        }
    }

    /** Nothing to do for a row that is (or, once the current scroll ends, will be) whole on screen. */
    fun bring(row: LayoutCoordinates, index: Int) {
        if (toTop?.isActive == true) return
        if (job?.isActive != true) noteTop()
        val running = job?.isActive == true
        val ahead = if (running) left else 0f
        val top = (offScreen(index) ?: (row.positionInWindow().y - gridTop())) - ahead
        val height = row.size.height.toFloat()
        val view = screen().toFloat()
        if (top >= 0f && top + height <= view) return
        // First choice: the row above (or every line of apps) whole too, right under the top bar.
        // Otherwise TV's usual 30 % down; large cards go right under the bar, as the row above would
        // be mostly gone and leave a hole there.
        val whole = above(index, top + ahead)?.minus(ahead)?.takeIf { top - it >= 0f && top - it + height <= view }
        val distance = ahead + (whole ?: (if (index > 0) underBar(index) else null)?.let { top - it } ?: pivot.calculateScrollDistance(top, height, view))
        val speed = if (running) velocity else 0f
        val spec: AnimationSpec<Float> = spring(stiffness = if (soft()) SOFT else NORMAL, visibilityThreshold = THERE)
        job?.cancel()
        left = distance
        job = scope.launch(motion) {
            run(distance, speed, spec)
            // The spotlight closing (or the clock shrinking) meanwhile moved the goal: land on it.
            if (whole != null) above(index, null)?.takeIf { abs(it) > 1f }?.let { run(it, 0f, spring(stiffness = NORMAL, visibilityThreshold = THERE)) }
        }
    }

    /**
     * ▲ from the first row to the apps. Pressed in the middle of a scroll, the line of apps could stay cut
     * under the top bar: once all is still it comes down whole. [top]: how far down from there it is; null if unknown.
     */
    fun showLine(top: () -> Float?) {
        toLine?.cancel()
        toLine = scope.launch(motion) {
            // Focus moves in the next frames, and the scroll that was running ends.
            repeat(2) { withFrameNanos { } }
            snapshotFlow { grid.isScrollInProgress }.first { !it }
            top()?.takeIf { it < -1f }?.let { run(it, 0f, spring(stiffness = NORMAL, visibilityThreshold = THERE)) }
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
        const val TOP_ATTEMPTS = 3
        /** Closer than this (px) it is there: a spring's last pixel takes as long as the rest. */
        const val THERE = 0.5f
        /** About 300 ms. Compose's own for focus scrolling (1500) is over in half of that: seven frames, seen as a jump. */
        const val NORMAL = 260f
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
