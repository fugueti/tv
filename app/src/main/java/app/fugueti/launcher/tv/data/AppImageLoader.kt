package app.fugueti.launcher.tv.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppImage(val bitmap: ImageBitmap, val isBanner: Boolean)

/**
 * Loads the app's TV banner (or its icon when there is no banner) off the main thread, with a cache.
 * Banners are rendered at the grid tile's real size in pixels (focused zoom included), not a fixed
 * 320x180: on a 720p TV that is ~190x107, a third of the memory and texture upload.
 */
class AppImageLoader(context: Context, lowRam: Boolean = false) {
    private val pm = context.applicationContext.packageManager

    private val bannerW: Int
    private val bannerH: Int

    init {
        val dm = context.resources.displayMetrics
        // Same geometry as the home grid: 8 columns, 48 dp side margins, 12 dp gaps; ×1.2 focus zoom.
        val widthDp = dm.widthPixels / dm.density
        val tileDp = (widthDp - 2 * 48 - 7 * 12) / 8
        bannerW = (tileDp * dm.density * 1.2f).toInt().coerceIn(120, 320)
        bannerH = bannerW * 9 / 16
    }

    private val cache = object : LruCache<String, AppImage>(if (lowRam) 8 shl 20 else 16 shl 20) {
        override fun sizeOf(key: String, value: AppImage): Int =
            value.bitmap.width * value.bitmap.height * 4
    }

    fun cached(app: InstalledApp): AppImage? = cache.get(cacheKey(app))

    suspend fun load(app: InstalledApp): AppImage? {
        val cacheKey = cacheKey(app)
        cache.get(cacheKey)?.let { return it }
        return withContext(Dispatchers.IO) {
            val component = ComponentName(app.packageName, app.activityName)
            val banner = runCatching { pm.getActivityBanner(component) ?: pm.getApplicationBanner(app.packageName) }
                .getOrNull()
            val image = if (banner != null) {
                banner.render(bannerW, bannerH, isBanner = true)
            } else {
                runCatching { pm.getActivityIcon(component) }.getOrNull()
                    ?.render(ICON_SIZE, ICON_SIZE, isBanner = false)
            }
            image?.also { cache.put(cacheKey, it) }
        }
    }

    fun cachedRound(app: InstalledApp): AppImage? = cache.get(cacheKey(app) + ROUND)

    /**
     * The app's icon as a circle, [sizePx] wide, baked into one bitmap (no clipping when drawn):
     * adaptive icons fill the circle with their own layers; legacy icons sit at 70% on a disc of
     * their edge color; icons too small to look sharp (< 96 px) fall back to the banner's center.
     */
    suspend fun loadRound(app: InstalledApp, sizePx: Int): AppImage? {
        val key = cacheKey(app) + ROUND
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val component = ComponentName(app.packageName, app.activityName)
            val icon = runCatching { pm.getActivityIcon(component) }.getOrNull()
            val banner by lazy { runCatching { pm.getActivityBanner(component) ?: pm.getApplicationBanner(app.packageName) }.getOrNull() }
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val s = sizePx.toFloat()
            canvas.clipPath(Path().apply { addCircle(s / 2, s / 2, s / 2, Path.Direction.CW) })
            when {
                icon != null && Build.VERSION.SDK_INT >= 26 && icon is AdaptiveIconDrawable -> {
                    // Layers are 108 dp with the visible 72 dp in the middle: extend them by 1/4 per side.
                    val e = sizePx / 4
                    listOfNotNull(icon.background, icon.foreground).forEach {
                        it.setBounds(-e, -e, sizePx + e, sizePx + e); it.draw(canvas)
                    }
                }
                icon != null && (icon.intrinsicWidth >= MIN_SHARP_ICON || banner == null) -> {
                    canvas.drawColor(edgeColor(icon))
                    val inset = (sizePx * 0.15f).toInt()
                    icon.setBounds(inset, inset, sizePx - inset, sizePx - inset); icon.draw(canvas)
                }
                banner != null -> {
                    // Center square of the 16:9 banner, scaled to the circle.
                    val h = sizePx; val w = sizePx * 16 / 9
                    banner!!.setBounds(-(w - sizePx) / 2, 0, -(w - sizePx) / 2 + w, h); banner!!.draw(canvas)
                }
                else -> return@withContext null
            }
            out.prepareToDraw()
            AppImage(out.asImageBitmap(), isBanner = true).also { cache.put(key, it) }
        }
    }

    /** Color around the icon's edge (its own background), or white when the edge is transparent. */
    private fun edgeColor(icon: Drawable): Int {
        val b = icon.toBitmap(24, 24, Bitmap.Config.ARGB_8888)
        var r = 0L; var g = 0L; var bl = 0L; var n = 0
        for (i in 0 until 24) for (p in intArrayOf(b.getPixel(i, 0), b.getPixel(i, 23), b.getPixel(0, i), b.getPixel(23, i))) {
            if (android.graphics.Color.alpha(p) > 200) { r += android.graphics.Color.red(p); g += android.graphics.Color.green(p); bl += android.graphics.Color.blue(p); n++ }
        }
        return if (n < 24) android.graphics.Color.WHITE else android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }

    private fun cacheKey(app: InstalledApp) = "${app.key}@${app.lastUpdateTime}"

    private fun Drawable.render(w: Int, h: Int, isBanner: Boolean): AppImage {
        val bitmap = toBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.prepareToDraw()
        return AppImage(bitmap.asImageBitmap(), isBanner)
    }

    private companion object {
        const val ICON_SIZE = 144
        const val ROUND = "@round"
        const val MIN_SHARP_ICON = 96
    }
}
