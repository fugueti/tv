package app.fugueti.launcher.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.contentColorFor
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.data.AppImage
import app.fugueti.launcher.tv.data.AppImageLoader
import app.fugueti.launcher.tv.data.InstalledApp

val LocalAppImageLoader = compositionLocalOf<AppImageLoader?> { null }

private val TileShape = RoundedCornerShape(6.dp)

/** An app's image (banner or icon), loaded on demand. */
@Composable
fun rememberAppImage(app: InstalledApp): AppImage? {
    val loader = LocalAppImageLoader.current
    val image by produceState(initialValue = loader?.cached(app), app.key, app.lastUpdateTime, loader?.pack, loader?.overrides?.get(app.packageName), loader?.generation, loader?.bannerW) {
        value = loader?.load(app)
    }
    return image
}

/** Focus zoom of the banner tiles: smaller for large banners, so the focused one stays clear of its neighbors. */
val LocalTileZoom = androidx.compose.runtime.compositionLocalOf { 1.2f }

/** Size of what is drawn inside a tile (icon, folder margins): below 1 in tiles too small for it. */
val LocalTileInner = androidx.compose.runtime.compositionLocalOf { 1f }

/** Opacity of the apps at rest (Fugueti > Apps > Look > App transparency). */
val LocalTileAlpha = androidx.compose.runtime.compositionLocalOf { 1f }

/** 16:9 card with the shared look of every grid tile (zoom and border on focus). */
@Composable
fun TileCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    lifted: Boolean = false,
    restAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    FocusCard(
        restAlpha = restAlpha,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = TileShape,
        // Google TV style: small banners that grow a lot on focus.
        focusedScale = LocalTileZoom.current + if (lifted) 0.08f else 0f,
        borderWidth = if (lifted) 3.dp else 2.dp,
        borderColor = if (lifted) MaterialTheme.colorScheme.primary else Color.White,
        containerColor = containerColor,
        content = content,
    )
}

/** Round app tile (Google TV style): the circle is baked into the bitmap, the card adds zoom and ring. */
@Composable
fun RoundTileCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    lifted: Boolean = false,
    shape: Shape = CircleShape,
    restAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    FocusCard(
        restAlpha = restAlpha,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.aspectRatio(1f),
        shape = shape,
        focusedScale = if (lifted) 1.18f else 1.1f,
        borderWidth = if (lifted) 4.dp else 3.dp,
        borderColor = if (lifted) MaterialTheme.colorScheme.primary else Color.White,
        containerColor = containerColor,
        content = content,
    )
}

/**
 * Focusable card: zoom and border on focus, OK to click, OK held to long-click.
 *
 * Replaces tv-material's Card in the grid and rows. That Card reads its focus state and an
 * animated z-index in composition, so every focus move recomposed both cards on every frame of
 * the animation (most of the main thread's time per key press on a 900 MHz TV). Here focus only
 * starts an animation read in the layer and draw phases: moving focus recomposes nothing.
 */
@Composable
fun FocusCard(
    onClick: () -> Unit,
    shape: Shape,
    focusedScale: Float,
    borderWidth: Dp,
    borderColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    contentColor: Color = contentColorFor(containerColor),
    /** Opacity while not focused; it turns solid along with the zoom. */
    restAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val motion = remember(scope) { scope.fullMotion() }
    val scale = remember { Animatable(1f) }
    val focused = remember { mutableStateOf(false) }
    val target by rememberUpdatedState(focusedScale)
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    // Move mode changes the zoom of the focused card.
    LaunchedEffect(focusedScale) { if (focused.value) scale.animateTo(focusedScale, ZoomIn) }
    // [0]: OK went down on this card; [1]: its long press already fired (no click on release).
    val keys = remember { BooleanArray(2) }
    val longJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    Box(
        modifier
            .onFocusChanged { f ->
                if (f.isFocused == focused.value) return@onFocusChanged
                focused.value = f.isFocused
                if (!f.isFocused) keys[0] = false
                scope.launch(motion) { scale.animateTo(if (f.isFocused) target else 1f, if (f.isFocused) ZoomIn else ZoomOut) }
            }
            .onKeyEvent { e ->
                if (e.key != Key.DirectionCenter && e.key != Key.Enter && e.key != Key.NumPadEnter) return@onKeyEvent false
                val native = e.nativeKeyEvent
                when (native.action) {
                    android.view.KeyEvent.ACTION_DOWN -> {
                        if (native.repeatCount == 0) {
                            keys[0] = true; keys[1] = false
                            // Held 500 ms: long click, also where the key does not repeat (emulator, some remotes).
                            longJob[0]?.cancel()
                            longJob[0] = scope.launch {
                                kotlinx.coroutines.delay(500)
                                if (keys[0] && !keys[1] && longClick != null) { keys[1] = true; longClick?.invoke() }
                            }
                        }
                        else if (keys[0] && !keys[1] && longClick != null) { keys[1] = true; longJob[0]?.cancel(); longClick?.invoke() }
                    }
                    android.view.KeyEvent.ACTION_UP -> {
                        longJob[0]?.cancel()
                        // Only a press that started here: the release of the key that opened Home is not a click.
                        if (keys[0] && !keys[1]) click()
                        keys[0] = false
                    }
                }
                true
            }
            .semantics {
                role = Role.Button
                onClick { click(); true }
                if (onLongClick != null) onLongClick { longClick?.invoke(); true }
            }
            .focusable()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                if (restAlpha < 1f) {
                    alpha = restAlpha + (1f - restAlpha) * ((scale.value - 1f) / (target - 1f)).coerceIn(0f, 1f)
                    // Each draw takes the alpha itself: no off-screen buffer per tile.
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
                this.shape = shape
                clip = true
            }
            .drawWithContent {
                drawContent()
                if (focused.value) {
                    // Inside the edge (the layer clips): inset by half the stroke.
                    val w = borderWidth.toPx()
                    translate(w / 2, w / 2) {
                        val outline = shape.createOutline(Size(size.width - w, size.height - w), layoutDirection, this)
                        drawOutline(outline, borderColor, style = Stroke(w))
                    }
                }
            }
            .background(containerColor),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
    }
}

// Quicker than tv-material's SurfaceScale (300 ms in, 500 ms out): its slow zoom out left a
// trail on the card just left and moving between apps felt heavy. Same decelerating easing.
private val ZoomEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
private val ZoomIn = tween<Float>(durationMillis = 150, easing = ZoomEasing)
private val ZoomOut = tween<Float>(durationMillis = 200, easing = ZoomEasing)

/** The app's icon as a circle (see AppImageLoader.loadRound); its name until it loads. */
@Composable
fun RoundAppContent(app: InstalledApp, square: Boolean = false, columns: Int = 9, card: Color = Color.Transparent) {
    val loader = LocalAppImageLoader.current
    // RoundTileSize is for 9 columns; fewer columns draw bigger tiles.
    val px = with(LocalDensity.current) { (RoundTileSize * 9 / columns).roundToPx() }
    val image by produceState(initialValue = loader?.cachedRound(app, px, square), app.key, app.lastUpdateTime, loader?.pack, loader?.overrides?.get(app.packageName), loader?.generation, square, px) {
        value = loader?.loadRound(app, px, square)
    }
    val img = image
    if (img != null) {
        Image(bitmap = img.bitmap, contentDescription = app.label, modifier = Modifier.fillMaxSize().background(if (img.solid) Color.Transparent else card))
    } else Box(Modifier.fillMaxSize().background(card).padding(6.dp), contentAlignment = Alignment.Center) {
        Text(
            text = app.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Rendered size of a round tile (9 columns on the 960 dp grid, with the focus zoom). */
val RoundTileSize = 88.dp

/**
 * The app's TV banner or, when missing, its icon and name. [card]: the color behind what the image
 * leaves open, for see-through tiles (under a solid image it would show through as well).
 */
@Composable
fun AppTileContent(app: InstalledApp, card: Color = Color.Transparent) {
    val image = rememberAppImage(app)
    val inner = LocalTileInner.current
    if (image != null && image.isBanner) {
        Image(
            bitmap = image.bitmap,
            contentDescription = app.label,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(if (image.solid) Color.Transparent else card),
        )
    } else {
        Column(
            modifier = Modifier.fillMaxSize().background(card).padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            // Sized for the 8-column banner grid (~98 x 55 dp).
            image?.let { Image(bitmap = it.bitmap, contentDescription = null, modifier = Modifier.size(24.dp * inner)) }
            // No room for both in a very small banner.
            if (image == null || inner >= 0.7f) Text(
                text = app.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
