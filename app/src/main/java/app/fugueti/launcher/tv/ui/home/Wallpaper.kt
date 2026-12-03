package app.fugueti.launcher.tv.ui.home

import android.content.res.Resources
import android.graphics.Bitmap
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
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.LauncherSettings
import app.fugueti.launcher.tv.data.WallpaperBase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Home screen background: solid color, illustration (still or live sky) or user image.
 *
 * TVs repaint the whole 1080p/720p window every frame (no partial updates), so everything here is
 * one draw pass: the image and the top scrim (only over the top 30% where it is visible).
 */
@Composable
fun Wallpaper(settings: LauncherSettings, customFile: File, featuredArt: ImageBitmap? = null) {
    val context = LocalContext.current
    val screenWidth = remember(context) { context.resources.displayMetrics.widthPixels }
    val custom by produceState<ImageBitmap?>(null, settings.wallpaperBase, settings.customWallpaperVersion) {
        value = if (settings.wallpaperBase == WallpaperBase.CUSTOM) loadScaled(customFile, screenWidth) else null
    }
    val needsArtwork = settings.wallpaperBase == WallpaperBase.LIVE || settings.wallpaperBase == WallpaperBase.PICTURE ||
        (settings.wallpaperBase == WallpaperBase.CUSTOM && custom == null)
    val artwork by produceState<ImageBitmap?>(null, needsArtwork, screenWidth) {
        value = if (needsArtwork) defaultWallpaper(context.resources, screenWidth) else null
    }
    val image: ImageBitmap? = when {
        settings.wallpaperBase == WallpaperBase.SOLID -> null
        custom != null -> custom
        settings.wallpaperBase == WallpaperBase.LIVE ->
            rememberLiveSky(artwork, rememberSkyHour(debugProp("debug.fugueti.sky")?.toFloatOrNull()))
        else -> artwork
    }
    val solid = if (settings.wallpaperBase == WallpaperBase.SOLID) Color(settings.wallpaperColor) else Color.Black

    // Highlight art replaces the wallpaper (its shading is baked in). Switching items, or scrolling
    // the spotlight off screen ([featuredArt] null), dips through the wallpaper: the shown art fades
    // out, then the next fades in, so only one full-screen image is ever drawn (the GPU is the limit
    // on these TVs). Low-RAM TVs swap at once.
    val lowRam = remember(context) { (context.applicationContext as app.fugueti.launcher.tv.FuguetiApp).lowRam }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(featuredArt) {
        if (lowRam) {
            shown = featuredArt
            alpha.snapTo(1f)
            return@LaunchedEffect
        }
        if (featuredArt !== shown) {
            if (shown != null) alpha.animateTo(0f, tween(FEATURED_DIP_MS, easing = LinearOutSlowInEasing))
            shown = featuredArt
            alpha.snapTo(0f)
        }
        if (shown != null) alpha.animateTo(1f, tween(FEATURED_DIP_MS, easing = FastOutSlowInEasing))
    }

    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val current = shown
            val t = alpha.value
            // Under a fading highlight: the wallpaper (solid black by default, the cheapest).
            if (current == null || t < 1f) {
                if (image != null) drawCropped(image) else drawRect(solid)
            }
            if (current != null) {
                drawCropped(current, alpha = t)
                return@drawBehind
            }
            // Top scrim so the clock and icons stay legible on any background.
            val scrimHeight = size.height * 0.3f
            drawRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), endY = scrimHeight),
                size = Size(size.width, scrimHeight),
            )
        },
    )
}

/** Draws [image] like ContentScale.Crop (centered, filling the area) in a single call. */
private fun DrawScope.drawCropped(image: ImageBitmap, alpha: Float = 1f) {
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

/** Decodes downsampled to about the screen width (camera photos would blow the memory budget). */
private suspend fun loadScaled(file: File, targetWidth: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    if (!file.exists()) return@withContext null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?.let { fitWidth(it, targetWidth) }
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

/** Each half of the dip between spotlight items (out, then in), on TVs that are not low-RAM. */
private const val FEATURED_DIP_MS = 400
