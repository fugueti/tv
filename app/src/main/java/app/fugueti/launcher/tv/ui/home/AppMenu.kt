package app.fugueti.launcher.tv.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.rememberTextMeasurer
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlin.math.roundToInt

/**
 * A menu entry; [text] (a folder's name...) replaces the [label] resource when set. [compact]
 * entries go in the icon row at the top of the menu, their label showing while focused.
 */
data class MenuAction(@StringRes val label: Int, @DrawableRes val icon: Int, val text: String?, val compact: Boolean, val onClick: () -> Unit) {
    constructor(@StringRes label: Int, @DrawableRes icon: Int, onClick: () -> Unit) : this(label, icon, null, false, onClick)
    constructor(@StringRes label: Int, @DrawableRes icon: Int, text: String?, onClick: () -> Unit) : this(label, icon, text, false, onClick)

    fun compact() = copy(compact = true)
}

private fun KeyEvent.isConfirmKey() =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter || key == Key.ButtonA

private val ArrowSize = 12.dp
private const val ScrimAlpha = 0.72f
private const val AnchorScale = 1.1f

/**
 * Long-press menu, like the Google TV home on the Sony: the whole screen dims, the card stays lit
 * (drawn again on top of the dim with [anchorContent]), its [title] shows under it, and a light
 * balloon with an arrow opens below the card (beside it when there is no room below).
 *
 * [anchor] is the card's bounds in the window.
 */
@Composable
fun AppMenu(
    actions: List<MenuAction>,
    title: String,
    anchor: Rect,
    anchorShape: Shape,
    onDismiss: () -> Unit,
    anchorContent: @Composable () -> Unit,
) {
    val firstItem = remember { FocusRequester() }
    // The long press that opened the menu is still held: its auto-repeats and its final OK key-up
    // reach the menu and would trigger the first item ("Open") however long the press lasts.
    // OK is only accepted after a fresh press (a key-down with no repeat) made inside the menu.
    var armed by remember { mutableStateOf(false) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fade.animateTo(1f, tween(200)) }

    Popup(
        popupPositionProvider = FullWindow,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, clippingEnabled = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = ScrimAlpha * fade.value))
                .onPreviewKeyEvent { event ->
                    if (!event.isConfirmKey()) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) armed = true
                    !armed
                },
        ) {
            // The card, lit above the dim, at the same place and focused scale as underneath.
            val density = LocalDensity.current
            with(density) {
                Box(
                    Modifier
                        .offset { IntOffset(anchor.left.roundToInt(), anchor.top.roundToInt()) }
                        .size(anchor.width.toDp(), anchor.height.toDp())
                        .graphicsLayer { scaleX = AnchorScale; scaleY = AnchorScale }
                        .clip(anchorShape)
                        .border(3.dp, Color.White, anchorShape),
                ) { anchorContent() }
            }
            val measurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.titleSmall
            val icons = actions.filter { it.compact }
            val labels = icons.map { it.text ?: stringResource(it.label) }
            val iconRowWidth = with(density) {
                if (icons.isEmpty()) 0.dp else {
                    val longest = labels.maxOf { measurer.measure(it, labelStyle).size.width }.toDp()
                    IconItem * icons.size + IconGap * (icons.size - 1) + ItemLabelGap + longest + 14.dp - (IconItem - IconSize) / 2 + 16.dp + 8.dp
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                val grow = (AnchorScale - 1f) / 2f
                val px = with(density) { 1.dp.toPx() }
                val rows = actions.count { !it.compact } + if (actions.any { it.compact }) 1 else 0
                val menuHeight = (ItemHeight * rows + 40.dp).value * px
                val fitsBelow = anchor.bottom + anchor.height * grow + menuHeight <= constraints.maxHeight
                val cardLeft = anchor.left - anchor.width * grow
                val cardRight = anchor.right + anchor.width * grow
                // Wide enough for the icon row with its longest name open in the focused pill.
                val menuW = maxOf(MenuWidth, iconRowWidth)
                val menuWidth = menuW.value * px
                // The side arrow takes room too.
                val gap = (14.dp + ArrowSize).value * px
                // Below the card like the Sony; when it does not fit, beside it (right, else left),
                // never over the card.
                val placement = when {
                    fitsBelow -> Placement.Below
                    cardRight + gap + menuWidth <= constraints.maxWidth -> Placement.Right
                    else -> Placement.Left
                }
                val x = when (placement) {
                    Placement.Below -> cardLeft.coerceIn(0f, (constraints.maxWidth - menuWidth).coerceAtLeast(0f))
                    Placement.Right -> cardRight + gap - ArrowSize.value * px
                    Placement.Left -> (cardLeft - gap - menuWidth).coerceAtLeast(0f)
                }
                val y = when (placement) {
                    Placement.Below -> anchor.bottom + anchor.height * grow + 4 * px
                    else -> (anchor.top - anchor.height * grow).coerceAtMost(constraints.maxHeight - menuHeight).coerceAtLeast(0f)
                }
                // Beside the card, the arrow points at the card's middle (not at the menu's top).
                val arrowTop = with(density) {
                    ((anchor.center.y - y) / px).dp.minus(ArrowSize).coerceAtMost((menuHeight / px).dp - ArrowSize * 2 - 10.dp).coerceAtLeast(10.dp)
                }
                Row(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }) {
                    if (placement == Placement.Right) Box(Modifier.padding(top = arrowTop).size(ArrowSize, ArrowSize * 2).menuSurface(ArrowLeft))
                    Column(Modifier.width(menuW)) {
                        if (placement == Placement.Below) {
                            Text(
                                title,
                                fontSize = 16.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 40.dp, bottom = 2.dp),
                            )
                            Box(Modifier.padding(start = 24.dp).size(ArrowSize * 2, ArrowSize).menuSurface(ArrowUp))
                        }
                        MenuItems(actions, firstItem, onDismiss)
                    }
                    if (placement == Placement.Left) Box(Modifier.padding(top = arrowTop).size(ArrowSize, ArrowSize * 2).menuSurface(ArrowRight))
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { firstItem.requestFocus() } }
}

private enum class Placement { Below, Right, Left }

private val ItemHeight = 42.dp
private val MenuWidth = 240.dp

@Composable
private fun MenuItems(all: List<MenuAction>, firstItem: FocusRequester, onDismiss: () -> Unit) {
    val icons = all.filter { it.compact }
    val actions = all.filter { !it.compact }
    Column(
        Modifier
            .fillMaxWidth()
            .menuSurface(RoundedCornerShape(22.dp))
            .padding(8.dp),
    ) {
        if (icons.isNotEmpty()) {
            // Like the top bar's shortcuts: icons only; the focused one opens into a light pill with its name.
            // Spread over the whole width like the top bar's pill: centered when no icon is open.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                icons.forEachIndexed { index, action ->
                    var focused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = {
                            onDismiss()
                            action.onClick()
                        },
                        modifier = Modifier
                            .height(IconItem)
                            .onFocusChanged { focused = it.isFocused }
                            .then(if (index == 0) Modifier.focusRequester(firstItem) else Modifier),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(IconItem / 2)),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                        colors = itemColors(),
                    ) {
                        Row(
                            Modifier.fillMaxHeight().animateContentSize().padding(start = (IconItem - IconSize) / 2, end = if (focused) 14.dp else (IconItem - IconSize) / 2),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ItemLabelGap),
                        ) {
                            Icon(painterResource(action.icon), contentDescription = action.text ?: stringResource(action.label), modifier = Modifier.size(IconSize))
                            if (focused) Text(action.text ?: stringResource(action.label), style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            if (actions.isNotEmpty()) Box(Modifier.padding(vertical = 6.dp, horizontal = 4.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
        }
        actions.forEachIndexed { index, action ->
            Surface(
                onClick = {
                    onDismiss()
                    action.onClick()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IconItem)
                    .then(if (index == 0 && icons.isEmpty()) Modifier.focusRequester(firstItem) else Modifier),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(IconItem / 2)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors = itemColors(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = (IconItem - IconSize) / 2),
                ) {
                    Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(IconSize))
                    Text(action.text ?: stringResource(action.label), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun itemColors() = ClickableSurfaceDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = IdleItem,
    focusedContainerColor = FuguetiLight,
    focusedContentColor = FuguetiInk,
)

/** The top bar's frosted pill color and opacity (Fugueti > Top bar > Look). */
@Composable
private fun Modifier.menuSurface(shape: Shape): Modifier {
    val tint = LocalPillColor.current
    return background(tint, shape)
}

private val IdleItem = Color.White.copy(alpha = 0.82f)
private val IconItem = 40.dp
private val IconSize = 22.dp
private val IconGap = 4.dp
private val ItemLabelGap = 8.dp

private val ArrowLeft = GenericShape { size, _ ->
    moveTo(0f, size.height / 2f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    close()
}

private val ArrowRight = GenericShape { size, _ ->
    moveTo(size.width, size.height / 2f)
    lineTo(0f, 0f)
    lineTo(0f, size.height)
    close()
}

/** Upward triangle for the balloon's arrow. */
private val ArrowUp = GenericShape { size, _ ->
    moveTo(size.width / 2f, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** The popup covers the whole window (it carries the dim). */
private object FullWindow : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}
