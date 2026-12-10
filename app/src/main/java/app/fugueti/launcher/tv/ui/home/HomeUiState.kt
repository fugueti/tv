package app.fugueti.launcher.tv.ui.home

import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.LauncherSettings
import app.fugueti.launcher.tv.data.TvRow
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.data.arrangeApps
import app.fugueti.launcher.tv.data.arrangeRows

/** Card being moved: [order] is the temporary order (packages) while the user drags it. */
data class MoveState(val packageName: String, val order: List<String>)

/** Row being moved: [order] is the temporary order of row keys. */
data class RowMoveState(val key: String, val order: List<String>)

/** Rows read from the TvProvider and whether permission to read them was granted. */
data class ChannelsState(val rows: List<TvRow> = emptyList(), val permission: Boolean = false)

data class HomeUiState(
    val loading: Boolean = true,
    /** Grid apps in final order (or temporary order during move mode). */
    val apps: List<InstalledApp> = emptyList(),
    /** All apps (for the show/hide screen). */
    val allApps: List<InstalledApp> = emptyList(),
    val settings: LauncherSettings = LauncherSettings(),
    val weather: Weather? = null,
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
        movingPackage = move?.packageName,
        // Rows off: hidden from home, still listed (disabled) in Settings → Rows.
        rows = if (settings.rowsEnabled && settings.rowsShown) arrangeRows(channels.rows, settings, rowMove?.order ?: settings.rowOrder) else emptyList(),
        allRows = channels.rows,
        channelsPermission = channels.permission,
        movingRow = rowMove?.key,
    )
}
