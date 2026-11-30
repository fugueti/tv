package app.fugueti.launcher.tv.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [color] is the image's average color, used by the dynamic wallpaper. */
data class AppImage(val bitmap: ImageBitmap, val isBanner: Boolean, val color: Color)

/** Loads the app's TV banner (or its icon when there is no banner) off the main thread, with a cache. */
class AppImageLoader(context: Context) {
    private val pm = context.applicationContext.packageManager

    private val cache = object : LruCache<String, AppImage>(CACHE_BYTES) {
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
                banner.render(BANNER_W, BANNER_H, isBanner = true)
            } else {
                runCatching { pm.getActivityIcon(component) }.getOrNull()
                    ?.render(ICON_SIZE, ICON_SIZE, isBanner = false)
            }
            image?.also { cache.put(cacheKey, it) }
        }
    }

    private fun cacheKey(app: InstalledApp) = "${app.key}@${app.lastUpdateTime}"

    private fun Drawable.render(w: Int, h: Int, isBanner: Boolean): AppImage {
        val bitmap = toBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixel = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
        return AppImage(bitmap.asImageBitmap(), isBanner, Color(pixel).copy(alpha = 1f))
    }

    private companion object {
        const val BANNER_W = 320
        const val BANNER_H = 180
        const val ICON_SIZE = 144
        const val CACHE_BYTES = 24 * 1024 * 1024
    }
}
