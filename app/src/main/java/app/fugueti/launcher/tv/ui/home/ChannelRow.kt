package app.fugueti.launcher.tv.ui.home

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import app.fugueti.launcher.tv.ui.components.FocusCard
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.data.TvProgram
import app.fugueti.launcher.tv.data.TvRow
import coil3.compose.AsyncImage

private val CardHeight = 112.dp
private val RowBleed = 40.dp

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
    /** Title of the focused card under the row (Fugueti > Suggestions > Rows > Card titles). */
    showTitle: Boolean = true,
    /** Holding ◀ on the first card opens Move / Hide beside the row (like Sony's home, but not on a simple press). */
    onStartMove: () -> Unit = {},
    onHideRow: () -> Unit = {},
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
    val moveButton = remember { FocusRequester() }
    LaunchedEffect(edgeOpen) { if (edgeOpen) runCatching { moveButton.requestFocus() } }
    LaunchedEffect(moving) { if (moving) runCatching { firstCard.requestFocus() } }
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(moving, index) { if (moving) bringIntoView.bringIntoView() }
    // Focus entering the row: the whole row (with the title line under the cards) scrolls into view.
    // Requested on the row, not the card, so only the vertical list moves and the row never slides sideways.
    var rowFocused by remember { mutableStateOf(false) }
    LaunchedEffect(rowFocused, showTitle) { if (rowFocused && showTitle) bringIntoView.bringIntoView() }

    Column(Modifier.bringsRow(rowScroll, index).bringIntoViewRequester(bringIntoView).onFocusChanged { rowFocused = it.hasFocus }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            modifier = titleModifier,
            text = row.title,
            fontSize = 15.sp,
            color = if (moving) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // The row bleeds into the side margin so the focused card's zoom is not clipped at the
        // ends; contentPadding keeps the cards aligned with the title.
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        if (edgeOpen) RowEdgeActions(
            moveFocus = moveButton,
            onMove = { firstCard.tryFocus(); edgeOpen = false; onStartMove() },
            // From the first card, focus then steps to the neighboring row.
            onHide = { firstCard.tryFocus(); edgeOpen = false; onHideRow() },
            onClose = { firstCard.tryFocus(); edgeOpen = false },
            // Up or Down left the buttons: focus is already where it should be.
            onLeave = { edgeOpen = false },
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
                                // The whole row goes away: step out of it first, as Remove row does.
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
    val width = (CardHeight * program.aspectRatio).coerceIn(72.dp, 240.dp)
    // Plain holder (not state): written on every layout pass while scrolling, read only when the menu opens.
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Plain holder too: ◀ went down on this card and is still held.
    val startPressed = remember { booleanArrayOf(false) }
    // The title shows only when there is no poster (missing or failed). While it loads the card is
    // blank: a successful load then changes no state, so the first pass over a row (dozens of
    // posters arriving) causes no recomposition. The card's own color is the background.
    var failed by remember(program.imageUri) { mutableStateOf(program.imageUri.isNullOrBlank()) }
    val poster: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                if (failed) Text(
                    text = program.title,
                    fontSize = 12.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(6.dp),
                )
                if (!program.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = program.imageUri,
                        contentDescription = program.title,
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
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
                .height(CardHeight)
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
                        // On release, so holding can open Move / Hide instead.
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
            containerColor = Color(0xFF1C2E3E),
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
        // Title of the focused card under it (a line kept for every card, so rows never shift).
        if (showTitle) Text(
            // Not while its menu is open: the menu shows the title right there.
            text = if (focused && !menuOpen) program.title else "",
            fontSize = 15.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

/** Hide (−) and Move (▲▼) left of the row; the focused one shows its label. Right or Back closes. */
@Composable
private fun RowEdgeActions(moveFocus: FocusRequester, onMove: () -> Unit, onHide: () -> Unit, onClose: () -> Unit, onLeave: () -> Unit) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val end = if (rtl) Key.DirectionLeft else Key.DirectionRight
    var hasFocus by remember { mutableStateOf(false) }
    val hideFocus = remember { FocusRequester() }
    androidx.compose.foundation.layout.Row(
        Modifier
            .padding(end = 24.dp)
            .onFocusChanged { f -> if (hasFocus && !f.hasFocus) onLeave(); hasFocus = f.hasFocus }
            // Its own group: onFocusChanged then sees both buttons, so ◀ Move → Hide does not read as leaving.
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.Top,
    ) {
        EdgeButton(androidx.compose.ui.res.painterResource(app.fugueti.launcher.tv.R.drawable.ic_menu_hide),
            androidx.compose.ui.res.stringResource(app.fugueti.launcher.tv.R.string.menu_hide), 44.dp, onHide, Modifier.focusRequester(hideFocus), end, onClose, last = false,
            onStart = {})
        EdgeButton(androidx.compose.ui.res.painterResource(app.fugueti.launcher.tv.R.drawable.ic_menu_move_row),
            androidx.compose.ui.res.stringResource(app.fugueti.launcher.tv.R.string.menu_move), 64.dp, onMove, Modifier.focusRequester(moveFocus), end, onClose, last = true,
            onStart = { runCatching { hideFocus.requestFocus() } })
    }
}

@Composable
private fun EdgeButton(
    icon: androidx.compose.ui.graphics.painter.Painter, label: String, size: Dp, onClick: () -> Unit,
    modifier: Modifier, endKey: Key, onClose: () -> Unit, last: Boolean,
    /** ◀ from this button: Move hands focus to Hide explicitly (the grid's focus search skips it); Hide stays. */
    onStart: () -> Unit,
) {
    val startKey = if (endKey == Key.DirectionRight) Key.DirectionLeft else Key.DirectionRight
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(64.dp), contentAlignment = Alignment.Center) {
            androidx.tv.material3.Surface(
                onClick = onClick,
                modifier = modifier.size(size)
                    .onFocusChanged { focused = it.isFocused }
                    .onPreviewKeyEvent { e ->
                        when {
                            e.key == endKey && last -> { if (e.type == KeyEventType.KeyDown) onClose(); true }
                            // Not the repeats of the ◀ still held that opened the buttons: they would skip Move.
                            e.key == startKey -> { if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onStart(); true }
                            e.key == Key.Back -> { if (e.type == KeyEventType.KeyUp) onClose(); true }
                            else -> false
                        }
                    },
                shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(androidx.compose.foundation.shape.CircleShape),
                colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.15f), contentColor = Color.White,
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.tv.material3.Icon(icon, contentDescription = label, modifier = Modifier.size(size * 0.5f))
                }
            }
        }
        Text(if (focused) label else "", fontSize = 14.sp, color = Color.White, maxLines = 1)
    }
}
