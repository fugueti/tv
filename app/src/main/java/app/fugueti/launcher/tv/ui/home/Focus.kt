package app.fugueti.launcher.tv.ui.home

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** requestFocus() that reports every failure as false: the target may be missing or not composed. */
internal fun FocusRequester?.tryFocus(): Boolean = runCatching { this?.requestFocus() == true }.getOrDefault(false)

/** The requester kept for [key], made on first use. */
internal fun <K> MutableMap<K, FocusRequester>.requesterOf(key: K): FocusRequester = getOrPut(key) { FocusRequester() }

/** Whether grid item [index] is on screen, at least in part. */
internal fun LazyGridState.isOnScreen(index: Int) = layoutInfo.visibleItemsInfo.any { it.index == index }

/**
 * Focuses [target], first scrolling grid item [item] (-1: known to be on screen) into view when it
 * is off screen, and retrying while it is being composed. Off screen, requestFocus() either fails (not
 * composed) or, on an item composed ahead of time, takes the focus without scrolling to it.
 */
internal suspend fun LazyGridState.focusItem(item: Int, target: () -> FocusRequester?): Boolean {
    if (item < 0 || isOnScreen(item)) {
        if (target().tryFocus()) return true
    } else try {
        // Mid-screen, so its neighbors stay in view.
        animateScrollToItem(item, -layoutInfo.viewportSize.height / 2)
    } catch (e: CancellationException) {
        // Another scroll took over: only this coroutine's own cancellation stops the retries.
        currentCoroutineContext().ensureActive()
    }
    repeat(FOCUS_RETRY_FRAMES) {
        withFrameNanos { }
        if (target().tryFocus()) return true
    }
    return false
}

private const val FOCUS_RETRY_FRAMES = 10
