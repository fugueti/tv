package app.fugueti.launcher.tv

import app.fugueti.launcher.tv.system.PluginWallpapers
import android.accounts.Account
import android.accounts.AccountManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.fugueti.launcher.tv.data.ChannelRepository
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.TvProgram
import app.fugueti.launcher.tv.system.SystemActions
import app.fugueti.launcher.tv.system.Updates
import app.fugueti.launcher.tv.ui.components.LocalAppImageLoader
import app.fugueti.launcher.tv.ui.home.HomeScreen
import app.fugueti.launcher.tv.ui.home.HomeViewModel
import app.fugueti.launcher.tv.ui.theme.FuguetiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels { HomeViewModel.Factory }
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private lateinit var system: SystemActions

    private val requestTvListings = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshChannels()
        if (!granted) toast(getString(R.string.rows_permission_denied))
    }

    /** System account chooser: picking an account also makes it visible to Fugueti (Android 8+). */
    private val chooseAccount = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.let(viewModel::setProfileAccount)
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(::saveCustomWallpaper)
    }

    /** The app whose icon the next picked image replaces (Change icon → Choose image). */
    private var iconTarget: String? = null
    private val pickIconImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pkg = iconTarget
        if (uri != null && pkg != null) saveCustomIcon(pkg, uri)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        iconTarget?.let { outState.putString(ICON_TARGET, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The picker may outlive this process (low-RAM TVs); its result is delivered after onCreate.
        iconTarget = savedInstanceState?.getString(ICON_TARGET)
        // Process-wide: the banner cache survives the Activity being destroyed.
        val imageLoader = (application as FuguetiApp).imageLoader
        system = SystemActions(this)
        // Google Play updates the Play build; only the GitHub build checks its releases.
        if (!BuildConfig.PLAY_STORE) Updates.init(this)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.prefs.saveFailed.collect { toast(getString(R.string.settings_not_saved)) }
            }
        }

        // We are the home screen: Back with nothing open does nothing.
        onBackPressedDispatcher.addCallback(this) { }

        setContent {
            FuguetiTheme {
                CompositionLocalProvider(LocalAppImageLoader provides imageLoader) {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    // Straight from the saved settings: the home state also waits for the TV channels
                    // (slow on Sony), and tiles must not wait for those.
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        viewModel.prefs.settings.map { it.iconPack }.distinctUntilChanged().collect { imageLoader.usePack(it) }
                    }
                    androidx.compose.runtime.SideEffect {
                        imageLoader.useOverrides(state.settings.appIcons)
                        imageLoader.useBannerColumns(app.fugueti.launcher.tv.data.appGrid(app.fugueti.launcher.tv.data.AppStyle.BANNER, state.settings.appScale, resources.configuration.screenWidthDp - 96f).imageColumns)
                    }
                    HomeScreen(
                        state = state,
                        viewModel = viewModel,
                        system = system,
                        homePresses = homePresses,
                        onLaunch = ::launch,
                        onOpenProgram = ::openProgram,
                        onRequestChannels = { requestTvListings.launch(ChannelRepository.PERMISSION) },
                        onPickWallpaper = ::pickWallpaper,
                        onPickIconImage = ::pickIcon,
                        onProfile = ::openProfile,
                        onChooseAccount = ::chooseProfileAccount,
                    )
                }
            }
        }
        // The wallpaper covers the whole window: drop the theme background after the first frame
        // (kept for the cold start) so the GPU does not paint one more full-screen layer each frame.
        window.decorView.post { window.setBackgroundDrawable(null) }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshChannels()
        viewModel.onScreenResumed()
        // Package and account lookups are IPC calls: off the main thread, so they do not delay
        // the first frame when returning Home.
        val account = viewModel.uiState.value.settings.profileAccount
        lifecycleScope.launch(Dispatchers.IO) {
            syncLauncherEntry()
            // The account may have been removed in TV Settings meanwhile.
            if (account != null && !system.hasAccount(account)) withContext(Dispatchers.Main) {
                if (viewModel.uiState.value.settings.profileAccount == account) viewModel.setProfileAccount(null)
            }
        }
    }

    /**
     * While Fugueti is the default home screen it hides from other launchers' app lists (like a
     * system app). When it is not the default (e.g. a TV that keeps its stock launcher), the entry
     * comes back so it can still be opened.
     */
    private fun syncLauncherEntry() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val isDefaultHome = packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == packageName
        val entry = ComponentName(this, "app.fugueti.launcher.tv.LauncherEntry")
        val wanted = if (isDefaultHome) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        if (packageManager.getComponentEnabledSetting(entry) != wanted) {
            packageManager.setComponentEnabledSetting(entry, wanted, PackageManager.DONT_KILL_APP)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePresses.tryEmit(Unit)
        }
    }

    private fun launch(app: InstalledApp) {
        try {
            startActivity(app.launchIntent())
            PluginWallpapers.onAppLaunched(app.packageName)
        } catch (_: ActivityNotFoundException) {
            // No TV app takes the input's passthrough URI: the system's input list instead.
            if (app.isInput) system.openInputs() else toast(getString(R.string.error_launch, app.label))
        } catch (_: SecurityException) {
            toast(getString(R.string.error_launch, app.label))
        }
    }

    /** Opens the program through the intent the app stored in its channel; without one, opens the app itself. */
    private fun openProgram(program: TvProgram) {
        val direct = program.intentUri?.let(::channelIntent)
        val fallback = packageManager.getLeanbackLaunchIntentForPackage(program.packageName)
            ?: packageManager.getLaunchIntentForPackage(program.packageName)
        for (intent in listOfNotNull(direct, fallback)) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: RuntimeException) {
                // Not only "not found" and "not allowed": the link is another app's, and e.g. a file://
                // one throws FileUriExposedException. The app itself still opens.
                android.util.Log.w("MainActivity", "cannot open ${program.packageName}", e)
            }
        }
        toast(getString(R.string.error_launch, program.title))
    }

    /** The link of a card, as another app wrote it: it opens a screen and grants no access to files. */
    private fun channelIntent(uri: String): Intent? =
        runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrNull()?.apply {
            selector = null
            flags = flags and (
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                ).inv()
        }

    /** Linked: the account's page in TV Settings; otherwise the chooser. */
    private fun openProfile() {
        val account = viewModel.uiState.value.settings.profileAccount
        if (account != null) system.openAccount(account) else chooseProfileAccount()
    }

    private fun chooseProfileAccount() {
        val current = viewModel.uiState.value.settings.profileAccount?.let { Account(it, SystemActions.GOOGLE_ACCOUNT) }
        @Suppress("DEPRECATION")
        val intent = AccountManager.newChooseAccountIntent(current, null, arrayOf(SystemActions.GOOGLE_ACCOUNT), null, null, null, null)
        try {
            chooseAccount.launch(intent)
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.unavailable))
        }
    }

    private fun pickWallpaper() {
        try {
            pickImage.launch("image/*")
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.wallpaper_no_picker))
        }
    }

    private fun pickIcon(packageName: String) {
        iconTarget = packageName
        try {
            pickIconImage.launch("image/*")
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.wallpaper_no_picker))
        }
    }

    /**
     * Saves the picture as the app's icon: cropped to a square, or to 16:9 when it is wide (it then
     * fills the banner), and scaled down to 512 px so the tiles load fast.
     */
    private fun saveCustomIcon(packageName: String, uri: Uri) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    // Bounds first, then a decode near the target size: a 48 MP photo would not fit in memory.
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    // The long side counts too: a 20000x800 panorama must not decode at full width.
                    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512 ||
                        maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                    val raw = contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }!!
                    // Phone photos are stored sideways with an EXIF rotation.
                    val degrees = runCatching {
                        contentResolver.openInputStream(uri)!!.use {
                            when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                                else -> 0
                            }
                        }
                    }.getOrDefault(0)
                    val src = if (degrees == 0) raw else android.graphics.Bitmap.createBitmap(
                        raw, 0, 0, raw.width, raw.height, android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }, true,
                    )
                    val wide = src.width.toDouble() / src.height >= 1.4
                    val (cw, ch) = if (wide) {
                        if (src.width * 9 > src.height * 16) src.height * 16 / 9 to src.height else src.width to src.width * 9 / 16
                    } else minOf(src.width, src.height).let { it to it }
                    val crop = android.graphics.Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch)
                    val scale = minOf(1.0, 512.0 / maxOf(cw, ch))
                    val out = android.graphics.Bitmap.createScaledBitmap(crop, (cw * scale).toInt().coerceAtLeast(1), (ch * scale).toInt().coerceAtLeast(1), true)
                    val file = app.fugueti.launcher.tv.data.customIconFile(this@MainActivity, packageName)
                    file.parentFile?.mkdirs()
                    // Written aside first: a failed encode must not destroy the icon in use.
                    val tmp = java.io.File(file.parentFile, file.name + ".tmp")
                    val ok = tmp.outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    if (!ok || !tmp.renameTo(file)) { tmp.delete(); error("PNG not written") }
                    true
                }.getOrDefault(false)
            }
            if (saved) viewModel.setAppIcon(packageName, app.fugueti.launcher.tv.data.IconChoice.image().encode())
            else toast(getString(R.string.icon_image_failed))
        }
    }

    /**
     * Keeps a copy in app storage (the original may be deleted or become inaccessible), upright and
     * at the screen's size: a camera photo as is was decoded whole on every start and bloated backups.
     */
    private fun saveCustomWallpaper(uri: Uri) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val target = viewModel.prefs.customWallpaperFile
                    val tmp = java.io.File(target.parentFile, target.name + ".tmp")
                    // At least 1080p, so a backup made on a 720p TV still looks right on a larger one.
                    val metrics = resources.displayMetrics
                    val width = maxOf(1920, metrics.widthPixels)
                    val height = (width.toLong() * metrics.heightPixels / metrics.widthPixels).toInt()
                    val bitmap = app.fugueti.launcher.tv.data.decodeCover(
                        width, height, app.fugueti.launcher.tv.data.maxDecodePixels((application as FuguetiApp).lowRam),
                    ) { contentResolver.openInputStream(uri)!! } ?: error("not an image")
                    val ok = tmp.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
                    bitmap.recycle()
                    if (!ok || !tmp.renameTo(target)) { tmp.delete(); error("wallpaper not written") }
                    true
                }.getOrDefault(false)
            }
            if (saved) viewModel.onCustomWallpaperSaved() else toast(getString(R.string.wallpaper_failed))
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val ICON_TARGET = "icon_target"
    }
}
