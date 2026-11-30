package app.fugueti.launcher.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.AppRepository
import app.fugueti.launcher.tv.data.ChannelRepository
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.LauncherPrefs
import app.fugueti.launcher.tv.data.TvRow
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.WallpaperBase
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
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

class HomeViewModel(
    appRepository: AppRepository,
    val prefs: LauncherPrefs,
    private val weatherRepository: WeatherRepository,
    private val channelRepository: ChannelRepository,
) : ViewModel() {

    private val move = MutableStateFlow<MoveState?>(null)
    private val rowMove = MutableStateFlow<RowMoveState?>(null)
    private val channelRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val permission = MutableStateFlow(channelRepository.hasPermission())

    private val channels = combine(channelRepository.rows(channelRefresh), permission) { rows, granted ->
        ChannelsState(rows, granted)
    }

    private val moves = combine(move, rowMove) { m, r -> m to r }

    private data class WeatherConfig(val enabled: Boolean, val city: String, val imperial: Boolean, val wind: WindUnit)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val weather = prefs.settings
        .map { WeatherConfig(it.weatherEnabled, it.weatherCity, it.weatherImperial, it.weatherWindUnit) }
        .distinctUntilChanged()
        .flatMapLatest { config ->
            if (!config.enabled) flowOf(null) else flow<Weather?> {
                while (true) {
                    val result = runCatching { weatherRepository.fetch(config.city, config.imperial, config.wind) }.getOrNull()
                    emit(result)
                    // No network right after the TV turns on is common: retry sooner.
                    delay(if (result == null) 2.minutes else 30.minutes)
                }
            }
        }
        .onStart { emit(null) }

    val uiState: StateFlow<HomeUiState> =
        combine(appRepository.apps, prefs.settings, moves, weather, channels) { apps, settings, (m, r), w, ch ->
            buildHomeState(apps, settings, m, w, ch, r)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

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
    fun setWallpaperColor(argb: Int) = launch { prefs.setWallpaperColor(argb) }
    fun setWallpaperDynamic(enabled: Boolean) = launch { prefs.setWallpaperDynamic(enabled) }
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
                val application = checkNotNull(this[APPLICATION_KEY])
                HomeViewModel(
                    AppRepository(application),
                    LauncherPrefs(application),
                    WeatherRepository(),
                    ChannelRepository(application, application.getString(R.string.row_watch_next)),
                )
            }
        }
    }
}
