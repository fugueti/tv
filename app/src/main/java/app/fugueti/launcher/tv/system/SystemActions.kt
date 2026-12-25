package app.fugueti.launcher.tv.system

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ActivityNotFoundException
import android.os.Build
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import app.fugueti.launcher.tv.R

/**
 * System shortcuts opened from the home screen. Inputs and Sleep menus vary by manufacturer (TCL
 * opens windows through a service; Sony has a Timers activity); otherwise we fall back to AOSP.
 */
class SystemActions(private val context: Context) {
    private val pm = context.packageManager

    fun search() {
        val assist = Intent("android.intent.action.ASSIST")
        val voice = Intent(Intent.ACTION_VOICE_COMMAND)
        if (!startFirstResolvable(assist, voice)) toast(R.string.unavailable)
    }

    fun openInputs() {
        // TCL's input key opens the source list as a window, not as an activity.
        if (startService(Intent("com.tcl.insrc.SHOW_WINDOW").setClassName("com.tcl.tv", "com.tcl.sourcemenu.insrc.ShowWindowService"))) return
        if (!startFirstResolvable(Intent("com.android.tv.action.VIEW_INPUTS"))) toast(R.string.unavailable)
    }

    /**
     * Opens the manufacturer menu that holds the sleep timer. We avoid Sony's sleep broadcast and
     * SleepTimerService (they turn the set off / apply the timer) and screensavers.
     */
    fun openSleepTimer() {
        val tclOptions = Intent("com.tcl.settings.SHOW_WINDOW")
            .setClassName("com.tcl.settings", "com.tcl.settings.ShowWindowService")
            .putExtra("Type", "Option")
        if (startService(tclOptions)) return
        val sonyTimers = Intent(Intent.ACTION_MAIN)
            .setClassName("com.sony.dtv.timers", "com.sony.dtv.activity.TimersMainActivity")
        if (startFirstResolvable(sonyTimers)) return
        if (startStandardTimers()) return
        toast(R.string.unavailable)
    }

    /** TCL's quick "TV Settings" panel (Picture, Audio, System); no Type opens one page alone. */
    private fun tclSettingsWindow() = Intent("com.tcl.settings.SHOW_WINDOW")
        .setClassName("com.tcl.settings", "com.tcl.settings.ShowWindowService")
        .putExtra("Type", "Settings")

    /**
     * Starts the screensaver chosen in the TV settings now. SystemUI's Somnambulator is the public
     * "start dreaming" entry (what the Daydream shortcut uses); no permission, nothing is changed.
     */
    fun startScreensaver() {
        val dream = Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator")
        // Sandman does nothing when screensavers are off or the chosen one (and the default) is gone
        // or disabled: send the user to the screensaver settings instead of a silent no-op.
        if (screensaverReady() && startFirstResolvable(dream)) return
        toast(R.string.screensaver_off)
        if (!startFirstResolvable(Intent(Settings.ACTION_DREAM_SETTINGS), Intent(Settings.ACTION_SETTINGS))) toast(R.string.unavailable)
    }

    // Hidden keys: newer Android may refuse to read them, then the system decides alone.
    private fun screensaverReady(): Boolean = runCatching { readScreensaverReady() }.getOrDefault(true)

    private fun readScreensaverReady(): Boolean {
        val resolver = context.contentResolver
        if (Settings.Secure.getInt(resolver, "screensaver_enabled", 1) == 0) return false
        val names = listOfNotNull(
            Settings.Secure.getString(resolver, "screensaver_components"),
            Settings.Secure.getString(resolver, "screensaver_default_component"),
        ).flatMap { it.split(',') }
        val candidates = names.mapNotNull { android.content.ComponentName.unflattenFromString(it.trim()) }
        // Unknown setup (nothing readable): let the system decide.
        if (candidates.isEmpty()) return true
        return candidates.any { component ->
            val info = runCatching { pm.getServiceInfo(component, 0) }.getOrNull()
            info != null && info.enabled && info.applicationInfo.enabled
        }
    }

    /**
     * Wi-Fi, Bluetooth, Sound, Picture or All apps in the TV settings; Settings home when the TV has no such page.
     * TV Settings has no Bluetooth page (its pairing screen answers CONNECT_INPUT) and no public
     * Display page: Google TV keeps it with sound (DisplaySoundActivity); Sony's Picture menu is not
     * reachable as AOSP pages: Sony and TCL get their own menus.
     */
    fun openSystemPage(item: app.fugueti.launcher.tv.data.TopBarItem) {
        val pages = when (item) {
            app.fugueti.launcher.tv.data.TopBarItem.WIFI -> listOf(Intent(Settings.ACTION_WIFI_SETTINGS))
            app.fugueti.launcher.tv.data.TopBarItem.BLUETOOTH -> listOf(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                Intent("com.google.android.intent.action.CONNECT_INPUT"),
            )
            app.fugueti.launcher.tv.data.TopBarItem.SOUND -> {
                // Manufacturer picture/sound menus first: the AOSP sound page only has system sounds.
                if (startService(tclSettingsWindow())) return
                listOf(Intent("com.sony.dtv.base.soundsettings"), Intent(Settings.ACTION_SOUND_SETTINGS))
            }
            app.fugueti.launcher.tv.data.TopBarItem.DISPLAY -> {
                if (startService(tclSettingsWindow())) return
                listOf(
                Intent("com.sony.dtv.base.picturesettings"),
                Intent(Settings.ACTION_DISPLAY_SETTINGS),
                Intent(Intent.ACTION_MAIN).setClassName(TV_SETTINGS, "$TV_SETTINGS.device.displaysound.DisplaySoundActivity"),
                )
            }
            // Every installed app, sideloaded ones included, without adding them to the home screen.
            app.fugueti.launcher.tv.data.TopBarItem.ALL_APPS -> listOf(
                Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS),
                Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS),
            )
            else -> return
        }
        if (!startFirstResolvable(*(pages + Intent(Settings.ACTION_SETTINGS)).toTypedArray())) toast(R.string.unavailable)
    }

    /** The account's page in TV Settings (sync, remove); falls back to Add account, then Settings. */
    fun openAccount(name: String) {
        val account = Account(name, GOOGLE_ACCOUNT)
        // Settings.ACTION_ACCOUNT_SYNC_SETTINGS is hidden in the SDK; TV Settings (AOSP and Sony) has it.
        // AOSP TV Settings (and Sony's copy) read "account_name"; phone Settings reads "account".
        val sync = Intent("android.settings.ACCOUNT_SYNC_SETTINGS").putExtra("account_name", name).putExtra("account", account)
        val add = Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf(GOOGLE_ACCOUNT))
        if (!startFirstResolvable(sync, add, Intent(Settings.ACTION_SETTINGS))) toast(R.string.unavailable)
    }

    /**
     * Whether [name] is still on the TV. Android 8+ shows an app only the accounts the user picked
     * for it (the chooser grants that), so this needs no permission there. Android 7 would need
     * GET_ACCOUNTS: there the saved choice is kept as is.
     */
    fun hasAccount(name: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return runCatching { AccountManager.get(context).getAccountsByType(GOOGLE_ACCOUNT).any { it.name == name } }.getOrDefault(true)
    }

    fun openSettings() {
        if (!startFirstResolvable(Intent(Settings.ACTION_SETTINGS))) toast(R.string.unavailable)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        if (!startFirstResolvable(intent)) toast(R.string.unavailable)
    }

    /** True when Google Play installed [packageName] (its page then opens from the app menu). */
    fun installedFromPlay(packageName: String): Boolean = runCatching {
        val installer = if (android.os.Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(packageName).installingPackageName
            else @Suppress("DEPRECATION") pm.getInstallerPackageName(packageName)
        installer == PLAY_STORE
    }.getOrDefault(false)

    /** The app's page in the Play Store (the TV store app), else on the web. */
    fun openPlayStore(packageName: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).setPackage(PLAY_STORE)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
        if (!startFirstResolvable(market, web)) toast(R.string.unavailable)
    }

    fun uninstall(packageName: String) {
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$packageName"))
        if (!startFirstResolvable(intent)) toast(R.string.unavailable)
    }

    /** @return false when the TV has no browser (the UI then shows a QR code). */
    /** Installed Projectivy wallpaper plugins, for the Wallpaper menu. */
    suspend fun wallpaperPlugins(): List<PluginWallpapers.Provider> = PluginWallpapers.providers(context)

    fun openUrl(url: String): Boolean = startFirstResolvable(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun startStandardTimers(): Boolean {
        val timers = Intent("android.intent.action.SHOW_TIMERS")
        val info = pm.resolveActivity(timers, 0)?.activityInfo ?: return false
        val pkg = info.packageName ?: return false
        // Framework stubs, SystemUI and screensavers are not real timers.
        if (pkg == "com.google.android.tv.frameworkpackagestubs" || pkg == "com.android.systemui" ||
            pkg.startsWith("com.android.dreams")
        ) return false
        return start(timers.setClassName(pkg, info.name))
    }

    private fun startFirstResolvable(vararg intents: Intent): Boolean =
        intents.any { it.resolveActivity(pm) != null && start(it) }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "No permission for ${intent.action}", e)
        false
    }

    private fun startService(intent: Intent): Boolean {
        if (pm.resolveService(intent, 0) == null) return false
        return try {
            context.startService(intent) != null
        } catch (e: Exception) {
            Log.w(TAG, "service ${intent.component} failed", e)
            false
        }
    }

    fun toast(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val GOOGLE_ACCOUNT = "com.google"
        private const val TV_SETTINGS = "com.android.tv.settings"
        private const val TAG = "SystemActions"
    }
}

private const val PLAY_STORE = "com.android.vending"
