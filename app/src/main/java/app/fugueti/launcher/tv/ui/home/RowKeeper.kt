package app.fugueti.launcher.tv.ui.home

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the suggestion rows around the ones on screen composed, and composes the next ones while
 * nothing moves. Building a row of posters takes over 100 ms on a slow TV: done when ▼ asked for the
 * row, the screen froze in the middle of the scroll.
 */
@Stable
internal class RowKeeper(private val grid: LazyGridState) {
    /** Rows (by number, not grid item; what comes right before them counts down from -1) kept composed once they have been. */
    private var kept by mutableStateOf(IntRange.EMPTY)
    /** How far past the screen's bottom the grid is laid out now, in px: only while a row is being prepared. */
    private var ahead by mutableIntStateOf(0)
    /** The same, as of the last layout. Not state: it goes with the grid's layoutInfo, which is. */
    private var laidAhead = 0

    /** The screen's bottom edge in the grid, whatever is being prepared below it. */
    val bottom: Int get() = grid.layoutInfo.viewportEndOffset - laidAhead

    fun keeps(row: Int) = row in kept

    /** Height of each row's grid item, by its key: the grid only tells it of the ones on screen. */
    private val heights = mutableMapOf<String, Int>()
    fun height(key: String): Int? = heights[key]

    /**
     * Where row [index] of [keys] is in the grid (as its layoutInfo counts), when it is composed but off
     * screen; null if it is on screen or unknown. Counted from the rows on screen: the grid does not
     * move the ones it keeps on every scrolled pixel, so their own position is an old one.
     */
    fun offScreenTop(index: Int, keys: List<String>): Int? {
        val info = grid.layoutInfo
        val seen = info.visibleItemsInfo.mapNotNull { item -> keys.indexOf(item.key).takeIf { it >= 0 }?.let { it to item.offset.y } }
        if (seen.isEmpty() || seen.any { it.first == index }) return null
        val (from, top) = if (index > seen.last().first) seen.last() else seen.first()
        var distance = 0
        for (i in minOf(from, index) until maxOf(from, index)) distance += (heights[keys[i]] ?: return null) + info.mainAxisItemSpacing
        return if (index > from) top + distance else top - distance
    }

    /** The screen's height, whatever is being prepared below it. */
    val screen: Int get() = grid.layoutInfo.viewportSize.height - laidAhead
    fun measured(key: String) = Modifier.onSizeChanged { heights[key] = it.height }

    /** False from leaving the home screen until a moment after coming back. */
    var settled by mutableStateOf(true)
        private set

    /**
     * For the grid item [key]: Android drops everything drawn when the screen is left, so coming back
     * draws it all again. The rows kept off screen wait until the first frame is out.
     */
    fun drawLater(key: String) = Modifier.drawWithContent {
        if (settled || Snapshot.withoutReadObservation { grid.layoutInfo.visibleItemsInfo.any { it.key == key } }) drawContent()
    }

    /** While the home screen is on; cancelled on leaving it. */
    suspend fun onScreen() {
        try {
            // A scroll brings them in: no more waiting.
            withTimeoutOrNull(RETURN_MS) { snapshotFlow { grid.isScrollInProgress }.first { it } }
            settled = true
            awaitCancellation()
        } finally {
            settled = false
        }
    }

    val modifier = Modifier.layout { measurable, constraints ->
        laidAhead = ahead
        val height = constraints.maxHeight + laidAhead
        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
    }

    /** [rows]: the grid items that are suggestion rows, now. [before]: how many right before them can be kept too (apps). */
    suspend fun run(rows: () -> IntRange, before: () -> Int) = coroutineScope {
        launch {
            snapshotFlow { if (ahead > 0) null else rows().let { keptAround(grid.firstVisibleItemIndex - it.first, lastOnScreen() - it.first, it.count(), before()) } }
                .collect { if (it != null) kept = it }
        }
        snapshotFlow { Triple(grid.isScrollInProgress, grid.firstVisibleItemIndex, rows()) }.collectLatest { (scrolling) ->
            if (scrolling) return@collectLatest
            delay(SETTLE_MS)
            try {
                repeat(ROWS_AHEAD) { if (!prepareNext(rows())) return@collectLatest }
            } finally {
                ahead = 0
            }
        }
    }

    private fun lastOnScreen() = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1

    /** Lays the grid out just far enough for the row after the last one to be composed; it then stays (see [KeepRow]). */
    private suspend fun prepareNext(rows: IntRange): Boolean {
        val info = grid.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return false
        if (last.index + 1 !in rows) return false
        // One pixel of it is enough, and the grid never runs out of content: that would scroll it.
        ahead = maxOf(0, last.offset.y + last.size.height + info.mainAxisItemSpacing + 1 - bottom)
        // Composed in the next frame, pinned by its effect.
        repeat(2) { withFrameNanos { } }
        return true
    }

    private companion object {
        /** After the last movement: past the focus zoom. */
        const val SETTLE_MS = 250L
        const val RETURN_MS = 500L
        /** ▼▼▼ in a row finds them ready, and the one after: the grid builds it ahead by itself, in the middle of the scroll. */
        const val ROWS_AHEAD = 4
    }
}

/**
 * Rows kept above and below the ones on screen: more than are prepared, so going a couple of rows up
 * and back down does not drop and build them again.
 */
internal const val ROWS_KEPT = 7

/**
 * The rows to keep, of [count], with [first]..[last] on screen (counted from the first row, so what comes
 * before the rows is negative). None when something else (lines of apps) lies between them and the screen:
 * the grid lays kept items right after the visible ones, and ▼ would skip what is in the gap.
 * With all the rows above kept, so are the [before] items ahead of them: the lines of apps ▲ goes back to.
 */
internal fun keptAround(first: Int, last: Int, count: Int, before: Int = 0): IntRange =
    if (count == 0 || last < -1 || first > count) IntRange.EMPTY
    else (if (first <= ROWS_KEPT) -before else first - ROWS_KEPT)..minOf(count - 1, last + ROWS_KEPT)

/** Lines of apps kept above the rows. */
private const val APP_LINES_KEPT = 3

/**
 * How many of the last [items] apps to keep: whole lines, or ▲ into one with only its last tiles composed
 * would land on another column.
 */
internal fun appsToKeep(items: Int, columns: Int): Int =
    items - maxOf(0, (items + columns - 1) / columns - APP_LINES_KEPT) * columns

/** Inside the grid item of row number [row] (negative: before the rows): keeps it composed off screen while [keeper] wants it. */
@Composable
internal fun KeepRow(keeper: RowKeeper, row: Int) {
    val keep by remember(keeper, row) { derivedStateOf { keeper.keeps(row) } }
    val container = LocalPinnableContainer.current
    if (keep && container != null) DisposableEffect(container) {
        val pin = container.pin()
        onDispose { pin.release() }
    }
}
