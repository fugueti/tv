package app.fugueti.launcher.tv.system

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import app.fugueti.launcher.tv.BuildConfig

/**
 * "Set as default home" (both builds). Uses only what the system offers to any app:
 * the home role dialog (Android 10+), else the default-apps screens in Settings. Google TV has
 * neither, so the caller then shows the fugueti.app/tv guide (ADB from a computer). Fugueti never
 * changes the default itself (see the non-invasive policy).
 */
object DefaultHome {
    // The site's ADB steps name each build's own package: Play method step 3, or the ADB method's step.
    val GUIDE_URL = if (BuildConfig.PLAY_STORE) "https://fugueti.app/tv/#default-home" else "https://fugueti.app/tv/#adb-home"

    /** Google TV's launcher: Home keeps opening it even when Fugueti holds the home role. */
    private const val GOOGLE_TV_LAUNCHER = "com.google.android.apps.tv.launcherx"

    /** Google TV with its launcher still enabled (the <queries> HOME entry makes it visible). */
    fun googleTvLauncherEnabled(context: Context): Boolean =
        runCatching { context.packageManager.getApplicationInfo(GOOGLE_TV_LAUNCHER, 0).enabled }.getOrDefault(false)

    fun isDefault(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == context.packageName
    }

    /** The home role request, when this TV has a dialog for it (needs startActivityForResult). */
    fun roleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roles = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roles.isRoleAvailable(RoleManager.ROLE_HOME) || roles.isRoleHeld(RoleManager.ROLE_HOME)) return null
        return roles.createRequestRoleIntent(RoleManager.ROLE_HOME).takeIf { it.resolves(context) }
    }

    /** A Settings screen where the user can pick the home app, if this TV has one. */
    fun settingsIntent(context: Context): Intent? =
        listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            .map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            .firstOrNull { it.resolves(context) }

    /**
     * TV Settings on Android 9 (TCL, Sony) answers these actions with an `EmptyStubActivity` that
     * closes at once, so a click would do nothing: such stubs don't count.
     */
    private fun Intent.resolves(context: Context): Boolean =
        context.packageManager.queryIntentActivities(this, PackageManager.MATCH_DEFAULT_ONLY)
            .any { !it.activityInfo.name.contains("Stub", ignoreCase = true) }
}
