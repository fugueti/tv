package app.fugueti.launcher.tv.data

import android.content.Intent

/**
 * An activity the launcher can open (one per package).
 *
 * Plain model (no Drawable) so it can be tested on the JVM; images are loaded on demand by
 * [AppImageLoader].
 */
data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    /** true when the activity declares the LEANBACK_LAUNCHER category (an app made for TV). */
    val isLeanback: Boolean,
    /** Used as the image cache key: changes when the app is updated. */
    val lastUpdateTime: Long = 0L,
    /** Default grid order: apps installed first appear first. */
    val firstInstallTime: Long = 0L,
) {
    val key: String get() = "$packageName/$activityName"

    fun launchIntent(): Intent =
        Intent(Intent.ACTION_MAIN)
            .addCategory(if (isLeanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
            .setClassName(packageName, activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}
