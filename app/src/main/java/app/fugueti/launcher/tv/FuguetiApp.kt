package app.fugueti.launcher.tv

import android.app.ActivityManager
import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
import app.fugueti.launcher.tv.data.AppImageLoader
import app.fugueti.launcher.tv.data.AppRepository
import app.fugueti.launcher.tv.data.ChannelRepository
import app.fugueti.launcher.tv.data.LauncherPrefs
import app.fugueti.launcher.tv.data.WeatherRepository
import app.fugueti.launcher.tv.data.FeaturedRepository
import app.fugueti.launcher.tv.ui.home.HomeUiState

/**
 * Process-wide state. The home Activity is destroyed often on TVs (low memory, "Don't keep
 * activities"); keeping caches and repositories here makes coming back home cheap: banners stay
 * decoded, the weather is not fetched again and the first frame already shows the last grid.
 */
class FuguetiApp : Application(), SingletonImageLoader.Factory {

    /** `ActivityManager.isLowRamDevice()`: e.g. 1.5 GB TCL/Realtek TVs. Shrinks caches. */
    val lowRam: Boolean by lazy { getSystemService(ActivityManager::class.java).isLowRamDevice }

    val imageLoader by lazy { AppImageLoader(this, lowRam) }
    val appRepository by lazy { AppRepository(this) }
    val prefs by lazy { LauncherPrefs(this) }
    val weather by lazy { WeatherRepository(java.io.File(cacheDir, "weather.json")) }
    val featured by lazy { FeaturedRepository(this) }
    val channels by lazy { ChannelRepository(this, getString(R.string.row_watch_next), maxPerRow = if (lowRam) 15 else 30) }

    /**
     * Package changes for the whole process life, not only while home is on screen: packs update
     * in the background while another app plays.
     */
    override fun onCreate() {
        super.onCreate()
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                val pkg = intent.data?.schemeSpecificPart ?: return
                imageLoader.forgetPack(pkg)
                // Gone for good (not an update): its icon choice and picked picture go too.
                if (intent.action == android.content.Intent.ACTION_PACKAGE_REMOVED &&
                    !intent.getBooleanExtra(android.content.Intent.EXTRA_REPLACING, false)
                ) scope.launch { prefs.setAppIcon(pkg, null) }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_PACKAGE_ADDED)
            addAction(android.content.Intent.ACTION_PACKAGE_REMOVED)
            addAction(android.content.Intent.ACTION_PACKAGE_CHANGED)
            addAction(android.content.Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        androidx.core.content.ContextCompat.registerReceiver(this, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Last state shown, so a recreated Activity starts with the grid instead of an empty frame. */
    @Volatile var lastHomeState: HomeUiState? = null

    /** Coil (channel posters): bounded caches, no crossfade (one less animation per poster). */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (lowRam) 0.10 else 0.20).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("img")).maxSizeBytes(64L shl 20).build() }
            // Posters are photos: RGB_565 halves their memory and banding does not show.
            .allowRgb565(lowRam)
            .crossfade(false)
            // At most 2 posters decoded at a time: entering a row started ~30 decodes on 4–5 threads
            // and the Sony's UI thread went without CPU (844 ms frame); posters now arrive in turn.
            .decoderCoroutineContext(Dispatchers.IO.limitedParallelism(2))
            .build()
}
