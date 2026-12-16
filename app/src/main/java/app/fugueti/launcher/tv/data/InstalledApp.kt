package app.fugueti.launcher.tv.data

import android.content.Intent

/**
 * An activity the launcher can open (one per package).
 *
 * Plain model (no Drawable) so it can be tested on the JVM; images are loaded on demand by
 * [AppImageLoader].
 */
/** Key prefix of folder tiles in the grid order. */
const val FOLDER_PREFIX = "folder:"

/** A group of apps shown as one tile in the grid (Add to folder in an app's menu). */
data class AppFolder(val id: String, val name: String, val apps: List<String>) {
    val key: String get() = FOLDER_PREFIX + id
}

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
    /** A TV input (HDMI…) shown as a tile: [packageName] is "input:<id>", opened by its passthrough URI. */
    val inputId: String? = null,
    /** A folder tile ([packageName] is "folder:<id>", [label] its name): the apps in it, in order. */
    val folderApps: List<InstalledApp>? = null,
) {
    val isFolder: Boolean get() = folderApps != null
    /** The folder id of a folder tile. */
    val folderId: String? get() = if (isFolder) packageName.removePrefix(FOLDER_PREFIX) else null

    val key: String get() = "$packageName/$activityName"
    val isInput: Boolean get() = inputId != null

    fun launchIntent(): Intent =
        if (inputId != null) Intent(Intent.ACTION_VIEW, android.media.tv.TvContract.buildChannelUriForPassthroughInput(inputId))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        else Intent(Intent.ACTION_MAIN)
            .addCategory(if (isLeanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
            .setClassName(packageName, activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}
