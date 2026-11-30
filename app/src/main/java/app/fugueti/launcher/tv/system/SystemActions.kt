package app.fugueti.launcher.tv.system

import android.content.ActivityNotFoundException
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

    fun openSettings() {
        if (!startFirstResolvable(Intent(Settings.ACTION_SETTINGS))) toast(R.string.unavailable)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        if (!startFirstResolvable(intent)) toast(R.string.unavailable)
    }

    fun uninstall(packageName: String) {
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$packageName"))
        if (!startFirstResolvable(intent)) toast(R.string.unavailable)
    }

    /** @return false when the TV has no browser (the UI then shows a QR code). */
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
        Log.w(TAG, "Sem permissão para ${intent.action}", e)
        false
    }

    private fun startService(intent: Intent): Boolean {
        if (pm.resolveService(intent, 0) == null) return false
        return try {
            context.startService(intent) != null
        } catch (e: Exception) {
            Log.w(TAG, "Serviço ${intent.component} falhou", e)
            false
        }
    }

    fun toast(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val TAG = "SystemActions"
    }
}
