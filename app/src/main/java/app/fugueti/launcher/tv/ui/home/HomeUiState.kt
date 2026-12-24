package app.fugueti.launcher.tv.ui.home

import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.LauncherSettings
import app.fugueti.launcher.tv.data.TvRow
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.data.arrangeApps
import app.fugueti.launcher.tv.data.arrangeRows

/**
 * Card being moved: [order] is the temporary order (packages) while the user drags it. [saving]: OK
 * was pressed; it stays on screen until the order is stored, and no longer moves.
 */
data class MoveState(val packageName: String, val order: List<String>, val saving: Boolean = false)

/** Row being moved: [order] is the temporary order of row keys. */
data class RowMoveState(val key: String, val order: List<String>, val saving: Boolean = false)

/** Rows read from the TvProvider and whether permission to read them was granted; [loading]: not read yet. */
data class ChannelsState(val rows: List<TvRow> = emptyList(), val permission: Boolean = false, val loading: Boolean = false)

data class HomeUiState(
    val loading: Boolean = true,
    /** Grid apps in final order (or temporary order during move mode). */
    val apps: List<InstalledApp> = emptyList(),
    /** All apps (for the show/hide screen). */
    val allApps: List<InstalledApp> = emptyList(),
    val settings: LauncherSettings = LauncherSettings(),
    val weather: Weather? = null,
    /** The city typed in Clock & Weather was not found. */
    val weatherPlaceNotFound: Boolean = false,
    val movingPackage: String? = null,
    /** Visible rows in final order (or temporary order while moving a row). */
    val rows: List<TvRow> = emptyList(),
    /** All available rows, including removed ones (for the Rows screen). */
    val allRows: List<TvRow> = emptyList(),
    val channelsPermission: Boolean = false,
    val movingRow: String? = null,
)

internal fun buildHomeState(
    apps: List<InstalledApp>,
    settings: LauncherSettings,
    move: MoveState?,
    weather: Weather?,
    channels: ChannelsState = ChannelsState(),
    rowMove: RowMoveState? = null,
    weatherPlaceNotFound: Boolean = false,
): HomeUiState {
    val order = move?.order ?: settings.order
    // Input tiles only with Fugueti → Apps → Inputs on (also left out of the show/hide list).
    val apps = if (settings.inputTiles) apps else apps.filter { !it.isInput }
    return HomeUiState(
        loading = false,
        apps = arrangeApps(apps, settings, order),
        allApps = apps,
        settings = settings,
        weather = weather.takeIf { settings.weatherEnabled },
        weatherPlaceNotFound = weatherPlaceNotFound && settings.weatherEnabled,
        movingPackage = move?.packageName,
        // Rows off: hidden from home, still listed (disabled) in Settings → Rows.
        rows = if (settings.rowsEnabled && settings.rowsShown) arrangeRows(withoutDismissed(channels.rows, settings.featuredDismissed), settings, rowMove?.order ?: settings.rowOrder) else emptyList(),
        allRows = channels.rows,
        channelsPermission = channels.permission,
        movingRow = rowMove?.key,
    )
}

/**
 * One Continue watching card, for its Hide: the entry id plus what it opens (apps that reuse an
 * entry for the next episode change the link), so the next episode shows up again.
 */
internal fun cardKey(p: app.fugueti.launcher.tv.data.TvProgram): String = "card:${p.id}:${(p.intentUri ?: p.title).hashCode()}"

/** Continue watching without hidden cards, nor series dismissed from the spotlight (same 30-day list). */
internal fun withoutDismissed(rows: List<TvRow>, dismissed: Set<String>): List<TvRow> =
    if (dismissed.isEmpty()) rows
    else rows.mapNotNull { r ->
        if (r.key != app.fugueti.launcher.tv.data.ChannelRepository.WATCH_NEXT_KEY) r
        else r.copy(programs = r.programs.filterNot { cardKey(it) in dismissed || app.fugueti.launcher.tv.data.FeaturedRepository.seriesKey(it) in dismissed })
            .takeIf { it.programs.isNotEmpty() }
    }

/** The first of "Folder 1", "Folder 2"... that no folder has: deleting one must not lead to two alike. */
internal fun freeFolderName(taken: List<String>, name: (Int) -> String): String =
    generateSequence(1) { it + 1 }.map(name).first { it !in taken }
