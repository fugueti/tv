package app.fugueti.launcher.tv.ui.home

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.LauncherSettings
import app.fugueti.launcher.tv.data.WallpaperBase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Home screen background: illustration, solid color or user image. In dynamic mode the focused
 * app's color tints the background (blended into a solid color; a translucent veil over images).
 */
@Composable
fun Wallpaper(settings: LauncherSettings, customFile: File, focusedColor: Color?) {
    val dynamic = settings.wallpaperDynamic && focusedColor != null
    val tint by animateColorAsState(
        targetValue = if (dynamic) focusedColor!! else Color.White,
        animationSpec = tween(600),
        label = "wallpaperTint",
    )
    val custom by produceState<ImageBitmap?>(null, settings.wallpaperBase, settings.customWallpaperVersion) {
        value = if (settings.wallpaperBase == WallpaperBase.CUSTOM) loadScaled(customFile) else null
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            settings.wallpaperBase == WallpaperBase.SOLID -> {
                val base = Color(settings.wallpaperColor)
                Box(Modifier.fillMaxSize().background(if (dynamic) lerp(base, tint, 0.55f) else base))
            }
            custom != null -> Image(
                bitmap = custom!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Image(
                painter = painterResource(R.drawable.wallpaper_default),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Dynamic over an image: translucent veil in the focused app's color (blend filters such as
        // Multiply are not consistent across Android TV versions).
        if (dynamic && settings.wallpaperBase != WallpaperBase.SOLID) {
            Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.35f)))
        }
        // Top scrim so the clock and icons stay legible on any background.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.3f to Color.Transparent),
            ),
        )
    }
}

/** Decodes downsampled to ~1920px wide (camera photos would blow the memory budget). */
private suspend fun loadScaled(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
    if (!file.exists()) return@withContext null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 1920) sample *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}
