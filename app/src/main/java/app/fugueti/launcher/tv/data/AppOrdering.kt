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
 * The order to save after the user rearranged what is on screen: [arranged] fills the places its
 * items had in [saved], and everything else (hidden apps, inputs turned off, rows not published now)
 * keeps its own place, so it comes back where it was. Items in [removed] leave the order.
 */
internal fun mergeOrder(saved: List<String>, arranged: List<String>, removed: Set<String> = emptySet()): List<String> {
    val moved = arranged.toSet()
    val next = arranged.distinct().iterator()
    val out = mutableListOf<String>()
    for (key in saved.distinct()) when {
        key in moved -> if (next.hasNext()) out += next.next()
        key !in removed -> out += key
    }
    next.forEach { out += it }
    return out
}

/** [settings]' app order with every app in it, hidden ones too: the base for [mergeOrder]. */
internal fun fullAppOrder(apps: List<InstalledApp>, settings: LauncherSettings): List<String> =
    (settings.order + arrangeApps(apps, settings.copy(hidden = emptySet())).map { it.packageName }).distinct()

/** The same for the suggestion rows, with the removed ones. */
internal fun fullRowOrder(rows: List<TvRow>, settings: LauncherSettings): List<String> =
    (settings.rowOrder + arrangeRows(rows, settings.copy(removedRows = emptySet())).map { it.key }).distinct()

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
