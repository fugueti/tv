package app.fugueti.launcher.tv.ui.home

import app.fugueti.launcher.tv.data.TopBarLayout
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.Featured
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Highlight block (logo or title, details, two lines of synopsis). Compact at rest; with focus it
 * opens, moving the rows down, and shows Resume and the dots. There ▶ goes through the items, round
 * and round, and ◀ brings out Dismiss; it rotates by itself otherwise (HomeScreen).
 */
@Composable
fun FeaturedHero(
    item: Featured,
    index: Int,
    count: Int,
    onOpen: () -> Unit,
    onStep: (Int) -> Unit,
    onFocus: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    /** Top bar look (Fugueti > Top bar > Look): the Resume pill matches it. */
    pillStyle: TopBarLayout = TopBarLayout(),
    /** How far the next title moves up into the empty space under the text. */
    tuck: Dp = 0.dp,
    /** Text at the end side (Fugueti > Suggestions > Spotlight > Text side); the actions stay at the start, over the apps. */
    atEnd: Boolean = false,
    /** ▼ from the actions: wherever they are, the first item below. */
    onDown: () -> Unit = {},
    /** How far (px) it has moved up towards the top bar: the text fades with it, the logo first. */
    scrolled: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    // The text on screen changes with the art (Wallpaper): the old one fades out whole, then the new
    // one, its logo already decoded, fades in. Low-RAM TVs swap the art at once: only the fade in.
    val context = LocalContext.current
    val lowRam = remember(context) { (context.applicationContext as app.fugueti.launcher.tv.FuguetiApp).lowRam }
    var shown by remember { mutableStateOf<HeroText?>(null) }
    val textAlpha = remember { Animatable(0f) }
    LaunchedEffect(item) {
        val before = shown
        coroutineScope {
            val logo = async {
                if (before != null && before.item.logo == item.logo) before.logo
                else item.logo?.let { f -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } }
            }
            // The same title with fresher details changes in place.
            if (before != null && before.item.key != item.key) {
                if (lowRam) textAlpha.snapTo(0f) else textAlpha.animateTo(0f, tween(FEATURED_DIP_MS, easing = LinearOutSlowInEasing))
            }
            shown = HeroText(item, logo.await())
        }
        textAlpha.animateTo(1f, tween(FEATURED_DIP_MS, easing = FastOutSlowInEasing))
    }
    var open by remember { mutableStateOf(false) }
    // Read only while laying out and drawing: opening recomposes nothing.
    val opening = animateFloatAsState(if (open) 1f else 0f, tween(OPEN_MS, easing = LinearOutSlowInEasing), label = "heroOpen")
    // The rows make room first, then the actions light up in place; closing, they are gone at once
    // and the rows come back over an empty space.
    val actionsAlpha = animateFloatAsState(
        if (open) 1f else 0f, if (open) tween(ACTIONS_MS, delayMillis = ACTIONS_DELAY_MS) else snap(), label = "heroActions",
    )
    val resume = resumeLabel(item)
    val resumeFocus = remember { FocusRequester() }
    val dismissFocus = remember { FocusRequester() }
    var dismissShown by remember { mutableStateOf(false) }
    val aside = animateFloatAsState(if (dismissShown) 1f else 0f, tween(ASIDE_MS, easing = LinearOutSlowInEasing), label = "heroAside")
    val dismissAlpha = animateFloatAsState(
        if (dismissShown) 1f else 0f, if (dismissShown) tween(DISMISS_MS, delayMillis = DISMISS_DELAY_MS) else snap(), label = "heroDismiss",
    )
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            // Fixed height (with or without logo, details or synopsis) so switching items never moves
            // the grid; the full-width grid cell would force the width, so the Box lets the text keep 520 dp.
            Box(Modifier.fillMaxWidth().height(HeroTextHeight), contentAlignment = if (atEnd) Alignment.BottomEnd else Alignment.BottomStart) {
                shown?.let { (item, logo) -> Column(
                    Modifier.widthIn(max = 520.dp).graphicsLayer {
                        alpha = textAlpha.value * (1f - scrolled() / TextFade.toPx()).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }, verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = if (atEnd) Alignment.End else Alignment.Start,
                ) {
                    Box(Modifier.heightIn(min = 64.dp).graphicsLayer {
                        alpha = (1f - scrolled() / TitleFade.toPx()).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }, contentAlignment = if (atEnd) Alignment.BottomEnd else Alignment.BottomStart) {
                        if (logo != null) {
                            Image(logo, contentDescription = item.title, contentScale = ContentScale.Fit, alignment = if (atEnd) Alignment.BottomEnd else Alignment.BottomStart,
                                modifier = Modifier.height(64.dp).widthIn(max = 320.dp))
                        } else {
                            Text(item.title, fontSize = 26.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 30.sp, textAlign = if (atEnd) TextAlign.End else null)
                        }
                    }
                    if (item.info.isNotBlank()) Text(item.info, fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                    if (item.description.isNotBlank()) Text(
                        item.description, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 2,
                        overflow = TextOverflow.Ellipsis, lineHeight = 19.sp, textAlign = if (atEnd) TextAlign.End else null,
                    )
                } }
            }
            Row(
                Modifier.fillMaxWidth().graphicsLayer {
                    // Not the animation when closing: it ends a frame late, showing the pill without focus.
                    alpha = if (open) actionsAlpha.value else 0f
                    // The default cuts the zoomed pill at the row's edge while it is translucent.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    Modifier.onPreviewKeyEvent { e ->
                        (e.key == Key.DirectionDown).also { if (it && e.type == KeyEventType.KeyDown) onDown() }
                    }.onFocusChanged { open = it.hasFocus; if (!it.hasFocus) dismissShown = false; onFocus(it.hasFocus) }
                        // From any side it starts on Resume.
                        .focusProperties { onEnter = { resumeFocus.requestFocus() } }.focusGroup(),
                ) {
                    PillStyle(pillStyle) {
                        // Like the block itself: Resume steps aside, Dismiss lights up in the room it
                        // leaves; going back, Dismiss is gone at once and Resume returns.
                        Layout(content = {
                            HeroPill(R.drawable.ic_close, stringResource(R.string.featured_dismiss),
                                onClick = {
                                    // The next item starts on Resume; with none left, the home screen moves focus.
                                    if (count > 1) resumeFocus.requestFocus()
                                    dismissShown = false
                                    onDismiss()
                                },
                                Modifier.graphicsLayer {
                                    alpha = if (dismissShown) dismissAlpha.value else 0f
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }.focusRequester(dismissFocus).focusProperties { canFocus = dismissShown }.sideKeys(
                                    onStart = {},
                                    onEnd = { resumeFocus.requestFocus(); dismissShown = false },
                                ))
                            HeroPill(R.drawable.ic_play, resume, onOpen,
                                Modifier.focusRequester(resumeFocus).sideKeys(
                                    onStart = { dismissShown = true; dismissFocus.tryFocus() },
                                    onEnd = { if (count > 1) onStep(1) },
                                ))
                        }) { (dismissPill, resumePill), constraints ->
                            val loose = constraints.copy(minWidth = 0, minHeight = 0)
                            val d = dismissPill.measure(loose)
                            val p = resumePill.measure(loose)
                            val room = d.width + 12.dp.roundToPx()
                            // Full width from the start: only Resume moves.
                            layout(room + p.width, maxOf(d.height, p.height)) {
                                d.placeRelative(0, 0)
                                p.placeRelative((room * aside.value).roundToInt(), 0)
                            }
                        }
                    }
                }
                Dots(count, index)
            }
        },
    ) { (text, actions), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val t = text.measure(loose)
        val a = actions.measure(loose)
        val height = t.height + ((a.height + ActionsGap.roundToPx()) * opening.value).roundToInt() - tuck.roundToPx()
        layout(t.width, height) {
            t.place(0, 0)
            // Always here, never sliding. Closed, they wait unseen over the "Apps" title: focus still
            // finds them between the top bar and the tiles.
            a.place(0, t.height + ActionsGap.roundToPx())
        }
    }
}

/** The text on screen: an item with its logo decoded. */
private data class HeroText(val item: Featured, val logo: ImageBitmap?)

/** Which spotlight item shows; nothing (but its place in the row) with only one. */
@Composable
private fun Dots(count: Int, index: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (count > 1) repeat(count) { i ->
            val on = i == index
            Box(Modifier.size(if (on) 20.dp else 5.dp, if (on) 4.dp else 5.dp).background(Color.White.copy(alpha = if (on) 0.95f else 0.4f), CircleShape))
        }
    }
}

/** "Resume on Stremio"; plain "Resume" when the item's owner is not an app the user can open. */
@Composable
private fun resumeLabel(item: Featured): String {
    val pm = LocalContext.current.packageManager
    val pkg = item.program.packageName
    val app = remember(pkg) {
        runCatching {
            if (pm.getLeanbackLaunchIntentForPackage(pkg) == null && pm.getLaunchIntentForPackage(pkg) == null) null
            else pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrNull()
    }
    return app?.let { stringResource(R.string.featured_resume_on, it) } ?: stringResource(R.string.featured_resume)
}

/** One spotlight action in the top bar's look; its name always shows, so focus never changes its width. */
@Composable
private fun HeroPill(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val zoom by animateFloatAsState(if (focused) 1.06f else 1f, label = "heroPill")
    Box(
        modifier.onFocusChanged { focused = it.hasFocus }
            .graphicsLayer { scaleX = zoom; scaleY = zoom }
            .background(LocalPillColor.current, CircleShape),
    ) {
        HomeIcon(icon, R.string.featured_resume, onClick, labelText = label, restLabel = true)
    }
}

/**
 * ◀ and ▶ (swapped in right-to-left languages) run these instead of moving focus. Fresh presses only:
 * held down, they would race through the items and their art.
 */
@Composable
private fun Modifier.sideKeys(onStart: () -> Unit, onEnd: () -> Unit): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return onPreviewKeyEvent { e ->
        if (e.key != Key.DirectionLeft && e.key != Key.DirectionRight) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
            if ((e.key == Key.DirectionLeft) != rtl) onStart() else onEnd()
        }
        true
    }
}

internal val HeroTextHeight = 144.dp
private val ActionsGap = 14.dp
private val TitleFade = 24.dp
private val TextFade = 60.dp
private const val ASIDE_MS = 180
private const val DISMISS_DELAY_MS = 50
private const val DISMISS_MS = 110
private const val OPEN_MS = 220
private const val ACTIONS_DELAY_MS = 120
private const val ACTIONS_MS = 150

/**
 * The highlight's art at the screen width with the legibility shading baked in (darker on the
 * text's side, [textRight] or left, fading to [fade] at the bottom behind the rows): drawn, it is one image,
 * exactly like a wallpaper. RGB_565 on low-RAM TVs (photos, no visible banding).
 */
suspend fun loadFeaturedArt(file: File, fade: Color, lowRam: Boolean, textRight: Boolean = false): ImageBitmap? = withContext(Dispatchers.IO) {
    // Decoded straight into a mutable bitmap of the final format: no ARGB copy on the side.
    // At most ART_MAX_WIDTH wide (scaled while decoding): a 1080p backdrop is an 8 MB texture to
    // upload and blend on every spotlight change, which dropped frames on the Sony. The art is
    // dimmed and shaded, so 720p behind the text looks the same.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val opts = BitmapFactory.Options().apply {
        if (bounds.outWidth > ART_MAX_WIDTH) { inScaled = true; inDensity = bounds.outWidth; inTargetDensity = ART_MAX_WIDTH }
        inMutable = true
        inPreferredConfig = if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
    }
    val out = BitmapFactory.decodeFile(file.path, opts) ?: return@withContext null
    val canvas = android.graphics.Canvas(out)
    val w = out.width.toFloat()
    val h = out.height.toFloat()
    val c = fade.toArgb()
    fun alpha(a: Float) = (c and 0x00FFFFFF) or ((a * 255).toInt() shl 24)
    val paint = Paint().apply { isDither = true }
    // The photo stays bright: a light overall dim, then shading only where something is written.
    canvas.drawColor(alpha(0.12f))
    paint.shader = LinearGradient(if (textRight) w else 0f, 0f, if (textRight) w * 0.15f else w * 0.85f, 0f,
        intArrayOf(alpha(0.88f), alpha(0.74f), alpha(0.48f), alpha(0f)), floatArrayOf(0f, 0.4f, 0.7f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = LinearGradient(0f, h * 0.34f, 0f, h,
        // Quick down to the "Apps" title, then slowly to black at the very bottom of the screen.
        intArrayOf(alpha(0f), alpha(0.58f), alpha(0.8f), alpha(1f)), floatArrayOf(0f, 0.33f, 0.6f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    // Top band for the clock and icons, like the wallpaper's scrim.
    paint.shader = LinearGradient(0f, 0f, 0f, h * 0.32f, 0x99000000.toInt(), 0, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h * 0.32f, paint)
    out.prepareToDraw()
    out.asImageBitmap()
}

/** Widest decoded spotlight art (px); larger files are scaled down while decoding. */
private const val ART_MAX_WIDTH = 1280
