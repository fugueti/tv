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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
    /** ◀ on the first card opens Move / Hide beside the row (like Sony's home). */
    onStartMove: () -> Unit = {},
    onHideRow: () -> Unit = {},
    /** Adds Hide to each card's menu (Continue watching): the card goes away and focus moves to its neighbor. */
    onHideProgram: ((TvProgram) -> Unit)? = null,
    /** The first card's requester, when the home screen needs to focus it (Right edge shortcut). */
    firstCardFocus: FocusRequester? = null,
) {
    val ownFirst = remember { FocusRequester() }
    val firstCard = firstCardFocus ?: ownFirst
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // Each card's requester, so focus can land on the neighbor of a hidden card.
    val cardFocus = remember { mutableMapOf<Long, FocusRequester>() }
    var refocusAt by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(row.programs) {
        val at = refocusAt ?: return@LaunchedEffect
        refocusAt = null
        if (row.programs.isEmpty()) return@LaunchedEffect
        cardFocus.keys.retainAll(row.programs.map { it.id }.toSet())
        withFrameNanos { }
        val target = at.coerceAtMost(row.programs.lastIndex)
        runCatching { (if (target == 0) firstCard else cardFocus[row.programs[target].id])?.requestFocus() }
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

    Column(Modifier.bringIntoViewRequester(bringIntoView).onFocusChanged { rowFocused = it.hasFocus }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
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
            onMove = { edgeOpen = false; onStartMove() },
            onHide = { edgeOpen = false; onHideRow() },
            onClose = { edgeOpen = false; runCatching { firstCard.requestFocus() } },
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
                    focusRequester = if (i == 0) firstCard else cardFocus.getOrPut(program.id) { FocusRequester() },
                    onLeftEdge = if (i == 0) ({ edgeOpen = true }) else null,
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
    onLeftEdge: (() -> Unit)?,
) {
    val focus = focusRequester ?: remember { FocusRequester() }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    var focused by remember { mutableStateOf(false) }
    val width = (CardHeight * program.aspectRatio).coerceIn(72.dp, 240.dp)
    // Plain holder (not state): written on every layout pass while scrolling, read only when the menu opens.
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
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
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (!rowMoving) {
                        val start = if (rtl) Key.DirectionRight else Key.DirectionLeft
                        if (onLeftEdge != null && event.key == start && event.type == KeyEventType.KeyDown &&
                            event.nativeKeyEvent.repeatCount == 0) { onLeftEdge(); return@onPreviewKeyEvent true }
                        return@onPreviewKeyEvent false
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
private fun RowEdgeActions(moveFocus: FocusRequester, onMove: () -> Unit, onHide: () -> Unit, onClose: () -> Unit) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val end = if (rtl) Key.DirectionLeft else Key.DirectionRight
    var hasFocus by remember { mutableStateOf(false) }
    val hideFocus = remember { FocusRequester() }
    androidx.compose.foundation.layout.Row(
        Modifier
            .padding(end = 24.dp)
            .onFocusChanged { f -> if (hasFocus && !f.hasFocus) onClose(); hasFocus = f.hasFocus }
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
                            e.key == startKey -> { if (e.type == KeyEventType.KeyDown) onStart(); true }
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
