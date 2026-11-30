package app.fugueti.launcher.tv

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.fugueti.launcher.tv.data.AppImageLoader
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels { HomeViewModel.Factory }
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val requestTvListings = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshChannels()
        if (!granted) toast(getString(R.string.rows_permission_denied))
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(::saveCustomWallpaper)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val imageLoader = AppImageLoader(applicationContext)
        val system = SystemActions(this)
        Updates.init(this)

        // We are the home screen: Back with nothing open does nothing.
        onBackPressedDispatcher.addCallback(this) { }

        setContent {
            FuguetiTheme {
                CompositionLocalProvider(LocalAppImageLoader provides imageLoader) {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    HomeScreen(
                        state = state,
                        viewModel = viewModel,
                        system = system,
                        homePresses = homePresses,
                        onLaunch = ::launch,
                        onOpenProgram = ::openProgram,
                        onRequestChannels = { requestTvListings.launch(ChannelRepository.PERMISSION) },
                        onPickWallpaper = ::pickWallpaper,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncLauncherEntry()
        viewModel.refreshChannels()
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
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.error_launch, app.label))
        } catch (_: SecurityException) {
            toast(getString(R.string.error_launch, app.label))
        }
    }

    /** Opens the program through the intent the app stored in its channel; without one, opens the app itself. */
    private fun openProgram(program: TvProgram) {
        val direct = program.intentUri?.let { runCatching { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }.getOrNull() }
        val fallback = packageManager.getLeanbackLaunchIntentForPackage(program.packageName)
            ?: packageManager.getLaunchIntentForPackage(program.packageName)
        for (intent in listOfNotNull(direct, fallback)) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        toast(getString(R.string.error_launch, program.title))
    }

    private fun pickWallpaper() {
        try {
            pickImage.launch("image/*")
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.wallpaper_no_picker))
        }
    }

    /** Copies the image into app storage: the original may be deleted or become inaccessible. */
    private fun saveCustomWallpaper(uri: Uri) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val target = viewModel.prefs.customWallpaperFile
                    val tmp = java.io.File(target.parentFile, target.name + ".tmp")
                    contentResolver.openInputStream(uri)!!.use { input ->
                        tmp.outputStream().use { input.copyTo(it) }
                    }
                    tmp.renameTo(target)
                }.getOrDefault(false)
            }
            if (saved) viewModel.onCustomWallpaperSaved() else toast(getString(R.string.wallpaper_failed))
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
