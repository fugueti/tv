package app.fugueti.launcher.tv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import android.util.Log
import android.util.Base64
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "LauncherPrefs"

/** Launcher preferences in DataStore. One per process ([app.fugueti.launcher.tv.FuguetiApp.prefs]). */
class LauncherPrefs(context: Context) {
    private val copy = SettingsCopy(File(context.applicationContext.filesDir, "launcher_prefs_copy.json"))

    /**
     * A settings file that cannot be read (cut by a power loss, worn storage) is replaced by the copy,
     * or by the defaults without one, instead of a home screen that crashes on every start.
     */
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { e ->
            val saved = copy.read()
            Log.e(TAG, "settings file damaged, using ${if (saved == null) "the defaults" else "the copy"}", e)
            saved ?: emptyPreferences()
        },
    ) { context.applicationContext.preferencesDataStoreFile("launcher_prefs") }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val copyLock = Mutex()
    private val readyLock = Mutex()
    @Volatile private var ready = false

    /** Before anything is read or changed: a file left empty (not damaged for DataStore) gets the copy back. */
    private suspend fun ready() {
        if (ready) return
        readyLock.withLock {
            if (ready) return
            try {
                if (store.data.first().asMap().isEmpty() && copy.hasValues()) {
                    val saved = withContext(Dispatchers.IO) { copy.read() }
                    if (saved != null && saved.asMap().isNotEmpty()) {
                        Log.e(TAG, "settings file empty, using the copy")
                        store.edit { it += saved }
                    }
                }
            } catch (e: IOException) {
                Log.w(TAG, "settings not checked", e)
            }
            ready = true
        }
        // Not now: checking the copy while the home screen starts delayed its first frame by 0.3 s on TVs.
        updateCopy(FIRST_COPY_MS)
    }

    /** In the background, with whatever is saved by then: a change does not wait for its copy. */
    private fun updateCopy(delayMs: Long = 0) {
        scope.launch {
            delay(delayMs)
            copyLock.withLock {
                runCatching {
                    val now = store.data.first()
                    if (copy.read() != now) copy.write(now)
                }.onFailure { Log.w(TAG, "settings not copied", it) }
            }
        }
    }

    /** The last settings decoded: every reader gets the same ones instead of decoding them again. */
    private class Decoded(val from: Preferences, val day: Long, val settings: LauncherSettings)
    @Volatile private var decoded: Decoded? = null

    private fun decode(p: Preferences): LauncherSettings {
        // Dismissed titles come back on their day.
        val day = java.time.LocalDate.now().toEpochDay()
        decoded?.takeIf { it.from === p && it.day == day }?.let { return it.settings }
        return readSettings(p).also { decoded = Decoded(p, day, it) }
    }

    /** Custom wallpaper file (a local copy; the original may disappear). */
    val customWallpaperFile: File = File(context.applicationContext.filesDir, "wallpaper_custom")
    private val pm = context.applicationContext.packageManager
    /** Images picked as app icons (Change icon → Choose image), one PNG per package. */
    val customIconsDir: File = File(context.applicationContext.filesDir, "customIcons")

    private val images = ImageRestore(context.applicationContext.filesDir, listOf(customWallpaperFile.name, customIconsDir.name))
    private val imagesLock = Mutex()
    @Volatile private var imagesSettled = false

    /** The first read of a run also finishes or undoes a restore the TV was switched off in. */
    val settings: Flow<LauncherSettings> = flow {
        ready()
        if (!imagesSettled) imagesLock.withLock {
            if (!imagesSettled) runCatching { images.settle(restoredId()) }.onFailure { Log.w(TAG, "restore not settled", it) }
            imagesSettled = true
        }
        emitAll(store.data.retryWhen { e, attempt ->
            if (e !is IOException) return@retryWhen false
            Log.w(TAG, "settings not read", e)
            // The copy meanwhile: every screen waits for a first value.
            if (attempt == 0L) emit(copy.read() ?: emptyPreferences())
            delay(READ_RETRY_MS)
            true
        }.map(::decode))
    }

    private val _saveFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when a setting could not be written (storage full): it keeps its previous value. */
    val saveFailed: SharedFlow<Unit> = _saveFailed.asSharedFlow()

    private suspend fun restoredId(): String? = store.data.first()[RESTORED_ID]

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

    /** Saves the folders and, when given, the grid order (folder tiles keep their place) in one edit. */
    suspend fun setFolders(folders: List<AppFolder>, order: List<String>? = null) = edit {
        it[FOLDERS] = encodeFolders(folders.filter { f -> f.apps.isNotEmpty() })
        if (order != null) it[ORDER] = encodeList(order)
    }

    suspend fun setRowOrder(order: List<String>) = edit { it[ROW_ORDER] = encodeList(order) }

    /** Every row is shown until the user removes it. */
    suspend fun setRowVisible(row: TvRow, visible: Boolean) = edit {
        val current = it[REMOVED_ROWS].orEmpty()
        it[REMOVED_ROWS] = if (visible) current - row.key else current + row.key
    }

    suspend fun setWindUnit(unit: WindUnit) = edit { it[WIND_UNIT] = unit.name }

    suspend fun setWallpaperBase(base: WallpaperBase) = edit { it[WALLPAPER_BASE] = base.name }

    suspend fun setTopBar(layout: TopBarLayout) = edit {
        it[TOPBAR_PILLS] = encodeList(layout.pills.map { p -> p.name })
        it[TOPBAR_SHORTCUTS] = encodeList(layout.entries)
        it[TOPBAR_HIDDEN] = layout.hidden.map { i -> i.name }.toSet()
        it[TOPBAR_SIZE] = layout.size
        it[TOPBAR_OPACITY] = layout.opacity
        it[TOPBAR_TINT] = layout.tint.name
        it[TOPBAR_CLOCK_LEFT] = layout.clockLeft
    }

    suspend fun resetTopBar() = edit { listOf(TOPBAR_PILLS, TOPBAR_SHORTCUTS, TOPBAR_HIDDEN, TOPBAR_SIZE, TOPBAR_OPACITY, TOPBAR_TINT).forEach { k -> it.remove(k) } }

    suspend fun setWallpaperPlugin(component: String) = edit {
        it[WALLPAPER_PLUGIN] = component
        it[WALLPAPER_BASE] = WallpaperBase.PLUGIN.name
    }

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
    suspend fun resetAll() = imagesLock.withLock {
        // While the id is still there: a leftover restore must not come back after the reset.
        runCatching { images.settle(restoredId()) }
        // Not to be taken for a file that lost its contents.
        copyLock.withLock { copy.delete() }
        if (!edit { it.clear() }) return@withLock
        customWallpaperFile.delete()
        customIconsDir.deleteRecursively()
        Unit
    }

    /**
     * Every setting as JSON for a backup file, with the custom wallpaper inlined (Base64). The linked
     * account stays out: it belongs to this TV.
     */
    suspend fun export(): JSONObject {
        pruneAppIcons()
        val values = encodeValues(store.data.first(), without = LOCAL_KEYS)
        return JSONObject().put("format", BACKUP_FORMAT).put("version", 1).put("created", System.currentTimeMillis())
            .put("settings", values)
            .apply {
                if (customWallpaperFile.exists()) put("wallpaper", Base64.encodeToString(customWallpaperFile.readBytes(), Base64.NO_WRAP))
                val icons = JSONObject()
                customIconsDir.listFiles { f -> f.name.endsWith(".png") }.orEmpty().forEach {
                    icons.put(it.name.removeSuffix(".png"), Base64.encodeToString(it.readBytes(), Base64.NO_WRAP))
                }
                if (icons.length() > 0) put("icons", icons)
            }
    }

    /** Replaces every setting (but the linked account) with a backup from [export]; false if it is not one. */
    suspend fun import(json: JSONObject): Boolean {
        if (json.optString("format") != BACKUP_FORMAT) return false
        // Everything is read and checked before anything on this TV changes.
        val restored = decodeValues(json.getJSONObject("settings"), without = LOCAL_KEYS)
        // A value of the wrong type fails here, not on every later start of the home screen.
        readSettings(restored)
        val wallpaper = json.optString("wallpaper").takeIf { it.isNotEmpty() }?.let { Base64.decode(it, Base64.DEFAULT) }
        // Only package names become file names.
        val icons = json.optJSONObject("icons")?.let { o ->
            o.keys().asSequence().filter { PACKAGE_NAME.matches(it) }
                .mapNotNull { pkg -> runCatching { pkg to Base64.decode(o.getString(pkg), Base64.DEFAULT) }.getOrNull() }
                .toList()
        }.orEmpty()
        // Leaving the screen must not stop it halfway.
        withContext(NonCancellable) {
            imagesLock.withLock {
                images.replace(
                    write = { name, target ->
                        if (name == customWallpaperFile.name) wallpaper?.let(target::writeBytes)
                        else if (icons.isNotEmpty()) {
                            target.mkdirs()
                            icons.forEach { (pkg, bytes) -> File(target, "$pkg.png").writeBytes(bytes) }
                        }
                    },
                    save = { id ->
                        store.edit { p ->
                            p.asMap().keys.filter { it.name !in LOCAL_KEYS }.forEach { p.remove(it) }
                            p += restored
                            // New version: the home screen reloads the wallpaper image.
                            p[CUSTOM_VERSION] = System.currentTimeMillis()
                            p[RESTORED_ID] = id
                        }
                    },
                    savedId = ::restoredId,
                )
                updateCopy()
            }
        }
        return true
    }

    suspend fun setFeaturedEnabled(enabled: Boolean) = edit { it[FEATURED_ENABLED] = enabled }

    suspend fun setFeaturedCount(count: Int) = edit { it[FEATURED_COUNT] = count }

    suspend fun setFeaturedRight(right: Boolean) = edit { it[FEATURED_RIGHT] = right }
    suspend fun setSuggestionsFirst(first: Boolean) = edit { it[SUGGESTIONS_FIRST] = first }
    suspend fun setCardTitles(on: Boolean) = edit { it[CARD_TITLES] = on }
    suspend fun setCardSize(percent: Int) = edit { it[CARD_SIZE] = percent }
    suspend fun setPosterSize(percent: Int) = edit { it[POSTER_SIZE] = percent }
    suspend fun setRowSpacing(percent: Int) = edit { it[ROW_SPACING] = percent }
    suspend fun setAppRowSpacing(percent: Int) = edit { it[APP_ROW_SPACING] = percent }
    suspend fun setTextScale(percent: Int) = edit { it[TEXT_SCALE] = percent }
    suspend fun setRowTitles(shown: Boolean) = edit { it[ROW_TITLES] = shown }
    suspend fun setDimUnfocused(on: Boolean) = edit { it[DIM_UNFOCUSED] = on }
    suspend fun setAppsShown(shown: Boolean) = edit { it[APPS_SHOWN] = shown }
    suspend fun setAppsOneLine(on: Boolean) = edit { it[APPS_ONE_LINE] = on }
    suspend fun setInputTiles(on: Boolean) = edit { it[INPUT_TILES] = on }

    suspend fun setRowsShown(shown: Boolean) = edit { it[ROWS_SHOWN] = shown }
    /** Suggestions back to install defaults: switches, Spotlight dismissals, rows' order and sources. */
    suspend fun resetSuggestions() = edit {
        listOf(ROWS_ENABLED, ROWS_SHOWN, SUGGESTIONS_FIRST, CARD_TITLES, CARD_TRANSPARENCY, CARD_SIZE, POSTER_SIZE, ROW_SPACING, FEATURED_ENABLED, FEATURED_COUNT, FEATURED_RIGHT, FEATURED_DISMISSED, ROW_ORDER, REMOVED_ROWS).forEach { k -> it.remove(k) }
    }

    /** The apps' look and the grid's extras; which apps show, their order, folders and own icons stay. */
    suspend fun resetApps() = edit {
        listOf(APPS_SHOWN, APP_STYLE, APP_SIZE, APP_SCALE, APPS_ONE_LINE, APP_ROW_SPACING, APP_TRANSPARENCY, APP_NAMES, ICON_PACK, ADD_TILE, INPUT_TILES, LEFT_EDGE, RIGHT_EDGE).forEach { k -> it.remove(k) }
    }

    /** Clock and weather, with the clock's side and the location. */
    suspend fun resetClock() = edit {
        listOf(TOPBAR_CLOCK_LEFT, CLOCK_LAYOUT, CLOCK_WEIGHT, CLOCK_SIZE, CLOCK_DATE, CLOCK_FORMAT, CLOCK_SEPARATOR, WEATHER_ENABLED, WEATHER_IMPERIAL, WIND_UNIT, WEATHER_CITY).forEach { k -> it.remove(k) }
    }

    /** Brings every dismissed series back to the spotlight. */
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
    suspend fun setAppStyle(style: AppStyle) = edit {
        // A size from before the percentage depends on the style it was chosen for: settled now, all styles share it.
        if (it[APP_SCALE] == null) it[APP_SCALE] = legacyAppScale(it[APP_SIZE], enumOr(it[APP_STYLE], AppStyle.BANNER))
        it[APP_STYLE] = style.name
    }
    suspend fun setAppTransparency(value: AppTransparency) = edit { it[APP_TRANSPARENCY] = value.name }
    suspend fun setCardTransparency(value: AppTransparency) = edit { it[CARD_TRANSPARENCY] = value.name }
    suspend fun setAppScale(percent: Int) = edit { it[APP_SCALE] = percent }
    suspend fun setAppNames(names: AppNames) = edit { it[APP_NAMES] = names.name }
    /** Drops icon choices (and picked pictures) of apps no longer on the TV. */
    suspend fun pruneAppIcons() {
        fun installed(pkg: String) = runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        customIconsDir.listFiles { f -> f.name.endsWith(".png") }.orEmpty()
            .filterNot { installed(it.name.removeSuffix(".png")) }.forEach { it.delete() }
        edit { p ->
            val icons = p[APP_ICONS].orEmpty()
            val kept = icons.filter { installed(it.substringBefore('|')) }.toSet()
            if (kept.size != icons.size) p[APP_ICONS] = kept
        }
    }

    /** [choice] null = follow the global pack (or the app's own image). */
    suspend fun setAppIcon(pkg: String, choice: String?) = edit {
        // A picture no longer chosen is not kept (nor exported in backups).
        if (choice?.let(IconChoice::parse)?.image != true) File(customIconsDir, "$pkg.png").delete()
        val kept = it[APP_ICONS].orEmpty().filterNot { e -> e.startsWith("$pkg|") }
        it[APP_ICONS] = if (choice == null) kept.toSet() else (kept + "$pkg|$choice").toSet()
    }
    suspend fun setIconPack(pkg: String?) = edit { if (pkg == null) it.remove(ICON_PACK) else it[ICON_PACK] = pkg }
    suspend fun setAddTile(mode: AddTile) = edit { it[ADD_TILE] = mode.name }
    suspend fun setLeftEdge(action: LeftEdge) = edit { it[LEFT_EDGE] = action.name }
    suspend fun setRightEdge(action: RightEdge) = edit { it[RIGHT_EDGE] = action.name }
    suspend fun setProfileAccount(name: String?) = edit {
        if (name.isNullOrBlank()) it.remove(PROFILE_ACCOUNT) else it[PROFILE_ACCOUNT] = name
    }

    /** False when it could not be written (full storage): reported in [saveFailed], never a crash. */
    private suspend fun edit(block: (MutablePreferences) -> Unit): Boolean = try {
        ready()
        store.edit { block(it) }
        updateCopy()
        true
    } catch (e: IOException) {
        Log.w(TAG, "settings not saved", e)
        _saveFailed.tryEmit(Unit)
        false
    }
}

private val HIDDEN = stringSetPreferencesKey("hidden_apps")
private val SHOWN = stringSetPreferencesKey("shown_apps")
private val ORDER = stringPreferencesKey("app_order")
private val FOLDERS = stringPreferencesKey("app_folders")
private val WALLPAPER_BASE = stringPreferencesKey("wallpaper_base")
private val WALLPAPER_COLOR = intPreferencesKey("wallpaper_color")
private val WALLPAPER_PLUGIN = stringPreferencesKey("wallpaper_plugin")
private val TOPBAR_PILLS = stringPreferencesKey("topbar_pills")
private val TOPBAR_SHORTCUTS = stringPreferencesKey("topbar_shortcuts")
private val TOPBAR_HIDDEN = stringSetPreferencesKey("topbar_hidden")
private val TOPBAR_SIZE = intPreferencesKey("topbar_size")
private val TOPBAR_OPACITY = intPreferencesKey("topbar_opacity")
private val TOPBAR_TINT = stringPreferencesKey("topbar_tint")
private val TOPBAR_CLOCK_LEFT = booleanPreferencesKey("topbar_clock_left")
private val ROWS_ENABLED = booleanPreferencesKey("rows_enabled")
private val PROFILE_ACCOUNT = stringPreferencesKey("profile_account")
private const val READ_RETRY_MS = 5_000L
private const val FIRST_COPY_MS = 15_000L
private const val BACKUP_FORMAT = "fugueti-tv-backup"
/** Kept out of backups: tied to this TV. */
private val LOCAL_KEYS = setOf("profile_account", "restored_id")
/** The last restore whose settings were saved (see [ImageRestore]). */
private val RESTORED_ID = stringPreferencesKey("restored_id")
private val APP_STYLE = stringPreferencesKey("app_style")
private val APP_TRANSPARENCY = stringPreferencesKey("app_transparency")
private val CARD_TRANSPARENCY = stringPreferencesKey("card_transparency")
/** Up to 1.0.8: Small, Medium or Large. Only read ([legacyAppScale]). */
private val APP_SIZE = stringPreferencesKey("app_size")
private val APP_SCALE = intPreferencesKey("app_scale")
private val APP_NAMES = stringPreferencesKey("app_names")
private val ICON_PACK = stringPreferencesKey("icon_pack")
private val APP_ICONS = stringSetPreferencesKey("app_icons")
private val ADD_TILE = stringPreferencesKey("add_tile")
private val LEFT_EDGE = stringPreferencesKey("left_edge")
private val RIGHT_EDGE = stringPreferencesKey("right_edge")
private val FEATURED_ENABLED = booleanPreferencesKey("featured_enabled")
private val FEATURED_COUNT = intPreferencesKey("featured_count")
private val FEATURED_RIGHT = booleanPreferencesKey("featured_right")
private val FEATURED_DISMISSED = stringSetPreferencesKey("featured_dismissed")
private val SUGGESTIONS_FIRST = booleanPreferencesKey("suggestions_first")
private val CARD_TITLES = booleanPreferencesKey("card_titles")
private val CARD_SIZE = intPreferencesKey("card_size")
private val POSTER_SIZE = intPreferencesKey("poster_size")
private val ROW_SPACING = intPreferencesKey("row_spacing")
private val APP_ROW_SPACING = intPreferencesKey("app_row_spacing")
private val TEXT_SCALE = intPreferencesKey("text_scale")
private val ROW_TITLES = booleanPreferencesKey("row_titles")
private val DIM_UNFOCUSED = booleanPreferencesKey("dim_unfocused")
private val APPS_SHOWN = booleanPreferencesKey("apps_shown")
private val APPS_ONE_LINE = booleanPreferencesKey("apps_one_line")
private val INPUT_TILES = booleanPreferencesKey("input_tiles")
private val ROWS_SHOWN = booleanPreferencesKey("rows_shown")
private val CUSTOM_VERSION = longPreferencesKey("wallpaper_custom_version")
private val ROW_ORDER = stringPreferencesKey("row_order")
private val REMOVED_ROWS = stringSetPreferencesKey("removed_rows")
private val WIND_UNIT = stringPreferencesKey("weather_wind_unit")
private val WEATHER_ENABLED = booleanPreferencesKey("weather_enabled")
private val WEATHER_IMPERIAL = booleanPreferencesKey("weather_imperial")
private val WEATHER_CITY = stringPreferencesKey("weather_city")
private val CLOCK_LAYOUT = stringPreferencesKey("clock_layout")
private val CLOCK_WEIGHT = stringPreferencesKey("clock_weight")
private val CLOCK_SIZE = stringPreferencesKey("clock_size")
private val CLOCK_DATE = stringPreferencesKey("clock_date")
private val CLOCK_FORMAT = stringPreferencesKey("clock_format")
private val CLOCK_SEPARATOR = stringPreferencesKey("clock_separator")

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

private val PACKAGE_NAME = Regex("[A-Za-z0-9_.]+")

internal fun decodeFolders(raw: String?): List<AppFolder> = runCatching {
    val a = JSONArray(raw ?: return emptyList())
    // One at a time: a damaged folder must not take the others away.
    (0 until a.length()).mapReadable { i ->
        val o = a.getJSONObject(i)
        val apps = o.getJSONArray("apps")
        AppFolder(o.getString("id"), o.getString("name"), (0 until apps.length()).map { apps.getString(it) })
    }
}.getOrDefault(emptyList())

internal fun encodeFolders(folders: List<AppFolder>): String = JSONArray().apply {
    folders.forEach { f -> put(JSONObject().put("id", f.id).put("name", f.name).put("apps", JSONArray(f.apps))) }
}.toString()

/** The saved values as settings; throws ClassCastException when one has the wrong type. */
internal fun readSettings(p: Preferences): LauncherSettings {
    val defaults = LauncherSettings()
    return LauncherSettings(
        hidden = p[HIDDEN].orEmpty(),
        shown = p[SHOWN].orEmpty(),
        order = decodeList(p[ORDER]),
        wallpaperBase = p[WALLPAPER_BASE]
            ?.let { runCatching { WallpaperBase.valueOf(it) }.getOrNull() }
            ?: defaults.wallpaperBase,
        wallpaperColor = p[WALLPAPER_COLOR] ?: defaults.wallpaperColor,
        wallpaperPlugin = p[WALLPAPER_PLUGIN],
        topBar = TopBarLayout.decode(decodeList(p[TOPBAR_PILLS]), decodeList(p[TOPBAR_SHORTCUTS]), p[TOPBAR_HIDDEN].orEmpty(),
            p[TOPBAR_SIZE], p[TOPBAR_OPACITY], p[TOPBAR_TINT], p[TOPBAR_CLOCK_LEFT]),
        rowsEnabled = p[ROWS_ENABLED] ?: defaults.rowsEnabled,
        profileAccount = p[PROFILE_ACCOUNT],
        appStyle = enumOr(p[APP_STYLE], defaults.appStyle),
        appTransparency = enumOr(p[APP_TRANSPARENCY], defaults.appTransparency),
        appScale = p[APP_SCALE]?.coerceIn(APP_PERCENTS) ?: legacyAppScale(p[APP_SIZE], enumOr(p[APP_STYLE], defaults.appStyle)),
        appNames = enumOr(p[APP_NAMES], defaults.appNames),
        iconPack = p[ICON_PACK],
        appIcons = p[APP_ICONS].orEmpty().mapNotNull { e -> e.split('|', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap(),
        addTile = enumOr(p[ADD_TILE], defaults.addTile),
        leftEdge = enumOr(p[LEFT_EDGE], defaults.leftEdge),
        rightEdge = enumOr(p[RIGHT_EDGE], defaults.rightEdge),
        featuredEnabled = p[FEATURED_ENABLED] ?: defaults.featuredEnabled,
        featuredCount = p[FEATURED_COUNT]?.takeIf { it in FeaturedRepository.COUNTS } ?: defaults.featuredCount,
        featuredRight = p[FEATURED_RIGHT] ?: defaults.featuredRight,
        featuredDismissed = activeDismissed(p[FEATURED_DISMISSED].orEmpty(), java.time.LocalDate.now().toEpochDay()),
        suggestionsFirst = p[SUGGESTIONS_FIRST] ?: defaults.suggestionsFirst,
        cardTitles = p[CARD_TITLES] ?: defaults.cardTitles,
        cardTransparency = enumOr(p[CARD_TRANSPARENCY], defaults.cardTransparency),
        cardSize = p[CARD_SIZE]?.coerceIn(ROW_PERCENTS) ?: defaults.cardSize,
        posterSize = p[POSTER_SIZE]?.coerceIn(ROW_PERCENTS) ?: defaults.posterSize,
        rowSpacing = p[ROW_SPACING]?.coerceIn(ROW_PERCENTS) ?: defaults.rowSpacing,
        textScale = p[TEXT_SCALE]?.coerceIn(TEXT_PERCENTS) ?: defaults.textScale,
        rowTitles = p[ROW_TITLES] ?: defaults.rowTitles,
        dimUnfocused = p[DIM_UNFOCUSED] ?: defaults.dimUnfocused,
        appsShown = p[APPS_SHOWN] ?: defaults.appsShown,
        appsOneLine = p[APPS_ONE_LINE] ?: defaults.appsOneLine,
        appRowSpacing = p[APP_ROW_SPACING]?.coerceIn(ROW_PERCENTS) ?: defaults.appRowSpacing,
        inputTiles = p[INPUT_TILES] ?: defaults.inputTiles,
        folders = decodeFolders(p[FOLDERS]),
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

/** Every value with its type, for a backup file or the copy. */
internal fun encodeValues(p: Preferences, without: Set<String> = emptySet()): JSONObject = JSONObject().also { values ->
    p.asMap().forEach { (key, value) ->
        if (key.name in without) return@forEach
        val (type, v) = when (value) {
            is Boolean -> "b" to value
            is Int -> "i" to value
            is Long -> "l" to value
            is Float -> "f" to value.toDouble()
            is Double -> "d" to value
            is String -> "s" to value
            is Set<*> -> "ss" to JSONArray(value.map { it.toString() })
            else -> return@forEach
        }
        values.put(key.name, JSONObject().put("t", type).put("v", v))
    }
}

/** The values from [encodeValues]; throws when an entry is malformed. */
internal fun decodeValues(values: JSONObject, without: Set<String> = emptySet()): Preferences = mutablePreferencesOf().also { p ->
    values.keys().forEach { name ->
        if (name in without) return@forEach
        val e = values.getJSONObject(name)
        when (e.getString("t")) {
            "b" -> p[booleanPreferencesKey(name)] = e.getBoolean("v")
            "i" -> p[intPreferencesKey(name)] = e.getInt("v")
            "l" -> p[longPreferencesKey(name)] = e.getLong("v")
            "f" -> p[floatPreferencesKey(name)] = e.getDouble("v").toFloat()
            "d" -> p[doublePreferencesKey(name)] = e.getDouble("v")
            "s" -> p[stringPreferencesKey(name)] = e.getString("v")
            "ss" -> p[stringSetPreferencesKey(name)] = e.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() }
        }
    }
}
