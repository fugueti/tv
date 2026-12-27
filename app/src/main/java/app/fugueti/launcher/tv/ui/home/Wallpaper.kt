package app.fugueti.launcher.tv.ui.home

import android.content.res.Resources
import android.graphics.Bitmap
import kotlinx.coroutines.delay
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.LauncherSettings
import app.fugueti.launcher.tv.data.decodeCover
import app.fugueti.launcher.tv.data.maxDecodePixels
import app.fugueti.launcher.tv.data.WallpaperBase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.fugueti.launcher.tv.system.PluginWallpapers
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Home screen background: solid color, illustration (still or live sky) or user image.
 *
 * TVs repaint the whole 1080p/720p window every frame (no partial updates), so everything here is
 * one draw pass: the image and the top scrim (only over the top 30% where it is visible).
 */
@Composable
fun Wallpaper(settings: LauncherSettings, customFile: File, featuredArt: ImageBitmap? = null, featuredFaint: Boolean = false, dimPlugin: Boolean = false) {
    val context = LocalContext.current
    val screenWidth = remember(context) { context.resources.displayMetrics.widthPixels }
    // Null while the picture is being read: black until then, not the default artwork.
    val read by produceState<CustomImage?>(null, settings.wallpaperBase, settings.customWallpaperVersion) {
        value = if (settings.wallpaperBase == WallpaperBase.CUSTOM) CustomImage(loadCustom(customFile, context)) else null
    }
    val custom = read?.image
    val needsArtwork = settings.wallpaperBase == WallpaperBase.LIVE || settings.wallpaperBase == WallpaperBase.PICTURE ||
        (settings.wallpaperBase == WallpaperBase.CUSTOM && read != null && custom == null)
    val artwork by produceState<ImageBitmap?>(null, needsArtwork, screenWidth) {
        value = if (needsArtwork) defaultWallpaper(context.resources, screenWidth) else null
        // Up to 8 MB kept for nothing under another wallpaper.
        if (!needsArtwork) defaultCache = null
    }
    val plugin = rememberPluginWallpaper(if (settings.wallpaperBase == WallpaperBase.PLUGIN) settings.wallpaperPlugin ?: "" else null, screenWidth)
    val image: ImageBitmap? = when {
        settings.wallpaperBase == WallpaperBase.SOLID -> null
        settings.wallpaperBase == WallpaperBase.PLUGIN -> plugin
        custom != null -> custom
        settings.wallpaperBase == WallpaperBase.LIVE ->
            rememberLiveSky(artwork, rememberSkyHour(debugProp("debug.fugueti.sky")?.toFloatOrNull()))
        else -> artwork
    }
    val solid = if (settings.wallpaperBase == WallpaperBase.SOLID) Color(settings.wallpaperColor) else Color.Black

    // Highlight art replaces the wallpaper (its shading is baked in). Switching items, or scrolling
    // the spotlight off screen ([featuredArt] null), dips through the wallpaper: the shown art fades
    // out, then the next fades in, so only one full-screen image is ever drawn (the GPU is the limit
    // on these TVs). Low-RAM TVs swap items at once, but fade on the way down and back up.
    val lowRam = remember(context) { (context.applicationContext as app.fugueti.launcher.tv.FuguetiApp).lowRam }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(featuredArt, featuredFaint) {
        if (lowRam && featuredArt != null) {
            val level = if (featuredFaint) FEATURED_FAINT else 1f
            val swap = shown != null && featuredArt !== shown
            shown = featuredArt
            // Up and down it fades: from faint to full in one frame, some TV panels show patches of
            // false color on skin. The very first art is already at its level (alpha starts at 1).
            when {
                swap -> alpha.snapTo(level)
                featuredFaint -> alpha.animateTo(level, tween(FEATURED_LEAVE_MS, easing = LinearEasing))
                else -> alpha.animateTo(level, tween(FEATURED_DIP_MS, easing = LinearEasing))
            }
            return@LaunchedEffect
        }
        if (featuredArt !== shown) {
            // Leaving for the rows it goes slowly; between two items it is a quick dip.
            if (shown != null) alpha.animateTo(0f, if (featuredArt == null) tween(FEATURED_LEAVE_MS, easing = LinearEasing) else tween(FEATURED_DIP_MS, easing = LinearOutSlowInEasing))
            shown = featuredArt
            alpha.snapTo(0f)
        }
        if (shown != null) {
            if (featuredFaint) alpha.animateTo(FEATURED_FAINT, tween(FEATURED_LEAVE_MS, easing = LinearEasing))
            else alpha.animateTo(1f, tween(FEATURED_DIP_MS, easing = FastOutSlowInEasing))
        }
    }

    // A plugin's art has its title, synopsis and logos baked in: below the top it would mix with
    // the rows' titles, so it darkens while the user is down in the apps and rows.
    val dim by animateFloatAsState(
        if (dimPlugin && settings.wallpaperBase == WallpaperBase.PLUGIN) PLUGIN_DIM else 0f,
        tween(PLUGIN_DIM_MS), label = "pluginDim",
    )

    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val current = shown
            val t = alpha.value
            // Over a solid color (the default), or on a low-RAM TV, a fading highlight is one opaque
            // image with the fade in its color filter: nothing to blend, nothing drawn under it.
            if (current != null && (image == null || lowRam)) {
                val under = if (image == null) solid else Color.Black
                drawCropped(current, colorFilter = if (t < 1f) ColorFilter.lighting(Color(t, t, t), Color(under.red * (1 - t), under.green * (1 - t), under.blue * (1 - t))) else null)
                return@drawBehind
            }
            // Under a fading highlight: the wallpaper.
            if (current == null || t < 1f) {
                if (image != null) drawCropped(image) else drawRect(solid)
            }
            if (current != null) {
                drawCropped(current, alpha = t)
                return@drawBehind
            }
            if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
            // Top scrim so the clock and icons stay legible on any background.
            val scrimHeight = size.height * 0.3f
            drawRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), endY = scrimHeight),
                size = Size(size.width, scrimHeight),
            )
        },
    )
}

/** The custom wallpaper once read; [image] is null when there is none that can be shown. */
private class CustomImage(val image: ImageBitmap?)

/** Draws [image] like ContentScale.Crop (centered, filling the area) in a single call. */
private fun DrawScope.drawCropped(image: ImageBitmap, alpha: Float = 1f, colorFilter: ColorFilter? = null) {
    val scale = max(size.width / image.width, size.height / image.height)
    val srcW = (size.width / scale).roundToInt().coerceAtMost(image.width)
    val srcH = (size.height / scale).roundToInt().coerceAtMost(image.height)
    drawImage(
        image = image,
        srcOffset = IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha,
        colorFilter = colorFilter,
    )
}

/** The default artwork at the screen's width (1280 px on a 720p TV: 3.7 MB instead of 8 MB), decoded once per process. */
@Volatile private var defaultCache: Pair<Int, ImageBitmap>? = null

private suspend fun defaultWallpaper(res: Resources, targetWidth: Int): ImageBitmap = withContext(Dispatchers.IO) {
    defaultCache?.takeIf { it.first == targetWidth }?.let { return@withContext it.second }
    val full = BitmapFactory.decodeResource(res, R.drawable.wallpaper_default, BitmapFactory.Options().apply { inScaled = false })
    val bitmap = fitWidth(full, targetWidth)
    bitmap.prepareToDraw()
    bitmap.asImageBitmap().also { defaultCache = targetWidth to it }
}

/** Scales down to [targetWidth] (never up), recycling the larger original. */
private fun fitWidth(bitmap: Bitmap, targetWidth: Int): Bitmap {
    if (bitmap.width <= targetWidth) return bitmap
    val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, (bitmap.height.toLong() * targetWidth / bitmap.width).toInt(), true)
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

/** The custom wallpaper at the screen's size. Files saved before 1.0.7 are the picked photo as it was. */
private suspend fun loadCustom(file: File, context: android.content.Context): ImageBitmap? = withContext(Dispatchers.IO) {
    if (!file.exists()) return@withContext null
    val metrics = context.resources.displayMetrics
    val lowRam = (context.applicationContext as app.fugueti.launcher.tv.FuguetiApp).lowRam
    // An image that does not fit in memory leaves the solid background, not a crash on every start.
    runCatching { decodeCover(metrics.widthPixels, metrics.heightPixels, maxDecodePixels(lowRam)) { file.inputStream() } }.getOrNull()
        ?.also { it.prepareToDraw() }
        ?.asImageBitmap()
}

/**
 * Debug builds: value of a `debug.*` system property (`adb shell setprop`), polled every 1.5 s.
 * Read in-process through the hidden SystemProperties.get (no `getprop` process per poll).
 */
@Composable
private fun debugProp(name: String): String? {
    val context = LocalContext.current
    if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return null
    val value by produceState<String?>(null, name) {
        val get = runCatching { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java) }.getOrNull()
            ?: return@produceState
        while (true) {
            value = runCatching { get.invoke(null, name) as String }.getOrNull()
            kotlinx.coroutines.delay(1_500)
        }
    }
    return value?.takeIf { it.isNotEmpty() }
}

/** Each half of the dip between spotlight items (out, then in), art and text (on low-RAM TVs the art only coming back up). */
internal const val FEATURED_DIP_MS = 400
/** The art, and the text with it, leaving for the rows. */
internal const val FEATURED_LEAVE_MS = 500
/** The art's strength on the first row under the spotlight. */
private const val FEATURED_FAINT = 0.3f

/**
 * Rotates the images of the chosen Projectivy wallpaper plugin (Sofadrop...), one every
 * [PLUGIN_ROTATE_MS], only while the home screen is visible. The list is asked again every
 * [PLUGIN_REFRESH_MS], or when the user comes back from the plugin app (its settings may have changed).
 */
@Composable
private fun rememberPluginWallpaper(
    /** Chosen plugin (flattened component), "" = none saved (the first one), null = off. */
    plugin: String?,
    screenWidth: Int,
): ImageBitmap? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val image by produceState<ImageBitmap?>(null, plugin, screenWidth) {
        val provider = plugin?.let { PluginWallpapers.find(context, it.ifEmpty { null }) }
        PluginWallpapers.activePackage = provider?.component?.packageName
        if (provider == null) {
            value = null
            PluginWallpapers.current.value = null
            PluginWallpapers.settled.value = true
            return@produceState
        }
        var items = emptyList<PluginWallpapers.Item>()
        var index = 0
        var fetchedAt = 0L
        while (true) {
            // Nothing while another app is in front (a movie playing): wait until home is visible again.
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
            val now = System.currentTimeMillis()
            val stale = PluginWallpapers.stale.getAndUpdate { false }
            if (items.isEmpty() || stale || now - fetchedAt > PLUGIN_REFRESH_MS) {
                items = PluginWallpapers.fetch(context, provider.component).filter(PluginWallpapers::isSupported).shuffled()
                fetchedAt = now
                index = 0
            }
            if (items.isNotEmpty()) {
                val item = items[index++ % items.size]
                PluginWallpapers.decode(context, provider.component, item, screenWidth)?.let {
                    it.prepareToDraw()
                    value = it.asImageBitmap()
                    PluginWallpapers.current.value = item.takeIf { i -> i.actionUri != null }
                }
            }
            PluginWallpapers.settled.value = true
            // Wake early when the plugin app is opened, so its new list shows as soon as home is back.
            withTimeoutOrNull(if (items.isEmpty()) PLUGIN_RETRY_MS else PLUGIN_ROTATE_MS) { PluginWallpapers.stale.first { it } }
            // Woken by the launch, home is still on screen for a moment: let the plugin app come to the
            // front first, so the list is asked when the user comes back, not before.
            if (PluginWallpapers.stale.value) {
                withTimeoutOrNull(5_000) { lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) } }
            }
        }
    }
    return image
}

private const val PLUGIN_ROTATE_MS = 30_000L
private const val PLUGIN_RETRY_MS = 15_000L
private const val PLUGIN_REFRESH_MS = 30 * 60_000L

private const val PLUGIN_DIM = 0.9f
private const val PLUGIN_DIM_MS = 300
