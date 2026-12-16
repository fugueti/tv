package app.fugueti.launcher.tv.ui.home

import app.fugueti.launcher.tv.data.TopBarLayout
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Highlight block (logo or title, details, two lines of synopsis, Resume). With focus on Resume,
 * ◀ ▶ switch items; it rotates by itself otherwise (HomeScreen).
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
    modifier: Modifier = Modifier,
) {
    val logo by produceState<ImageBitmap?>(null, item.logo) {
        value = item.logo?.let { f -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } }
    }
    // Fixed height (with or without logo, details or synopsis) so switching items never moves the
    // grid; the full-width grid cell would force the width, so the Box lets the text keep 520 dp.
    Box(modifier.fillMaxWidth().height(HeroHeight), contentAlignment = Alignment.BottomStart) {
    Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.heightIn(min = 64.dp), contentAlignment = Alignment.BottomStart) {
            val l = logo
            if (l != null) {
                Image(l, contentDescription = item.title, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.height(64.dp).widthIn(max = 320.dp))
            } else {
                Text(item.title, fontSize = 26.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 30.sp)
            }
        }
        if (item.info.isNotBlank()) Text(item.info, fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
        if (item.description.isNotBlank()) Text(
            item.description, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 2,
            overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
            // Same pill as the top-bar shortcuts: icons at rest, the focused one fills with its name.
            // ◀ on Resume and ▶ on Dismiss step to the previous / next item.
            // Idle, Resume keeps its name (no fill); the pill's fixed width already fits it.
            var pillFocused by remember { mutableStateOf(false) }
            Box(Modifier.onFocusChanged { pillFocused = it.hasFocus; onFocus(it.hasFocus) }) {
                PillStyle(pillStyle) {
                    ShortcutPill(listOf(R.string.featured_resume, R.string.featured_dismiss), itemPadding = 8.dp) {
                        HomeIcon(R.drawable.ic_play, R.string.featured_resume, onOpen, itemPadding = 8.dp, restLabel = !pillFocused,
                            modifier = Modifier.stepOn(Key.DirectionLeft, count) { onStep(-1) })
                        HomeIcon(R.drawable.ic_close, R.string.featured_dismiss, onDismiss, itemPadding = 8.dp,
                            modifier = Modifier.stepOn(Key.DirectionRight, count) { onStep(1) })
                    }
                }
            }
            if (count > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(count) { i ->
                    Box(Modifier.size(if (i == index) 8.dp else 6.dp).background(Color.White.copy(alpha = if (i == index) 0.95f else 0.4f), CircleShape))
                }
            }
        }
    }
    }
}

private fun Modifier.stepOn(key: Key, count: Int, step: () -> Unit) = onPreviewKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && e.key == key && count > 1) { step(); true } else false
}

private val HeroHeight = 196.dp

/**
 * The highlight's art at the screen width with the legibility shading baked in (darker on the
 * left behind the text, fading to [fade] at the bottom behind the rows): drawn, it is one image,
 * exactly like a wallpaper. RGB_565 on low-RAM TVs (photos, no visible banding).
 */
suspend fun loadFeaturedArt(file: File, fade: Color, lowRam: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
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
    // Overall dim (bright thumbnails full of text), then strong shading behind the text on the left.
    canvas.drawColor(alpha(0.4f))
    paint.shader = LinearGradient(0f, 0f, w * 0.7f, 0f, intArrayOf(alpha(0.95f), alpha(0.75f), alpha(0f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = LinearGradient(0f, h * 0.38f, 0f, h * 0.78f, alpha(0f), alpha(1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    // Top band for the clock and icons, like the wallpaper's scrim.
    paint.shader = LinearGradient(0f, 0f, 0f, h * 0.18f, 0x99000000.toInt(), 0, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h * 0.18f, paint)
    out.prepareToDraw()
    out.asImageBitmap()
}

/** Widest decoded spotlight art (px); larger files are scaled down while decoding. */
private const val ART_MAX_WIDTH = 1280
