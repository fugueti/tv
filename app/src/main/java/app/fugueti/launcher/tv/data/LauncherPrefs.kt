package app.fugueti.launcher.tv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.launcherPrefs: DataStore<Preferences> by preferencesDataStore(name = "launcher_prefs")

/** Launcher preferences in DataStore. */
class LauncherPrefs(context: Context) {
    private val store = context.applicationContext.launcherPrefs

    /** Custom wallpaper file (a local copy; the original may disappear). */
    val customWallpaperFile: File = File(context.applicationContext.filesDir, "wallpaper_custom")

    val settings: Flow<LauncherSettings> = store.data.map { p ->
        val defaults = LauncherSettings()
        LauncherSettings(
            hidden = p[HIDDEN].orEmpty(),
            shown = p[SHOWN].orEmpty(),
            order = decodeList(p[ORDER]),
            wallpaperBase = p[WALLPAPER_BASE]
                ?.let { runCatching { WallpaperBase.valueOf(it) }.getOrNull() }
                ?: defaults.wallpaperBase,
            wallpaperColor = p[WALLPAPER_COLOR] ?: defaults.wallpaperColor,
            rowsEnabled = p[ROWS_ENABLED] ?: defaults.rowsEnabled,
            profileAccount = p[PROFILE_ACCOUNT],
            appStyle = enumOr(p[APP_STYLE], defaults.appStyle),
            featuredEnabled = p[FEATURED_ENABLED] ?: defaults.featuredEnabled,
            featuredDismissed = activeDismissed(p[FEATURED_DISMISSED].orEmpty(), java.time.LocalDate.now().toEpochDay()),
            suggestionsFirst = p[SUGGESTIONS_FIRST] ?: defaults.suggestionsFirst,
            rowsShown = p[ROWS_SHOWN] ?: defaults.rowsShown,
            customWallpaperVersion = p[CUSTOM_VERSION] ?: 0L,
            rowOrder = decodeList(p[ROW_ORDER]),
            removedRows = p[REMOVED_ROWS].orEmpty(),
            weatherWindUnit = p[WIND_UNIT]?.let { runCatching { WindUnit.valueOf(it) }.getOrNull() } ?: defaults.weatherWindUnit,
            weatherEnabled = p[WEATHER_ENABLED] ?: defaults.weatherEnabled,
            weatherImperial = p[WEATHER_IMPERIAL] ?: defaults.weatherImperial,
            weatherCity = p[WEATHER_CITY].orEmpty(),
            clockStyle = ClockStyle(
                weight = enumOr(p[CLOCK_WEIGHT], defaults.clockStyle.weight),
                size = enumOr(p[CLOCK_SIZE], defaults.clockStyle.size),
                date = enumOr(p[CLOCK_DATE]?.let { if (it == "BESIDE") "LEFT" else it }, defaults.clockStyle.date),
                format = enumOr(p[CLOCK_FORMAT], defaults.clockStyle.format),
                separator = enumOr(p[CLOCK_SEPARATOR], defaults.clockStyle.separator),
            ),
            // "Alternating" was removed (it redrew every 10 s): the full block shows the same, fixed.
            clockLayout = p[CLOCK_LAYOUT]?.let { if (it == "ALTERNATING") "BLOCK" else it }
                ?.let { runCatching { ClockLayout.valueOf(it) }.getOrNull() } ?: defaults.clockLayout,
        )
    }

    /** TV apps are stored in the hidden list; regular apps in the shown list. */
    suspend fun setVisible(app: InstalledApp, visible: Boolean) = edit {
        if (app.isLeanback) {
            val current = it[HIDDEN].orEmpty()
            it[HIDDEN] = if (visible) current - app.packageName else current + app.packageName
        } else {
            val current = it[SHOWN].orEmpty()
            it[SHOWN] = if (visible) current + app.packageName else current - app.packageName
        }
    }

    suspend fun setOrder(order: List<String>) = edit { it[ORDER] = encodeList(order) }

    suspend fun setRowOrder(order: List<String>) = edit { it[ROW_ORDER] = encodeList(order) }

    /** Every row is shown until the user removes it. */
    suspend fun setRowVisible(row: TvRow, visible: Boolean) = edit {
        val current = it[REMOVED_ROWS].orEmpty()
        it[REMOVED_ROWS] = if (visible) current - row.key else current + row.key
    }

    suspend fun setWindUnit(unit: WindUnit) = edit { it[WIND_UNIT] = unit.name }

    suspend fun setWallpaperBase(base: WallpaperBase) = edit { it[WALLPAPER_BASE] = base.name }

    suspend fun setWallpaperColor(argb: Int) = edit {
        it[WALLPAPER_COLOR] = argb
        it[WALLPAPER_BASE] = WallpaperBase.SOLID.name
    }

    suspend fun setRowsEnabled(enabled: Boolean) = edit { it[ROWS_ENABLED] = enabled }

    /** Call after writing [customWallpaperFile]. */
    suspend fun onCustomWallpaperSaved() = edit {
        it[CUSTOM_VERSION] = System.currentTimeMillis()
        it[WALLPAPER_BASE] = WallpaperBase.CUSTOM.name
    }

    suspend fun setWeatherEnabled(enabled: Boolean) = edit { it[WEATHER_ENABLED] = enabled }
    suspend fun setWeatherImperial(imperial: Boolean) = edit { it[WEATHER_IMPERIAL] = imperial }
    suspend fun setClockStyle(style: ClockStyle) = edit {
        it[CLOCK_WEIGHT] = style.weight.name
        it[CLOCK_SIZE] = style.size.name
        it[CLOCK_DATE] = style.date.name
        it[CLOCK_FORMAT] = style.format.name
        it[CLOCK_SEPARATOR] = style.separator.name
    }
    suspend fun setClockLayout(layout: ClockLayout) = edit { it[CLOCK_LAYOUT] = layout.name }
    suspend fun setWeatherCity(city: String) = edit { it[WEATHER_CITY] = city.trim() }
    /**
     * Every Fugueti setting back to its default (apps shown and order, style, rows, wallpaper, clock
     * and weather, linked account) and the custom wallpaper deleted.
     */
    suspend fun resetAll() {
        store.edit { it.clear() }
        customWallpaperFile.delete()
    }

    suspend fun setFeaturedEnabled(enabled: Boolean) = edit { it[FEATURED_ENABLED] = enabled }
    suspend fun setSuggestionsFirst(first: Boolean) = edit { it[SUGGESTIONS_FIRST] = first }

    suspend fun setRowsShown(shown: Boolean) = edit { it[ROWS_SHOWN] = shown }
    /** Brings every dismissed series back to the spotlight. */
    /** Suggestions back to install defaults: switches, Spotlight dismissals, rows' order and sources. */
    suspend fun resetSuggestions() = edit {
        listOf(ROWS_ENABLED, ROWS_SHOWN, SUGGESTIONS_FIRST, FEATURED_ENABLED, FEATURED_DISMISSED, ROW_ORDER, REMOVED_ROWS).forEach { k -> it.remove(k) }
    }

    suspend fun restoreFeatured() = edit { it.remove(FEATURED_DISMISSED) }
    /** Clears [keys] from the spotlight for [DISMISS_DAYS] days ("key|epochDay"; expired entries dropped). */
    suspend fun dismissFeatured(keys: Collection<String>) = edit {
        val today = java.time.LocalDate.now().toEpochDay()
        val kept = it[FEATURED_DISMISSED].orEmpty().filter { e ->
            val (k, day) = parseDismissed(e) ?: return@filter false
            k !in keys && today - day < DISMISS_DAYS
        }
        it[FEATURED_DISMISSED] = (kept + keys.map { k -> "$k|$today" }).toSet()
    }
    suspend fun setAppStyle(style: AppStyle) = edit { it[APP_STYLE] = style.name }
    suspend fun setProfileAccount(name: String?) = edit {
        if (name.isNullOrBlank()) it.remove(PROFILE_ACCOUNT) else it[PROFILE_ACCOUNT] = name
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        store.edit { block(it) }
    }

    private companion object {
        val HIDDEN = stringSetPreferencesKey("hidden_apps")
        val SHOWN = stringSetPreferencesKey("shown_apps")
        val ORDER = stringPreferencesKey("app_order")
        val WALLPAPER_BASE = stringPreferencesKey("wallpaper_base")
        val WALLPAPER_COLOR = intPreferencesKey("wallpaper_color")
        val ROWS_ENABLED = booleanPreferencesKey("rows_enabled")
        val PROFILE_ACCOUNT = stringPreferencesKey("profile_account")
        val APP_STYLE = stringPreferencesKey("app_style")
        val FEATURED_ENABLED = booleanPreferencesKey("featured_enabled")
        val FEATURED_DISMISSED = stringSetPreferencesKey("featured_dismissed")
        val SUGGESTIONS_FIRST = booleanPreferencesKey("suggestions_first")
        val ROWS_SHOWN = booleanPreferencesKey("rows_shown")
        val CUSTOM_VERSION = longPreferencesKey("wallpaper_custom_version")
        val ROW_ORDER = stringPreferencesKey("row_order")
        val REMOVED_ROWS = stringSetPreferencesKey("removed_rows")
        val WIND_UNIT = stringPreferencesKey("weather_wind_unit")
        val WEATHER_ENABLED = booleanPreferencesKey("weather_enabled")
        val WEATHER_IMPERIAL = booleanPreferencesKey("weather_imperial")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val CLOCK_LAYOUT = stringPreferencesKey("clock_layout")
        val CLOCK_WEIGHT = stringPreferencesKey("clock_weight")
        val CLOCK_SIZE = stringPreferencesKey("clock_size")
        val CLOCK_DATE = stringPreferencesKey("clock_date")
        val CLOCK_FORMAT = stringPreferencesKey("clock_format")
        val CLOCK_SEPARATOR = stringPreferencesKey("clock_separator")
    }
}

private inline fun <reified E : Enum<E>> enumOr(raw: String?, default: E): E =
    raw?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

// Package names never contain '\n', so it works as a separator that preserves order.
internal fun decodeList(raw: String?): List<String> =
    raw?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

internal fun encodeList(items: List<String>): String = items.joinToString("\n")

/** Days a cleared spotlight series stays out. */
internal const val DISMISS_DAYS = 30

private fun parseDismissed(entry: String): Pair<String, Long>? {
    val i = entry.lastIndexOf('|')
    if (i <= 0) return null
    return entry.substring(0, i) to (entry.substring(i + 1).toLongOrNull() ?: return null)
}

/** Series still cleared on [today] (cleared less than [DISMISS_DAYS] days ago). */
internal fun activeDismissed(entries: Set<String>, today: Long): Set<String> =
    entries.mapNotNull(::parseDismissed).filter { today - it.second < DISMISS_DAYS }.map { it.first }.toSet()
