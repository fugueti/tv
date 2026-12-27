package app.fugueti.launcher.tv.ui.home

import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import app.fugueti.launcher.tv.ui.theme.FuguetiCard
import app.fugueti.launcher.tv.ui.components.FocusCard
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.data.TvProgram
import app.fugueti.launcher.tv.data.TvRow
import coil3.compose.AsyncImage

/** At 100% (Fugueti > Suggestions > Look > Banner size, Poster size). */
internal val CardHeight = 112.dp
private val RowBleed = 40.dp
/** Narrowest title under a focused card. */
private val TitleMin = 120.dp
/** The screen's edge a title keeps clear of. */
private val TitleMargin = 48.dp

/** Measures the child [amount] wider on each side and shifts it left so it extends into the margin. */
private fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val px = amount.roundToPx()
    val width = constraints.maxWidth + 2 * px
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-px, 0) }
}
private val CardShape = RoundedCornerShape(6.dp)

/** A row's list and its cards' requesters, kept by the home screen so ◀/▶ can go from one row to another. */
class RowFocus {
    val list = LazyListState()
    val first = FocusRequester()
    val cards = mutableMapOf<Long, FocusRequester>()

    /** The requester of [row]'s first or [last] card, once it is on screen: until then null, and the row scrolls to it. */
    fun edge(row: TvRow, last: Boolean): FocusRequester? {
        val at = if (last) row.programs.lastIndex else 0
        if (at < 0) return null
        if (list.layoutInfo.visibleItemsInfo.none { it.index == at }) {
            list.requestScrollToItem(at)
            return null
        }
        return if (at == 0) first else cards[row.programs[at].id]
    }
}

/** The focused card of a row, by id and position. A plain holder: written on focus changes, never read while drawing. */
private class HeldCard {
    var id: Long? = null
    var at = 0
}

/**
 * Channel row (or "Continue watching"). In move-row mode, ▲/▼ move the whole row up/down, OK
 * saves on key-up and Back cancels (through the BackHandler in HomeScreen).
 */
@Composable
fun ChannelRow(
    row: TvRow,
    index: Int,
    moving: Boolean,
    openMenu: Long?,
    onOpen: (TvProgram) -> Unit,
    onOpenMenu: (TvProgram) -> Unit,
    onCloseMenu: () -> Unit,
    menuActions: (TvProgram) -> List<MenuAction>,
    onMoveRow: (Int) -> Unit,
    onDropRow: () -> Unit,
    /** Title of the focused card under the row (Fugueti > Suggestions > Look > Labels). */
    showTitle: Boolean = true,
    /** The row's own title above it (Fugueti > Text & focus > Row titles). */
    rowTitle: Boolean = true,
    /** Card size: 1 is [CardHeight]. */
    cardScale: Float = 1f,
    /** Opacity of the cards without the focus (Fugueti > Suggestions > Look > Card transparency). */
    restAlpha: Float = 1f,
    /** Holding ◀ on the first card opens the quick menu beside the row (like Sony's home, but not on a simple press). */
    onStartMove: () -> Unit = {},
    onHideRow: () -> Unit = {},
    onSettings: () -> Unit = {},
    /** Adds Hide to each card's menu (Continue watching): the card goes away and focus moves to its neighbor. */
    onHideProgram: ((TvProgram) -> Unit)? = null,
    rowFocus: RowFocus,
    /** ◀ pressed (not held) on the first card, and ▶ pressed on the last one. */
    onBefore: () -> Unit = {},
    onAfter: () -> Unit = {},
    titleModifier: Modifier = Modifier,
    rowScroll: RowScroll,
) {
    val firstCard = rowFocus.first
    val listState = rowFocus.list
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // Each card's requester, so focus can land on the neighbor of a hidden card.
    val cardFocus = rowFocus.cards
    var refocusAt by remember { mutableStateOf<Int?>(null) }
    val held = remember { HeldCard() }
    val programs by rememberUpdatedState(row.programs)
    LaunchedEffect(row.programs) {
        val ids = row.programs.mapTo(HashSet()) { it.id }
        cardFocus.keys.retainAll(ids)
        // The app replaced its cards (many rewrite the whole channel) and the focused one, or the one
        // with its menu open, is gone: focus would jump to another row, so it stays at that place here.
        val gone = (held.id ?: openMenu)?.takeIf { it !in ids }
        val at = refocusAt ?: held.at.takeIf { gone != null } ?: return@LaunchedEffect
        refocusAt = null
        if (row.programs.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        // Only now: if the rows change again before this, the next run still finds the card gone.
        if (held.id == gone) held.id = null
        val target = at.coerceAtMost(row.programs.lastIndex)
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) listState.scrollToItem(target)
        (if (target == 0) firstCard else cardFocus[row.programs[target].id]).tryFocus()
    }
    var edgeOpen by remember { mutableStateOf(false) }
    LaunchedEffect(moving) { if (moving) runCatching { firstCard.requestFocus() } }
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(moving, index) { if (moving) bringIntoView.bringIntoView() }
    // Focus entering the row: the whole row (with the title line under the cards) scrolls into view.
    // Requested on the row, not the card, so only the vertical list moves and the row never slides sideways.
    var rowFocused by remember { mutableStateOf(false) }
    // Collected, not a key: as a key each ▲/▼ recomposed the row left and the one entered.
    LaunchedEffect(showTitle) { if (showTitle) snapshotFlow { rowFocused }.collectLatest { if (it) bringIntoView.bringIntoView() } }

    Column(Modifier.bringsRow(rowScroll, index).bringIntoViewRequester(bringIntoView).onFocusChanged { rowFocused = it.hasFocus }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Always while the row moves: it tells which one it is.
        if (rowTitle || moving) Text(
            modifier = titleModifier,
            text = row.title,
            style = homeTextStyle(15),
            color = if (moving) MaterialTheme.colorScheme.primary else HomeTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // The row bleeds into the side margin so the focused card's zoom is not clipped at the
        // ends; contentPadding keeps the cards aligned with the title.
        androidx.compose.foundation.layout.Row {
        if (edgeOpen) QuickMenu(
            listOf(
                // From the first card, focus then steps to the neighboring row.
                QuickAction(app.fugueti.launcher.tv.R.drawable.ic_menu_hide, app.fugueti.launcher.tv.R.string.menu_hide) { firstCard.tryFocus(); edgeOpen = false; onHideRow() },
                QuickAction(app.fugueti.launcher.tv.R.drawable.ic_settings, app.fugueti.launcher.tv.R.string.home_settings) { firstCard.tryFocus(); edgeOpen = false; onSettings() },
                QuickAction(app.fugueti.launcher.tv.R.drawable.ic_menu_move_row, app.fugueti.launcher.tv.R.string.menu_move) { firstCard.tryFocus(); edgeOpen = false; onStartMove() },
            ),
            onClose = { firstCard.tryFocus(); edgeOpen = false },
            onLeave = { edgeOpen = false },
            // Level with the middle of the cards.
            modifier = Modifier.width(quickMenuWidth(3)).padding(top = 12.dp + (CardHeight * cardScale - ButtonSize) / 2),
        )
        LazyRow(
            state = listState,
            // Up or Down into the row always lands on its first card (scrolled back to the start).
            modifier = Modifier.bleedHorizontally(RowBleed).focusProperties {
                onEnter = {
                    if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) {
                        // Redirect: requesting another item here replaces the target of the move.
                        if (listState.firstVisibleItemIndex == 0) runCatching { firstCard.requestFocus() }
                        else {
                            cancelFocusChange()
                            scope.launch { listState.scrollToItem(0); withFrameNanos { }; runCatching { firstCard.requestFocus() } }
                        }
                    }
                }
            },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = RowBleed),
        ) {
            itemsIndexed(row.programs, key = { _, p -> p.id }) { i, program ->
                ProgramCard(
                    program = program,
                    rowMoving = moving,
                    menuOpen = openMenu == program.id,
                    onOpen = { onOpen(program) },
                    onOpenMenu = { onOpenMenu(program) },
                    onCloseMenu = onCloseMenu,
                    menuActions = {
                        val base = menuActions(program)
                        if (onHideProgram == null) base
                        else listOf(MenuAction(app.fugueti.launcher.tv.R.string.menu_hide, app.fugueti.launcher.tv.R.drawable.ic_menu_hide) {
                            if (row.programs.size > 1) {
                                refocusAt = i
                                onHideProgram(program)
                            } else scope.launch {
                                // The whole row goes away: step out of it first, as Hide row does.
                                withFrameNanos { }
                                withFrameNanos { }
                                if (!focusManager.moveFocus(FocusDirection.Up)) focusManager.moveFocus(FocusDirection.Down)
                                onHideProgram(program)
                            }
                        }) + base
                    },
                    onMoveRow = onMoveRow,
                    onDropRow = onDropRow,
                    showTitle = showTitle,
                    cardScale = cardScale,
                    restAlpha = restAlpha,
                    focusRequester = if (i == 0) firstCard else cardFocus.requesterOf(program.id),
                    onLeftEdge = if (i == 0) ({ edgeOpen = true }) else null,
                    onBefore = onBefore,
                    onAfter = if (i == row.programs.lastIndex) onAfter else null,
                    onFocused = { focused ->
                        if (focused) { held.id = program.id; held.at = i }
                        // Kept when the card lost focus by leaving the row's list (see above).
                        else if (held.id == program.id && programs.any { it.id == program.id }) held.id = null
                    },
                )
            }
        }
        }
    }
}

@Composable
private fun ProgramCard(
    program: TvProgram,
    rowMoving: Boolean,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onOpenMenu: () -> Unit,
    onCloseMenu: () -> Unit,
    menuActions: () -> List<MenuAction>,
    onMoveRow: (Int) -> Unit,
    onDropRow: () -> Unit,
    showTitle: Boolean,
    cardScale: Float,
    restAlpha: Float,
    focusRequester: FocusRequester?,
    /** First card only: ◀ held. */
    onLeftEdge: (() -> Unit)?,
    /** First card only: ◀ pressed and released. */
    onBefore: () -> Unit,
    /** Last card only: ▶. */
    onAfter: (() -> Unit)?,
    onFocused: (Boolean) -> Unit,
) {
    val focus = focusRequester ?: remember { FocusRequester() }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    var focused by remember { mutableStateOf(false) }
    val height = CardHeight * cardScale
    val width = (CardHeight * program.aspectRatio).coerceIn(72.dp, 240.dp) * cardScale
    // Plain holder (not state): written on every layout pass while scrolling, read only when the menu opens.
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Plain holder too: ◀ went down on this card and is still held.
    val startPressed = remember { booleanArrayOf(false) }
    // The title shows only when there is no poster (missing or failed). While it loads the card is
    // blank: a successful load then changes no state, so the first pass over a row (dozens of
    // posters arriving) causes no recomposition. The card's own color is the background.
    var failed by remember(program.imageUri) { mutableStateOf(program.imageUri.isNullOrBlank()) }
    val poster: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().then(if (failed && restAlpha < 1f) Modifier.background(FuguetiCard) else Modifier)) {
                if (failed) Text(
                    text = program.title,
                    fontSize = 12.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = ((height - 12.dp) / 24.dp).toInt().coerceIn(1, 3),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(6.dp),
                )
                if (!program.imageUri.isNullOrBlank()) {
                    // Decoded for the card's size: a new size asks for the image again, or it would be blurry.
                    key(cardScale) { AsyncImage(
                        model = program.imageUri,
                        contentDescription = program.title,
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize(),
                    ) }
                }
            }
    }
    Column(Modifier.width(width)) {
    Box {
        FocusCard(
            onClick = { if (!rowMoving) onOpen() },
            onLongClick = { if (!rowMoving) onOpenMenu() },
            modifier = Modifier
                .width(width)
                .height(height)
                .focusRequester(focus)
                .onGloballyPositioned { coords[0] = it }
                .onFocusChanged {
                    if (focused != it.isFocused) onFocused(it.isFocused)
                    focused = it.isFocused
                    if (!it.isFocused) startPressed[0] = false
                }
                .onPreviewKeyEvent { event ->
                    if (!rowMoving) {
                        val start = if (rtl) Key.DirectionRight else Key.DirectionLeft
                        val end = if (rtl) Key.DirectionLeft else Key.DirectionRight
                        // Always consumed: focus search would jump to whatever is above. Held ▶ stops at the row's end.
                        if (onAfter != null && event.key == end) {
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) onAfter()
                            return@onPreviewKeyEvent true
                        }
                        if (onLeftEdge == null || event.key != start) return@onPreviewKeyEvent false
                        // On release, so holding can open the quick menu instead.
                        if (event.type != KeyEventType.KeyDown) {
                            if (startPressed[0]) { startPressed[0] = false; onBefore() }
                        }
                        // Held since it was pressed on this card: ◀ held to run back along the row only stops here.
                        else if (event.nativeKeyEvent.repeatCount == 0) startPressed[0] = true
                        else if (startPressed[0]) { startPressed[0] = false; onLeftEdge() }
                        return@onPreviewKeyEvent true
                    }
                    val down = event.type == KeyEventType.KeyDown
                    when (event.key) {
                        Key.DirectionUp -> { if (down) onMoveRow(-1); true }
                        Key.DirectionDown -> { if (down) onMoveRow(1); true }
                        Key.DirectionLeft, Key.DirectionRight -> true
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> {
                            if (event.type == KeyEventType.KeyUp) onDropRow()
                            true
                        }
                        else -> false
                    }
                },
            shape = CardShape,
            focusedScale = 1.1f,
            borderWidth = 3.dp,
            borderColor = if (rowMoving) MaterialTheme.colorScheme.primary else Color.White,
            // See-through: under the poster the card's color would show as well, so only a card without one has it.
            containerColor = if (restAlpha < 1f) Color.Transparent else FuguetiCard,
            restAlpha = restAlpha,
        ) {
            poster()
        }
        if (menuOpen) {
            AppMenu(
                actions = remember { menuActions() },
                title = program.title,
                anchor = remember { coords[0]?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero },
                anchorShape = CardShape,
                onDismiss = {
                    onCloseMenu()
                    runCatching { focus.requestFocus() }
                },
                anchorContent = poster,
            )
        }
    }
        if (showTitle) CardTitle(program.title, width) { focused && !menuOpen }
    }
}

/**
 * Title of the focused card under it (a line kept for every card, so rows never shift). [shown] is read
 * here only: a focus move recomposes the two titles, not their cards.
 */
@Composable
private fun CardTitle(title: String, cardWidth: Dp, shown: () -> Boolean) {
    // Not while its menu is open: the menu shows the title right there.
    val on = shown()
    Text(
        text = if (on) title else "",
        style = homeTextStyle(13),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // Too long for the card (YouTube videos): it scrolls once, after a moment: each turn draws the
        // screen nonstop (most of a core on a slow TV). A title that fits never moves.
        // Posters and small cards are too narrow to read a title in: it takes some of the empty space beside it.
        modifier = Modifier.padding(top = 14.dp)
            .besideCard(maxOf(cardWidth, TitleMin * LocalHomeTextScale.current), on).then(
            if (on) Modifier.basicMarquee(iterations = 1, initialDelayMillis = 1_000, velocity = 40.dp) else Modifier,
        ),
    )
}

/**
 * Up to [width] wide, maybe more than its card: from the card's start, moved back as far as needed to end on
 * the screen. Only the [shown] one looks at where it is: the rest are empty.
 */
@Composable
private fun Modifier.besideCard(width: Dp, shown: Boolean): Modifier {
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
    return layout { measurable, constraints ->
        val card = constraints.maxWidth
        // No wider than its text, so a short one stays under its card at the screen's edge.
        val w = measurable.maxIntrinsicWidth(constraints.maxHeight).coerceIn(card, maxOf(card, width.roundToPx()))
        val title = measurable.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w))
        val margin = TitleMargin.roundToPx()
        layout(card, title.height) {
            val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
            val from = if (rtl) card - w else 0
            val left = if (shown && w > card) coordinates?.positionInWindow()?.x?.toInt() else null
            title.place(if (left == null) from else (left + from).coerceAtMost(window - margin - w).coerceAtLeast(margin) - left, 0)
        }
    }
}
