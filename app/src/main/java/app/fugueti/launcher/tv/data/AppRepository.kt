package app.fugueti.launcher.tv.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.text.Collator

/** Lists launchable apps and re-emits whenever a package is installed, removed or updated. */
class AppRepository(context: Context) {
    private val context = context.applicationContext
    private val pm = this.context.packageManager

    val apps: Flow<List<InstalledApp>> =
        kotlinx.coroutines.flow.merge(packageChanges(), inputChanges())
            .onStart { emit(Unit) }
            .conflate()
            .map { queryApps() + queryInputs() }
            .flowOn(Dispatchers.IO)

    private val tvInputs: android.media.tv.TvInputManager? =
        if (Build.VERSION.SDK_INT >= 21) this.context.getSystemService(Context.TV_INPUT_SERVICE) as? android.media.tv.TvInputManager else null

    /**
     * External inputs (HDMI, composite…) as tiles; tuners and HDMI-CEC devices (children of an
     * HDMI input) are left out. Shown only when Fugueti → Apps → Inputs is on.
     */
    fun queryInputs(): List<InstalledApp> = runCatching {
        tvInputs?.tvInputList.orEmpty()
            .filter { it.isPassthroughInput && it.parentId == null && !it.isHidden(context) }
            .map { info ->
                val label = (info.loadCustomLabel(context) ?: info.loadLabel(context)).toString()
                InstalledApp(
                    packageName = INPUT_PREFIX + info.id,
                    activityName = "",
                    label = label,
                    isLeanback = true,
                    // After every app by default (install order), in the TV's own input order.
                    firstInstallTime = Long.MAX_VALUE,
                    inputId = info.id,
                )
            }
    }.getOrDefault(emptyList())

    private fun inputChanges(): Flow<Unit> = callbackFlow {
        val manager = tvInputs
        if (manager == null) { awaitClose { }; return@callbackFlow }
        val callback = object : android.media.tv.TvInputManager.TvInputCallback() {
            override fun onInputAdded(inputId: String) { trySend(Unit) }
            override fun onInputRemoved(inputId: String) { trySend(Unit) }
            override fun onInputUpdated(inputId: String) { trySend(Unit) }
            override fun onTvInputInfoUpdated(inputInfo: android.media.tv.TvInputInfo) { trySend(Unit) }
        }
        manager.registerCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
        awaitClose { manager.unregisterCallback(callback) }
    }

    fun queryApps(): List<InstalledApp> =
        mergeLaunchables(
            leanback = query(Intent.CATEGORY_LEANBACK_LAUNCHER, isLeanback = true),
            launcher = query(Intent.CATEGORY_LAUNCHER, isLeanback = false),
            selfPackage = LAUNCHER_PACKAGE,
        )

    private fun query(category: String, isLeanback: Boolean): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val infos: List<ResolveInfo> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        return infos.map { info ->
            val activity = info.activityInfo
            val times = installTimes(activity.packageName)
            InstalledApp(
                packageName = activity.packageName,
                activityName = activity.name,
                label = info.loadLabel(pm).toString(),
                isLeanback = isLeanback,
                lastUpdateTime = times.second,
                firstInstallTime = times.first,
            )
        }
    }

    /** (firstInstallTime, lastUpdateTime) */
    private fun installTimes(packageName: String): Pair<Long, Long> =
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            info.firstInstallTime to info.lastUpdateTime
        }.getOrDefault(0L to 0L)

    private fun packageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        // Package broadcasts come from the system and reach non-exported receivers too.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }
}

/** Base launcher id; variants (".debug", older builds) share this prefix. */
internal const val LAUNCHER_PACKAGE = "app.fugueti.launcher.tv"

/** Grid key prefix of TV input tiles (they share the apps' order and hidden lists). */
internal const val INPUT_PREFIX = "input:"

/**
 * Merges both categories: a TV (leanback) entry wins over the LAUNCHER entry of the same package;
 * the launcher itself (any package variant) is excluded. Sorted by label.
 */
internal fun mergeLaunchables(
    leanback: List<InstalledApp>,
    launcher: List<InstalledApp>,
    selfPackage: String,
    collator: Comparator<Any> = Collator.getInstance(),
): List<InstalledApp> {
    val byPackage = LinkedHashMap<String, InstalledApp>()
    for (app in leanback + launcher) {
        if (app.packageName == selfPackage || app.packageName.startsWith("$selfPackage.")) continue
        byPackage.putIfAbsent(app.packageName, app)
    }
    return byPackage.values.sortedWith(compareBy(collator) { it.label })
}
