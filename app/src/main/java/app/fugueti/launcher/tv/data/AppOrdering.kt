package app.fugueti.launcher.tv.data

/**
 * Visible apps in final grid order: first the saved manual order (as saved), then the rest by
 * install date (oldest first; newly installed apps go to the end).
 */
internal fun arrangeApps(
    apps: List<InstalledApp>,
    settings: LauncherSettings,
    order: List<String> = settings.order,
): List<InstalledApp> {
    val shown = apps.filter { settings.isVisible(it) }
    val shownByPackage = shown.associateBy { it.packageName }
    // Folders: their (visible) apps leave the grid; a folder with none left is not drawn.
    val inFolders = HashSet<String>()
    val folderTiles = settings.folders.mapNotNull { f ->
        val members = f.apps.distinct().filter { it !in inFolders }.mapNotNull { shownByPackage[it] }
        if (members.isEmpty()) return@mapNotNull null
        members.mapTo(inFolders) { it.packageName }
        InstalledApp(f.key, "", f.name, isLeanback = true, firstInstallTime = Long.MAX_VALUE, folderApps = members)
    }
    val visible = shown.filter { it.packageName !in inFolders } + folderTiles
    val byPackage = visible.associateBy { it.packageName }
    val manual = order.distinct().mapNotNull { byPackage[it] }
    val manualSet = manual.mapTo(HashSet()) { it.packageName }
    val rest = visible
        .filter { it.packageName !in manualSet }
        .sortedWith(compareBy<InstalledApp> { it.firstInstallTime }.thenBy { it.label.lowercase() })
    return manual + rest
}

/**
 * Moves [item] by [delta] positions. If the target falls outside the list it does not move (the card stops at the edge).
 */
internal fun <T> moveItem(list: List<T>, item: T, delta: Int): List<T> {
    val from = list.indexOf(item)
    if (from < 0) return list
    val to = from + delta
    if (to !in list.indices || to == from) return list
    return list.toMutableList().apply { add(to, removeAt(from)) }
}
