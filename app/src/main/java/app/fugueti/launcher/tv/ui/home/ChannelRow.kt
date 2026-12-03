package app.fugueti.launcher.tv.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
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
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(moving, index) { if (moving) bringIntoView.bringIntoView() }

    Column(Modifier.bringIntoViewRequester(bringIntoView), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = row.title,
            fontSize = 15.sp,
            color = if (moving) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // The row bleeds into the side margin so the focused card's zoom is not clipped at the
        // ends; contentPadding keeps the cards aligned with the title.
        LazyRow(
            modifier = Modifier.bleedHorizontally(RowBleed),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = RowBleed),
        ) {
            items(row.programs, key = { it.id }) { program ->
                ProgramCard(
                    program = program,
                    rowMoving = moving,
                    menuOpen = openMenu == program.id,
                    onOpen = { onOpen(program) },
                    onOpenMenu = { onOpenMenu(program) },
                    onCloseMenu = onCloseMenu,
                    menuActions = { menuActions(program) },
                    onMoveRow = onMoveRow,
                    onDropRow = onDropRow,
                )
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
) {
    val focus = remember { FocusRequester() }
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
    Box {
        Card(
            onClick = { if (!rowMoving) onOpen() },
            onLongClick = { if (!rowMoving) onOpenMenu() },
            modifier = Modifier
                .width(width)
                .height(CardHeight)
                .focusRequester(focus)
                .onGloballyPositioned { coords[0] = it }
                .onPreviewKeyEvent { event ->
                    if (!rowMoving) return@onPreviewKeyEvent false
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
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.1f),
            border = CardDefaults.border(
                focusedBorder = Border(
                    BorderStroke(3.dp, if (rowMoving) MaterialTheme.colorScheme.primary else Color.White),
                    shape = CardShape,
                ),
            ),
            colors = CardDefaults.colors(containerColor = Color(0xFF1C2E3E), focusedContainerColor = Color(0xFF1C2E3E)),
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
}
