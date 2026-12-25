package app.fugueti.launcher.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.fugueti.launcher.tv.FuguetiApp
import app.fugueti.launcher.tv.data.AppFolder
import app.fugueti.launcher.tv.data.AppRepository
import app.fugueti.launcher.tv.data.ChannelRepository
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.LauncherPrefs
import app.fugueti.launcher.tv.data.TvRow
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.WeatherReading
import app.fugueti.launcher.tv.data.WeatherRepository
import app.fugueti.launcher.tv.data.fullAppOrder
import app.fugueti.launcher.tv.data.fullRowOrder
import app.fugueti.launcher.tv.data.mergeOrder
import app.fugueti.launcher.tv.data.moveItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.merge
import app.fugueti.launcher.tv.data.Featured
import app.fugueti.launcher.tv.data.FeaturedRepository
import app.fugueti.launcher.tv.data.isRowVisible
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import app.fugueti.launcher.tv.data.LauncherSettings
import kotlin.time.Duration.Companion.minutes

class HomeViewModel(
    private val app: FuguetiApp,
    appRepository: AppRepository,
    val prefs: LauncherPrefs,
    private val weatherRepository: WeatherRepository,
    private val channelRepository: ChannelRepository,
) : ViewModel() {

    private val move = MutableStateFlow<MoveState?>(null)
    private val rowMove = MutableStateFlow<RowMoveState?>(null)
    private val channelRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val screenResumed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val permission = MutableStateFlow(channelRepository.hasPermission())

    // Shared: the home state and the highlights read the same TvProvider query.
    private val channels = combine(channelRepository.rows(channelRefresh), permission) { rows, granted ->
        ChannelsState(rows, granted)
    }
        // The apps do not wait for the TV's channels, which a new process reads for the first time.
        .onStart { if (permission.value && channelRepository.neverRead) emit(ChannelsState(permission = true, loading = true)) }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** What the screen starts with when it was not created before in this process. */
    private val coldStart: HomeUiState by lazy(::coldStartState)

    private val moves = combine(move, rowMove) { m, r -> m to r }

    private data class WeatherConfig(val enabled: Boolean, val city: String, val imperial: Boolean, val wind: WindUnit)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val weather = prefs.settings
        .map { WeatherConfig(it.weatherEnabled, it.weatherCity, it.weatherImperial, it.weatherWindUnit) }
        .distinctUntilChanged()
        .flatMapLatest { config ->
            if (!config.enabled) flowOf(WeatherReading()) else flow {
                withContext(Dispatchers.IO) { weatherRepository.saved(config.city, config.imperial, config.wind) }?.let { emit(it) }
                while (true) {
                    // No network right after the TV turns on is common: retry sooner.
                    val (result, next) = weatherRepository.current(
                        config.city, config.imperial, config.wind,
                        maxAgeMs = 30.minutes.inWholeMilliseconds, retryMs = 2.minutes.inWholeMilliseconds,
                    )
                    emit(result)
                    // delay() counts uptime, which stops in standby: coming back to the screen also
                    // re-checks (the cache age is wall-clock time, so a recent reading is reused).
                    withTimeoutOrNull(next) { screenResumed.first() }
                }
            }
        }
        // Start from the cached reading (if any) so a recreated screen does not blink the weather.
        .onStart { (app.lastHomeState ?: coldStart).let { emit(WeatherReading(it.weather, it.weatherPlaceNotFound)) } }

    private val _featuredSettled = MutableStateFlow(app.lastHomeState != null || !app.featured.hasSaved())

    /** False while the spotlight of an earlier run is still on its way: its place is kept, so the apps do not move. */
    val featuredSettled: StateFlow<Boolean> = _featuredSettled.asStateFlow()

    /**
     * Highlights from Continue watching, then the apps' own rows (one per app first): rebuilt when its first items change or on a new day
     * (checked when the screen comes back), cached on disk by FeaturedRepository.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val featured: StateFlow<List<Featured>> =
        combine(
            prefs.settings.map { it.rowsEnabled && it.featuredEnabled }.distinctUntilChanged(),
            // Only rows the user left on in Suggestions, minus the items they cleared.
            combine(channels.filter { !it.loading }, prefs.settings) { ch, s -> FeaturedRepository.pick(ch.rows.filter { s.isRowVisible(it) }, s.featuredDismissed, s.featuredCount) }
                // Everything counts, not only the titles: the next episode changes just the link.
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default),
            merge(flowOf(Unit), screenResumed),
        ) { on, programs, _ -> if (on) programs else emptyList() }
            .flatMapLatest { app.featured.featured(it) }
            .onEach { _featuredSettled.value = true }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<HomeUiState> =
        combine(appRepository.apps, prefs.settings, moves, weather, channels) { apps, settings, (m, r), w, ch ->
            // Suggestions above the apps: shown first, the apps would then be pushed off the screen.
            if (ch.loading && (settings.suggestionsFirst || !settings.appsShown) && settings.rowsEnabled && settings.rowsShown)
                HomeUiState(settings = settings, weather = w.weather, weatherPlaceNotFound = w.placeNotFound, allApps = apps, channelsPermission = ch.permission)
            else buildHomeState(apps, settings, m, w.weather, ch, r, w.placeNotFound)
        }
            .onEach { if (!it.loading && it.movingPackage == null && it.movingRow == null) app.lastHomeState = it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), app.lastHomeState ?: coldStart)

    /**
     * After the system kills the process (low-RAM TVs, e.g. TCL, while another app is open), the home
     * screen comes back with no cached state. Read the saved settings before the first frame so it is
     * not drawn once with the default layout (big top bar) and then redrawn with the user's. The
     * same for the last weather.
     */
    private fun coldStartState(): HomeUiState {
        val settings = runCatching { kotlinx.coroutines.runBlocking { prefs.settings.first() } }.getOrDefault(LauncherSettings())
        val weather = if (settings.weatherEnabled) weatherRepository.saved(settings.weatherCity, settings.weatherImperial, settings.weatherWindUnit)?.weather else null
        return HomeUiState(settings = settings, weather = weather)
    }

    // --- Move mode --------------------------------------------------------------------------

    fun startMove(packageName: String) {
        move.value = MoveState(packageName, uiState.value.apps.map { it.packageName })
    }

    fun moveBy(delta: Int) {
        val current = move.value?.takeIf { !it.saving } ?: return
        move.value = current.copy(order = moveItem(current.order, current.packageName, delta))
    }

    fun endMove(save: Boolean) {
        val current = move.value?.takeIf { !it.saving } ?: return
        if (save) viewModelScope.launch {
            move.value = current.copy(saving = true)
            prefs.setOrder(savedOrder(current.order))
            move.value = null
        } else {
            move.value = null
        }
    }

    // --- Folders ---------------------------------------------------------------------------

    private val folders get() = uiState.value.settings.folders
    private val gridOrder get() = uiState.value.apps.map { it.packageName }

    /** [grid] (what is on screen) as the order to save: apps not on screen keep their place. */
    private fun savedOrder(grid: List<String>, removed: Set<String> = emptySet()): List<String> =
        uiState.value.let { mergeOrder(fullAppOrder(it.allApps, it.settings), grid, removed) }

    private fun savedRowOrder(rows: List<String>): List<String> =
        uiState.value.let { mergeOrder(fullRowOrder(it.allRows, it.settings), rows) }

    /** Puts [pkg] in a new folder named [name], after the last app of the grid; returns its id. */
    fun createFolder(pkg: String, name: String): String {
        val folder = AppFolder(System.currentTimeMillis().toString(36), name, listOf(pkg))
        // Right after the last app or folder (input tiles at the end stay after it).
        val grid = uiState.value.apps.filter { it.packageName != pkg }
        val at = grid.indexOfLast { !it.isInput } + 1
        val order = grid.map { it.packageName }
        val withFolder = order.take(at) + folder.key + order.drop(at)
        launch { prefs.setFolders(folders.map { it.copy(apps = it.apps - pkg) } + folder, savedOrder(withFolder, setOf(pkg))) }
        return folder.id
    }

    /** Moves [pkg] (from the grid or another folder) to the end of folder [id]. */
    fun addToFolder(pkg: String, id: String) = launch {
        prefs.setFolders(folders.map { if (it.id == id) it.copy(apps = it.apps - pkg + pkg) else it.copy(apps = it.apps - pkg) }, savedOrder(gridOrder - pkg, setOf(pkg)))
    }

    /** Takes [pkg] out of its folder: it goes back to the grid right after the folder. */
    fun removeFromFolder(pkg: String) = launch {
        val folder = folders.firstOrNull { pkg in it.apps } ?: return@launch
        val order = gridOrder.flatMap { if (it == folder.key) listOf(it, pkg) else listOf(it) }
        prefs.setFolders(folders.map { if (it.id == folder.id) it.copy(apps = it.apps - pkg) else it }, savedOrder(order))
    }

    /** New order of folder [id]'s apps (from move mode); apps not shown keep their place at the end. */
    fun setFolderOrder(id: String, order: List<String>) = launch {
        prefs.setFolders(folders.map { if (it.id == id) it.copy(apps = order + (it.apps - order.toSet())) else it })
    }

    fun renameFolder(id: String, name: String) = launch {
        prefs.setFolders(folders.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it })
    }

    /** Removes the folder; its apps go back to the grid where the folder was. */
    fun deleteFolder(id: String) = launch {
        val folder = folders.firstOrNull { it.id == id } ?: return@launch
        // Its hidden apps too: shown again, they come back here.
        val order = gridOrder.flatMap { if (it == folder.key) folder.apps else listOf(it) }
        prefs.setFolders(folders.filter { it.id != id }, savedOrder(order, setOf(folder.key)))
    }

    // --- Channel rows ---------------------------------------------------------------------

    /** Call when returning to the screen (permission may have been granted) and after the request. */
    /** Call from onResume: the weather is re-checked (it may be hours old after standby). */
    fun onScreenResumed() {
        screenResumed.tryEmit(Unit)
    }

    fun refreshChannels() {
        permission.value = channelRepository.hasPermission()
        channelRefresh.tryEmit(Unit)
    }

    fun startRowMove(key: String) {
        rowMove.value = RowMoveState(key, uiState.value.rows.map { it.key })
    }

    fun moveRowBy(delta: Int) {
        val current = rowMove.value?.takeIf { !it.saving } ?: return
        rowMove.value = current.copy(order = moveItem(current.order, current.key, delta))
    }

    fun endRowMove(save: Boolean) {
        val current = rowMove.value?.takeIf { !it.saving } ?: return
        if (save) viewModelScope.launch {
            rowMove.value = current.copy(saving = true)
            prefs.setRowOrder(savedRowOrder(current.order))
            rowMove.value = null
        } else {
            rowMove.value = null
        }
    }

    fun setRowVisible(row: TvRow, visible: Boolean) = launch { prefs.setRowVisible(row, visible) }
    fun setWindUnit(unit: WindUnit) = launch { prefs.setWindUnit(unit) }
    fun setClockStyle(style: app.fugueti.launcher.tv.data.ClockStyle) = launch { prefs.setClockStyle(style) }
    fun setClockLayout(layout: app.fugueti.launcher.tv.data.ClockLayout) = launch { prefs.setClockLayout(layout) }

    // --- Preferences ------------------------------------------------------------------------

    fun setVisible(app: InstalledApp, visible: Boolean) = launch { prefs.setVisible(app, visible) }
    fun setWallpaperBase(base: WallpaperBase) = launch { prefs.setWallpaperBase(base) }
    fun setWallpaperPlugin(component: String) = launch { prefs.setWallpaperPlugin(component) }
    fun setTopBar(layout: TopBarLayout) = launch { prefs.setTopBar(layout) }
    fun resetTopBar() = launch { prefs.resetTopBar() }
    fun setWallpaperColor(argb: Int) = launch { prefs.setWallpaperColor(argb) }
    fun setRowsEnabled(enabled: Boolean) = launch { prefs.setRowsEnabled(enabled) }
    fun resetAll() = launch { prefs.resetAll() }
    fun resetApps() = launch { prefs.resetApps() }
    fun resetClock() = launch { prefs.resetClock() }
    fun resetSuggestions() = launch { prefs.resetSuggestions() }
    fun setFeaturedEnabled(enabled: Boolean) = launch { prefs.setFeaturedEnabled(enabled) }
    fun setFeaturedCount(count: Int) = launch { prefs.setFeaturedCount(count) }
    fun setFeaturedRight(right: Boolean) = launch { prefs.setFeaturedRight(right) }
    fun setSuggestionsFirst(first: Boolean) = launch { prefs.setSuggestionsFirst(first) }
    fun setCardTitles(on: Boolean) = launch { prefs.setCardTitles(on) }

    // Held ◀ ▶ step many times a second: only the value it rests on is saved.
    private var cardSizeJob: kotlinx.coroutines.Job? = null
    private var posterSizeJob: kotlinx.coroutines.Job? = null
    private var rowSpacingJob: kotlinx.coroutines.Job? = null
    private var appRowSpacingJob: kotlinx.coroutines.Job? = null
    fun setCardSize(percent: Int) {
        cardSizeJob?.cancel()
        cardSizeJob = viewModelScope.launch { kotlinx.coroutines.delay(PERCENT_SAVE_MS); prefs.setCardSize(percent) }
    }
    fun setPosterSize(percent: Int) {
        posterSizeJob?.cancel()
        posterSizeJob = viewModelScope.launch { kotlinx.coroutines.delay(PERCENT_SAVE_MS); prefs.setPosterSize(percent) }
    }
    fun setRowSpacing(percent: Int) {
        rowSpacingJob?.cancel()
        rowSpacingJob = viewModelScope.launch { kotlinx.coroutines.delay(PERCENT_SAVE_MS); prefs.setRowSpacing(percent) }
    }
    fun setAppRowSpacing(percent: Int) {
        appRowSpacingJob?.cancel()
        appRowSpacingJob = viewModelScope.launch { kotlinx.coroutines.delay(PERCENT_SAVE_MS); prefs.setAppRowSpacing(percent) }
    }
    fun setAppsShown(shown: Boolean) = launch { prefs.setAppsShown(shown) }
    fun setAppsOneLine(on: Boolean) = launch { prefs.setAppsOneLine(on) }
    fun setInputTiles(on: Boolean) = launch { prefs.setInputTiles(on) }
    /** Saves the grid's order from Fugueti > Apps > Choose apps. */
    fun setAppOrder(order: List<String>) = launch { prefs.setOrder(savedOrder(order)) }

    /** Saves the order from Fugueti > Suggestions > Choose suggestions. */
    fun setRowOrder(order: List<String>) = launch { prefs.setRowOrder(savedRowOrder(order)) }
    fun setRowsShown(shown: Boolean) = launch { prefs.setRowsShown(shown) }
    /** Hides this series from the spotlight for 30 days (the X on the spotlight). */
    fun dismissFeatured(item: app.fugueti.launcher.tv.data.Featured) = launch { prefs.dismissFeatured(listOf(FeaturedRepository.seriesKey(item.program))) }
    /** Hides this one card (this episode) from Continue watching for 30 days; the series stays. */
    fun hideProgram(p: app.fugueti.launcher.tv.data.TvProgram) = launch { prefs.dismissFeatured(listOf(cardKey(p))) }
    fun restoreFeatured() = launch { prefs.restoreFeatured() }
    fun setProfileAccount(name: String?) = launch { prefs.setProfileAccount(name) }
    fun setAddTile(mode: app.fugueti.launcher.tv.data.AddTile) = launch { prefs.setAddTile(mode) }
    fun setLeftEdge(action: app.fugueti.launcher.tv.data.LeftEdge) = launch { prefs.setLeftEdge(action) }
    fun setRightEdge(action: app.fugueti.launcher.tv.data.RightEdge) = launch { prefs.setRightEdge(action) }
    fun setAppIcon(pkg: String, choice: String?) = launch { prefs.setAppIcon(pkg, choice) }
    fun setIconPack(pkg: String?) = launch { prefs.setIconPack(pkg) }
    fun setAppTransparency(value: app.fugueti.launcher.tv.data.AppTransparency) = launch { prefs.setAppTransparency(value) }
    fun setCardTransparency(value: app.fugueti.launcher.tv.data.AppTransparency) = launch { prefs.setCardTransparency(value) }
    private var appScaleJob: kotlinx.coroutines.Job? = null
    fun setAppScale(percent: Int) {
        appScaleJob?.cancel()
        appScaleJob = viewModelScope.launch { kotlinx.coroutines.delay(PERCENT_SAVE_MS); prefs.setAppScale(percent) }
    }
    private var textScaleJob: kotlinx.coroutines.Job? = null
    fun setTextScale(percent: Int) {
        textScaleJob?.cancel()
        textScaleJob = viewModelScope.launch { kotlinx.coroutines.delay(PERCENT_SAVE_MS); prefs.setTextScale(percent) }
    }
    fun setRowTitles(shown: Boolean) = launch { prefs.setRowTitles(shown) }
    fun setDimUnfocused(on: Boolean) = launch { prefs.setDimUnfocused(on) }
    fun setAppNames(names: app.fugueti.launcher.tv.data.AppNames) = launch { prefs.setAppNames(names) }
    fun setAppStyle(style: app.fugueti.launcher.tv.data.AppStyle) = launch { prefs.setAppStyle(style) }
    fun onCustomWallpaperSaved() = launch { prefs.onCustomWallpaperSaved() }
    fun setWeatherEnabled(enabled: Boolean) = launch { prefs.setWeatherEnabled(enabled) }
    fun setWeatherImperial(imperial: Boolean) = launch { prefs.setWeatherImperial(imperial) }
    fun setWeatherCity(city: String) = launch { prefs.setWeatherCity(city) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        private const val PERCENT_SAVE_MS = 150L
        val Factory = viewModelFactory {
            initializer {
                // Repositories live in the Application: they outlive a destroyed home Activity.
                val app = checkNotNull(this[APPLICATION_KEY]) as FuguetiApp
                HomeViewModel(app, app.appRepository, app.prefs, app.weather, app.channels)
            }
        }
    }
}
