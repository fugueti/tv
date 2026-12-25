package app.fugueti.launcher.tv.data

/**
 * Choose apps and Choose suggestions as they list them: what is on the home screen in its order (apps and
 * folder keys, or suggestion rows), each folder's apps, and the hidden ones. Taken when the page
 * opens, so what is turned on or off stays where it is.
 */
internal data class ChooseEdit(val grid: List<String>, val folders: Map<String, List<String>>, val hidden: List<String>) {

    /** The folder [pkg] is listed in, if any. */
    fun folderOf(pkg: String): String? = folders.entries.firstOrNull { pkg in it.value }?.key

    /**
     * [key] one place earlier or later among its neighbors: a folder's apps stay in it. From the hidden
     * ones, an app turned on ([free]) can only go up, to the end of the grid. Same object: it cannot move.
     */
    fun moved(key: String, delta: Int, free: Boolean): ChooseEdit {
        val folder = folderOf(key)
        return when {
            folder != null -> moveItem(folders.getValue(folder), key, delta).let { if (it == folders[folder]) this else copy(folders = folders + (folder to it)) }
            key in grid -> moveItem(grid, key, delta).let { if (it == grid) this else copy(grid = it) }
            delta < 0 && free && key in hidden -> copy(grid = grid + key, hidden = hidden - key)
            else -> this
        }
    }

    companion object {
        fun ofRows(rows: List<TvRow>, settings: LauncherSettings) =
            ChooseEdit(arrangeRows(rows, settings).map { it.key }, emptyMap(), rows.filter { !settings.isRowVisible(it) }.map { it.key })

        fun of(apps: List<InstalledApp>, settings: LauncherSettings): ChooseEdit {
            val installed = apps.mapTo(HashSet()) { it.packageName }
            val grid = arrangeApps(apps, settings).map { it.packageName }
            val taken = HashSet<String>()
            // With their hidden apps too: turned on, they come back inside the folder.
            val folders = settings.folders.filter { it.key in grid }
                .associate { f -> f.key to f.apps.filter { it in installed && taken.add(it) } }
            val hidden = apps.filter { it.packageName !in taken && !settings.isVisible(it) }
                .sortedBy { it.label.lowercase() }.map { it.packageName }
            return ChooseEdit(grid, folders, hidden)
        }
    }
}
