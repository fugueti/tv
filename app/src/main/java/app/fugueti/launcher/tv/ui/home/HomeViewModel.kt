package app.fugueti.launcher.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.fugueti.launcher.tv.FuguetiApp
import app.fugueti.launcher.tv.data.AppRepository
import app.fugueti.launcher.tv.data.ChannelRepository
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.LauncherPrefs
import app.fugueti.launcher.tv.data.TvRow
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.data.WeatherRepository
import app.fugueti.launcher.tv.data.moveItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
import kotlinx.coroutines.flow.mapLatest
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
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val moves = combine(move, rowMove) { m, r -> m to r }

    private data class WeatherConfig(val enabled: Boolean, val city: String, val imperial: Boolean, val wind: WindUnit)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val weather = prefs.settings
        .map { WeatherConfig(it.weatherEnabled, it.weatherCity, it.weatherImperial, it.weatherWindUnit) }
        .distinctUntilChanged()
        .flatMapLatest { config ->
            if (!config.enabled) flowOf(null) else flow<Weather?> {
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
        .onStart { emit(app.lastHomeState?.weather) }

    /**
     * Highlights from Continue watching, then the apps' own rows (one per app first): rebuilt when its first items change or on a new day
     * (checked when the screen comes back), cached on disk by FeaturedRepository.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val featured: StateFlow<List<Featured>> =
        combine(
            prefs.settings.map { it.rowsEnabled && it.featuredEnabled }.distinctUntilChanged(),
            // Only rows the user left on in Suggestions, minus the items they cleared.
            combine(channels, prefs.settings) { ch, s -> FeaturedRepository.pick(ch.rows.filter { s.isRowVisible(it) }, s.featuredDismissed, s.featuredCount) }
                .distinctUntilChanged { a, b -> a.map { it.packageName to it.title } == b.map { it.packageName to it.title } },
            merge(flowOf(Unit), screenResumed),
        ) { on, programs, _ -> if (on) programs else emptyList() }
            .mapLatest { programs -> if (programs.isEmpty()) emptyList() else app.featured.featured(programs) }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<HomeUiState> =
        combine(appRepository.apps, prefs.settings, moves, weather, channels) { apps, settings, (m, r), w, ch ->
            buildHomeState(apps, settings, m, w, ch, r)
        }
            .onEach { if (it.movingPackage == null && it.movingRow == null) app.lastHomeState = it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), app.lastHomeState ?: HomeUiState())

    // --- Move mode --------------------------------------------------------------------------

    fun startMove(packageName: String) {
        move.value = MoveState(packageName, uiState.value.apps.map { it.packageName })
    }

    fun moveBy(delta: Int) {
        val current = move.value ?: return
        move.value = current.copy(order = moveItem(current.order, current.packageName, delta))
    }

    fun endMove(save: Boolean) {
        val current = move.value ?: return
        if (save) viewModelScope.launch {
            prefs.setOrder(current.order)
            move.value = null
        } else {
            move.value = null
        }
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
        val current = rowMove.value ?: return
        rowMove.value = current.copy(order = moveItem(current.order, current.key, delta))
    }

    fun endRowMove(save: Boolean) {
        val current = rowMove.value ?: return
        if (save) viewModelScope.launch {
            prefs.setRowOrder(current.order)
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
    fun resetSuggestions() = launch { prefs.resetSuggestions() }
    fun setFeaturedEnabled(enabled: Boolean) = launch { prefs.setFeaturedEnabled(enabled) }
    fun setFeaturedCount(count: Int) = launch { prefs.setFeaturedCount(count) }
    fun setSuggestionsFirst(first: Boolean) = launch { prefs.setSuggestionsFirst(first) }
    fun setCardTitles(on: Boolean) = launch { prefs.setCardTitles(on) }
    fun setInputTiles(on: Boolean) = launch { prefs.setInputTiles(on) }
    /** Saves the order from Fugueti > Suggestions > Rows > Order. */
    fun setRowOrder(order: List<String>) = launch { prefs.setRowOrder(order) }
    fun setRowsShown(shown: Boolean) = launch { prefs.setRowsShown(shown) }
    /** Hides this series from the spotlight for 30 days (the X on the spotlight). */
    fun dismissFeatured(item: app.fugueti.launcher.tv.data.Featured) = launch { prefs.dismissFeatured(listOf(FeaturedRepository.seriesKey(item.program))) }
    fun restoreFeatured() = launch { prefs.restoreFeatured() }
    fun setProfileAccount(name: String?) = launch { prefs.setProfileAccount(name) }
    fun setAddTile(mode: app.fugueti.launcher.tv.data.AddTile) = launch { prefs.setAddTile(mode) }
    fun setLeftEdge(action: app.fugueti.launcher.tv.data.LeftEdge) = launch { prefs.setLeftEdge(action) }
    fun setAppIcon(pkg: String, choice: String?) = launch { prefs.setAppIcon(pkg, choice) }
    fun setIconPack(pkg: String?) = launch { prefs.setIconPack(pkg) }
    fun setAppSize(size: app.fugueti.launcher.tv.data.AppSize) = launch { prefs.setAppSize(size) }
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
        val Factory = viewModelFactory {
            initializer {
                // Repositories live in the Application: they outlive a destroyed home Activity.
                val app = checkNotNull(this[APPLICATION_KEY]) as FuguetiApp
                HomeViewModel(app, app.appRepository, app.prefs, app.weather, app.channels)
            }
        }
    }
}
