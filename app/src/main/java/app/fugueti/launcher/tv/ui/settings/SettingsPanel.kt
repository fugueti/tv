package app.fugueti.launcher.tv.ui.settings

import androidx.activity.compose.BackHandler
import android.net.Uri
import android.widget.Toast
import app.fugueti.launcher.tv.system.SettingsBackup
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.fugueti.launcher.tv.BuildConfig
import app.fugueti.launcher.tv.system.DefaultHome
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import app.fugueti.launcher.tv.system.PluginWallpapers
import app.fugueti.launcher.tv.ui.home.requesterOf
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import app.fugueti.launcher.tv.data.WallpaperColor
import app.fugueti.launcher.tv.data.AddTile
import app.fugueti.launcher.tv.data.AppStyle
import app.fugueti.launcher.tv.data.AppSize
import app.fugueti.launcher.tv.data.AppNames
import app.fugueti.launcher.tv.data.LeftEdge
import app.fugueti.launcher.tv.data.hexOf
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.luminance
import app.fugueti.launcher.tv.ui.theme.FuguetiTeal
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.ui.theme.FuguetiFont
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.data.TopBarPill
import kotlin.math.roundToInt
import app.fugueti.launcher.tv.data.PillTint
import app.fugueti.launcher.tv.data.FeaturedRepository
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.TopBarItem
import app.fugueti.launcher.tv.data.WallpaperColors
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.ClockLayout
import app.fugueti.launcher.tv.data.ClockStyle
import app.fugueti.launcher.tv.data.ClockWeight
import app.fugueti.launcher.tv.data.ClockSize
import app.fugueti.launcher.tv.data.ClockDate
import app.fugueti.launcher.tv.data.ClockFormat
import app.fugueti.launcher.tv.data.ClockSeparator
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.ui.home.ClockWeather
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import app.fugueti.launcher.tv.data.isRowVisible
import app.fugueti.launcher.tv.data.isVisible
import app.fugueti.launcher.tv.system.SystemActions
import app.fugueti.launcher.tv.system.UpdateState
import app.fugueti.launcher.tv.system.Updates
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import kotlinx.coroutines.delay
import app.fugueti.launcher.tv.system.qrBitmap
import app.fugueti.launcher.tv.ui.components.rememberAppImage
import app.fugueti.launcher.tv.ui.home.HomeUiState
import app.fugueti.launcher.tv.ui.home.HomeViewModel
import app.fugueti.launcher.tv.ui.home.tryFocus

sealed interface SettingsRoute {
    data object Main : SettingsRoute
    /** Long press → Change image, for one app. */
    data class AppIcon(val packageName: String) : SettingsRoute
    data object Apps : SettingsRoute
    /** Which apps are in folder [id] (Add apps, from the folder). */
    data class FolderApps(val id: String) : SettingsRoute
    data object Wallpaper : SettingsRoute
    data object Colors : SettingsRoute
    data object Hex : SettingsRoute
    data object Rows : SettingsRoute
    data object Weather : SettingsRoute
    data object City : SettingsRoute
    data object Wind : SettingsRoute
    data object Temperature : SettingsRoute
    data object ClockLayouts : SettingsRoute
    data object ClockStyles : SettingsRoute
    data object About : SettingsRoute
    data object Donate : SettingsRoute
    data object Reset : SettingsRoute
    data object Backup : SettingsRoute
    data object Manage : SettingsRoute
    data class BackupRestore(val uri: String, val name: String, val modified: Long, val deletable: Boolean = true) : SettingsRoute
    data object Featured : SettingsRoute
    data object RowLayout : SettingsRoute
    data object RowOrder : SettingsRoute
    data object Sources : SettingsRoute
    data object TopBar : SettingsRoute
    /** One top bar entry: an item, or the shortcuts pill as a whole ([item] null). */
    data class TopBarEdit(val item: TopBarItem?) : SettingsRoute
    data object TopBarLook : SettingsRoute
    data object TopBarColor : SettingsRoute
    data class Qr(val title: String, val text: String, @StringRes val hint: Int) : SettingsRoute
}

private data class Donation(val title: String, val address: String, val color: Long)

private val Donations = listOf(
    Donation("BITCOIN (BTC)", "bc1q6mxhcxm8wtgfrph8cs5a7vxewas4sztg00ryz4", 0xFFF08A24),
    Donation("LIGHTNING (BTC)", "fugueti@cake.cash", 0xFF9B5CF6),
    Donation("EVM (ETH/USDC/USDT • POLYGON/BASE/ARB)", "0x34260B953eC6e56e62121Aa3913db3ED89C69A2E", 0xFF7C83F0),
    Donation("SOLANA (SOL/USDC/USDT)", "EQSZYBNCdQ8jK3x78KeYCRQkrDN6dtMauJHpk9am8QES", 0xFF2FC58C),
    Donation("PIX (BRL)", "pix@fugueti.app", 0xFF2F9E74),
)

private val PanelWidth = 400.dp

private const val GITHUB_URL = "https://github.com/fugueti/tv"
private const val DEVELOPER_URL = "https://github.com/victorwalter"

/**
 * Side panel over the home screen (like the Android TV options menu).
 * Focus stays trapped in the panel; Back goes up one level and closes it from the first level.
 */
@Composable
fun SettingsPanel(
    route: SettingsRoute,
    state: HomeUiState,
    viewModel: HomeViewModel,
    system: SystemActions,
    onNavigate: (SettingsRoute) -> Unit,
    onBack: () -> Unit,
    onPickWallpaper: () -> Unit,
    onRequestChannels: () -> Unit,
    onPickIconImage: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val firstFocus = remember(route) { FocusRequester() }
    var donationPreview by remember { mutableStateOf(Donations.first()) }
    // Solid: the focused tile's color (null = the "#" tile), named in the caption under the grid.
    var colorFocus by remember { mutableStateOf<Int?>(null) }
    var layoutPreview by remember { mutableStateOf(state.settings.clockLayout) }
    // Backup files in Download/Fugueti, read again after each new backup.
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var backupTick by remember { mutableIntStateOf(0) }
    var backups by remember { mutableStateOf<List<SettingsBackup.Entry>>(emptyList()) }
    LaunchedEffect(route == SettingsRoute.Backup, backupTick) {
        if (route == SettingsRoute.Backup) backups = SettingsBackup.list(context)
    }

    var plugins by remember { mutableStateOf<List<PluginWallpapers.Provider>>(emptyList()) }
    LaunchedEffect(route == SettingsRoute.Wallpaper) {
        if (route == SettingsRoute.Wallpaper) plugins = system.wallpaperPlugins()
    }

    // In Donate the QR fills the free area: an opaque backdrop keeps the home screen from competing with it.
    val backdrop = if (route == SettingsRoute.Donate || route == SettingsRoute.ClockLayouts || route == SettingsRoute.ClockStyles) Color(0xFF060F18) else Color.Black.copy(alpha = 0.35f)
    Box(Modifier.fillMaxSize().background(backdrop)) {
        // In Donate, the focused item's QR shows large in the free area left of the panel.
        // In Clock layout, the focused option is drawn large, with the real weather, left of the panel.
        if (route == SettingsRoute.ClockLayouts || route == SettingsRoute.ClockStyles) {
            Box(
                // Anchored on the right like on the home screen: the weather grows to the left.
                Modifier.fillMaxHeight().fillMaxWidth().padding(end = PanelWidth + 48.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                ClockWeather(
                    if (route == SettingsRoute.ClockLayouts) layoutPreview else state.settings.clockLayout,
                    state.settings.clockStyle,
                    state.weather ?: PreviewWeather,
                    modifier = Modifier.graphicsLayer {
                        scaleX = 1.25f; scaleY = 1.25f
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    },
                )
            }
        }
        if (route == SettingsRoute.Donate) {
            DonationPreview(
                donation = donationPreview,
                modifier = Modifier.fillMaxHeight().fillMaxWidth().padding(end = PanelWidth),
            )
        }
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(PanelWidth)
                .background(Color(0xF013212E))
                .padding(top = 40.dp, start = 24.dp, end = 24.dp)
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } },
        ) {
            Text(text = title(route), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(16.dp))
            key(route) {
                if (route is SettingsRoute.AppIcon) AppIconPicker(route.packageName, state, viewModel, firstFocus, onPickIconImage, onBack)
                else LazyColumn(
                    modifier = Modifier.fillMaxSize().focusRequester(firstFocus),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (route) {
                        is SettingsRoute.AppIcon -> Unit
                        SettingsRoute.Main -> mainItems(onNavigate) { firstFocus.tryFocus() }
                        SettingsRoute.Apps -> appsItems(state, viewModel)
                        is SettingsRoute.FolderApps -> folderAppsItems(route.id, state, viewModel)
                        SettingsRoute.Wallpaper -> wallpaperItems(state, viewModel, system, plugins, onNavigate, onPickWallpaper)
                        SettingsRoute.Colors -> colorItems(state, viewModel, colorFocus, { colorFocus = it }, onNavigate)
                        SettingsRoute.Hex -> item { HexEditor(state.settings.wallpaperColor, viewModel::setWallpaperColor, onBack) }
                        SettingsRoute.Rows -> rowsItems(state, viewModel, onNavigate, onRequestChannels)
                        SettingsRoute.Featured -> featuredItems(state, viewModel)
                        SettingsRoute.RowLayout -> rowLayoutItems(state, viewModel, onNavigate)
                        SettingsRoute.RowOrder -> item { RowOrderEditor(state, viewModel) }
                        SettingsRoute.Sources -> sourcesItems(state, viewModel, onRequestChannels)
                        SettingsRoute.TopBar -> topBarItems(state, viewModel, onNavigate)
                        is SettingsRoute.TopBarEdit -> topBarEditItems(route.item, state, viewModel)
                        SettingsRoute.TopBarLook -> topBarLookItems(state, viewModel, onNavigate)
                        SettingsRoute.TopBarColor -> topBarColorItems(state, viewModel)
                        SettingsRoute.Weather -> weatherItems(state, viewModel, onNavigate)
                        SettingsRoute.Wind -> windItems(state, viewModel)
                        SettingsRoute.Temperature -> temperatureItems(state, viewModel)
                        SettingsRoute.ClockStyles -> clockStyleItems(state.settings.clockStyle, viewModel::setClockStyle)
                        SettingsRoute.ClockLayouts -> clockLayoutItems(state, viewModel) { layoutPreview = it }
                        SettingsRoute.City -> item { CityEditor(state.settings.weatherCity, viewModel::setWeatherCity, onBack) }
                        SettingsRoute.About -> aboutItems(system, onNavigate)
                        SettingsRoute.Manage -> manageItems(onNavigate)
                        SettingsRoute.Reset -> resetItems(onBack) {
                            viewModel.resetAll()
                            layoutPreview = ClockLayout.BESIDE
                            onBack()
                        }
                        SettingsRoute.Backup -> backupItems(backups, onNavigate) {
                            scope.launch {
                                val name = SettingsBackup.save(context, viewModel.prefs)
                                Toast.makeText(context, if (name != null) resources.getString(R.string.backup_saved, name) else resources.getString(R.string.backup_failed), Toast.LENGTH_LONG).show()
                                backupTick++
                            }
                        }
                        is SettingsRoute.BackupRestore -> backupRestoreItems(route, onBack, onRestore = {
                            scope.launch {
                                val ok = SettingsBackup.restore(context, viewModel.prefs, Uri.parse(route.uri))
                                Toast.makeText(context, if (ok) R.string.backup_restored else R.string.backup_restore_failed, Toast.LENGTH_LONG).show()
                                if (ok) onBack()
                            }
                        }, onDelete = {
                            scope.launch {
                                val ok = SettingsBackup.delete(context, Uri.parse(route.uri))
                                Toast.makeText(context, if (ok) R.string.backup_deleted else R.string.backup_delete_failed, Toast.LENGTH_SHORT).show()
                                if (ok) onBack()
                            }
                        })
                        SettingsRoute.Donate -> donateItems(onNavigate) { donationPreview = it }
                        is SettingsRoute.Qr -> item { QrView(route) }
                    }
                }
            }
        }
    }
    LaunchedEffect(route) { runCatching { firstFocus.requestFocus() } }
}

@Composable
private fun title(route: SettingsRoute): String = when (route) {
    is SettingsRoute.AppIcon -> stringResource(R.string.menu_change_icon)
    SettingsRoute.Main -> stringResource(R.string.launcher_settings_title)
    SettingsRoute.Apps -> stringResource(R.string.settings_apps)
    is SettingsRoute.FolderApps -> stringResource(R.string.folder_add_apps)
    SettingsRoute.Wallpaper -> stringResource(R.string.settings_wallpaper)
    SettingsRoute.Colors -> stringResource(R.string.wallpaper_solid)
    SettingsRoute.Hex -> stringResource(R.string.wallpaper_hex)
    SettingsRoute.Rows -> stringResource(R.string.settings_rows)
    SettingsRoute.Weather -> stringResource(R.string.settings_weather)
    SettingsRoute.City -> stringResource(R.string.weather_city)
    SettingsRoute.Wind -> stringResource(R.string.weather_wind_unit)
    SettingsRoute.Temperature -> stringResource(R.string.weather_temp_unit)
    SettingsRoute.ClockLayouts -> stringResource(R.string.clock_layout)
    SettingsRoute.ClockStyles -> stringResource(R.string.clock_style)
    SettingsRoute.About -> stringResource(R.string.settings_about)
    SettingsRoute.Reset -> stringResource(R.string.reset_default)
    SettingsRoute.Backup -> stringResource(R.string.settings_backup)
    SettingsRoute.Manage -> stringResource(R.string.settings_manage)
    is SettingsRoute.BackupRestore -> stringResource(R.string.backup_restore)
    SettingsRoute.Featured -> stringResource(R.string.featured_title)
    SettingsRoute.RowLayout -> stringResource(R.string.rows_title)
    SettingsRoute.RowOrder -> stringResource(R.string.row_order)
    SettingsRoute.Sources -> stringResource(R.string.sources_title)
    SettingsRoute.TopBar -> stringResource(R.string.settings_top_bar)
    SettingsRoute.TopBarLook -> stringResource(R.string.topbar_look)
    SettingsRoute.TopBarColor -> stringResource(R.string.topbar_color)
    is SettingsRoute.TopBarEdit -> stringResource(route.item?.let(::topBarName) ?: R.string.topbar_shortcuts)
    SettingsRoute.Donate -> stringResource(R.string.about_donate)
    is SettingsRoute.Qr -> route.title
}

// --- Screens -----------------------------------------------------------------------------------------

private fun LazyListScope.mainItems(onNavigate: (SettingsRoute) -> Unit, onDefaultHomeGone: () -> Unit) {
    item { DefaultHomeRow(onNavigate, onDefaultHomeGone) }
    item { SettingRow(R.string.settings_top_bar, stringResource(R.string.settings_top_bar_desc), chevron = true) { onNavigate(SettingsRoute.TopBar) } }
    item { SettingRow(R.string.settings_weather, stringResource(R.string.settings_weather_desc), chevron = true) { onNavigate(SettingsRoute.Weather) } }
    item { SettingRow(R.string.settings_apps, stringResource(R.string.settings_apps_desc), chevron = true) { onNavigate(SettingsRoute.Apps) } }
    item { SettingRow(R.string.settings_rows, stringResource(R.string.settings_rows_desc), chevron = true) { onNavigate(SettingsRoute.Rows) } }
    item { SettingRow(R.string.settings_wallpaper, stringResource(R.string.settings_wallpaper_desc), chevron = true) { onNavigate(SettingsRoute.Wallpaper) } }
    item { SettingRow(R.string.settings_manage, stringResource(R.string.settings_manage_desc), chevron = true) { onNavigate(SettingsRoute.Manage) } }
    item {
        // "Version 0.0.4", or "Update available" when the updater found one (same as the badge).
        val context = LocalContext.current
        val update by Updates.available.collectAsStateWithLifecycle()
        val desc = if (update != null) stringResource(R.string.update_available)
        else stringResource(R.string.about_version, Updates.currentVersion(context))
        SettingRow(R.string.settings_about, desc) { onNavigate(SettingsRoute.About) }
    }
}

/**
 * Top bar: every entry in the bar's order, the shortcuts indented under their pill. OK opens the
 * entry (show/hide, move); the real bar stays visible left of the panel as a live preview.
 */
private fun LazyListScope.topBarItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val layout = state.settings.topBar
    item(key = "look") {
        SettingRow(R.string.topbar_look, stringResource(R.string.topbar_look_desc), chevron = true) { onNavigate(SettingsRoute.TopBarLook) }
    }
    layout.pills.forEach { pill ->
        if (pill == TopBarPill.SHORTCUTS) {
            item(key = "pill-shortcuts") {
                val names = layout.shownShortcuts.map { stringResource(topBarName(it)) }.joinToString(" · ")
                SettingRow(R.string.topbar_shortcuts, names, chevron = true) { onNavigate(SettingsRoute.TopBarEdit(null)) }
            }
            items(layout.shortcuts, key = { it.name }) { item ->
                SettingRow(topBarName(item), topBarStatus(layout, item), chevron = true, indent = true) { onNavigate(SettingsRoute.TopBarEdit(item)) }
            }
        } else {
            val item = pill.items.single()
            item(key = item.name) {
                SettingRow(topBarName(item), topBarStatus(layout, item), chevron = true) { onNavigate(SettingsRoute.TopBarEdit(item)) }
            }
        }
    }
    item(key = "reset") {
        SettingRow(R.string.topbar_reset, stringResource(R.string.topbar_reset_desc), enabled = layout != TopBarLayout()) { viewModel.resetTopBar() }
    }
}

/** Pill size, opacity and color: rows cycle on OK like the clock style; the bar on the left updates live. */
private fun LazyListScope.topBarLookItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val layout = state.settings.topBar
    item {
        SettingRow(R.string.clock_size, stringResource(when (layout.size) {
            0 -> R.string.clock_size_small
            1 -> R.string.clock_size_medium
            else -> R.string.clock_size_large
        })) { viewModel.setTopBar(layout.nextSize()) }
    }
    item {
        SettingRow(R.string.topbar_opacity, stringResource(R.string.topbar_percent, (layout.alpha * 100).roundToInt())) {
            viewModel.setTopBar(layout.nextOpacity())
        }
    }
    item { SettingRow(R.string.topbar_color, stringResource(pillTintName(layout.tint)), chevron = true) { onNavigate(SettingsRoute.TopBarColor) } }
}

private fun LazyListScope.topBarColorItems(state: HomeUiState, viewModel: HomeViewModel) {
    val layout = state.settings.topBar
    items(PillTint.entries, key = { it.name }) { tint ->
        SettingRow(pillTintName(tint), checked = layout.tint == tint) { viewModel.setTopBar(layout.copy(tint = tint)) }
    }
}

private fun pillTintName(tint: PillTint): Int = when (tint) {
    PillTint.FROST -> R.string.color_frost
    PillTint.BLACK -> R.string.color_black
    PillTint.WHITE -> R.string.color_white
    PillTint.OCEAN -> R.string.color_ocean
    PillTint.PLUM -> R.string.color_plum
    PillTint.PINE -> R.string.color_pine
    PillTint.WINE -> R.string.color_wine
}

/** One entry: show it (all but Fugueti) and move it; a shortcut moves inside its pill, the rest move their pill. */
private fun LazyListScope.topBarEditItems(item: TopBarItem?, state: HomeUiState, viewModel: HomeViewModel) {
    val layout = state.settings.topBar
    if (item != null) {
        item {
            if (item.canHide) {
                SwitchRow(R.string.topbar_show, if (item == TopBarItem.OPEN_TITLE) R.string.topbar_plugin_only else null, layout.isShown(item)) {
                    viewModel.setTopBar(layout.withShown(item, !layout.isShown(item)))
                }
            } else {
                SettingRow(R.string.topbar_show, stringResource(R.string.topbar_always), checked = true, enabled = false) {}
            }
        }
    }
    item {
        val (at, of) = layout.position(item)
        SettingRow(R.string.topbar_position, stringResource(R.string.topbar_position_value, at, of), enabled = of > 1) {
            viewModel.setTopBar(layout.nextPosition(item))
        }
    }
}

@StringRes
private fun topBarName(item: TopBarItem): Int = when (item) {
    TopBarItem.PROFILE -> R.string.topbar_profile
    TopBarItem.INPUTS -> R.string.home_inputs
    TopBarItem.SLEEP -> R.string.home_sleep
    TopBarItem.SCREENSAVER -> R.string.home_screensaver
    TopBarItem.WIFI -> R.string.home_wifi
    TopBarItem.BLUETOOTH -> R.string.home_bluetooth
    TopBarItem.SOUND -> R.string.home_sound
    TopBarItem.DISPLAY -> R.string.home_display
    TopBarItem.FUGUETI -> R.string.home_fugueti
    TopBarItem.SETTINGS -> R.string.home_settings
    TopBarItem.SEARCH -> R.string.search_short
    TopBarItem.OPEN_TITLE -> R.string.home_open_wallpaper
}

@Composable
private fun topBarStatus(layout: TopBarLayout, item: TopBarItem): String = when {
    !item.canHide -> stringResource(R.string.topbar_always)
    !layout.isShown(item) -> stringResource(R.string.settings_apps_hidden)
    item == TopBarItem.OPEN_TITLE -> stringResource(R.string.topbar_plugin_only)
    else -> stringResource(R.string.row_shown)
}

private fun LazyListScope.appsItems(state: HomeUiState, viewModel: HomeViewModel) {
    item {
        val style = state.settings.appStyle
        SettingRow(R.string.app_style, stringResource(when (style) {
            AppStyle.BANNER -> R.string.app_style_banner
            AppStyle.ROUND -> R.string.app_style_round
            AppStyle.SQUARE -> R.string.app_style_square
        })) { viewModel.setAppStyle(AppStyle.entries[(style.ordinal + 1) % AppStyle.entries.size]) }
    }
    item {
        val size = state.settings.appSize
        SettingRow(R.string.app_size, stringResource(when (size) {
            AppSize.SMALL -> R.string.clock_size_small
            AppSize.MEDIUM -> R.string.clock_size_medium
            AppSize.LARGE -> R.string.clock_size_large
        })) { viewModel.setAppSize(AppSize.entries[(size.ordinal + 1) % AppSize.entries.size]) }
    }
    item {
        val level = state.settings.appTransparency
        val all = app.fugueti.launcher.tv.data.AppTransparency.entries
        SettingRow(R.string.app_transparency, if (level.alpha == 1f) stringResource(R.string.state_off) else stringResource(R.string.topbar_percent, 100 - (level.alpha * 100).roundToInt())) {
            viewModel.setAppTransparency(all[(level.ordinal + 1) % all.size])
        }
    }
    item {
        val names = state.settings.appNames
        SettingRow(R.string.app_names, stringResource(when (names) {
            AppNames.FOCUS -> R.string.app_names_focus
            AppNames.ALWAYS -> R.string.app_names_always
            AppNames.NEVER -> R.string.app_names_never
        })) { viewModel.setAppNames(AppNames.entries[(names.ordinal + 1) % AppNames.entries.size]) }
    }
    item {
        // OK cycles: none → each installed pack → none.
        val context = androidx.compose.ui.platform.LocalContext.current
        val packs by androidx.compose.runtime.produceState(emptyList<app.fugueti.launcher.tv.system.IconPacks.Pack>()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.fugueti.launcher.tv.system.IconPacks.installed(context) }
        }
        val current = packs.indexOfFirst { it.packageName == state.settings.iconPack }
        val status = packs.getOrNull(current)?.label ?: stringResource(R.string.icon_pack_none)
        SettingRow(R.string.icon_pack, status, enabled = packs.isNotEmpty()) {
            viewModel.setIconPack(packs.getOrNull(current + 1)?.packageName)
        }
    }
    item {
        val mode = state.settings.addTile
        SettingRow(R.string.add_tile, stringResource(when (mode) {
            AddTile.SHOWN -> R.string.add_tile_shown
            AddTile.ON_RIGHT -> R.string.add_tile_on_right
            AddTile.HIDDEN -> R.string.add_tile_hidden
        })) { viewModel.setAddTile(AddTile.entries[(mode.ordinal + 1) % AddTile.entries.size]) }
    }
    item {
        SwitchRow(R.string.input_tiles, R.string.input_tiles_desc, state.settings.inputTiles) {
            viewModel.setInputTiles(!state.settings.inputTiles)
        }
    }
    item {
        val action = state.settings.leftEdge
        SettingRow(R.string.left_edge, stringResource(when (action) {
            LeftEdge.NOTHING -> R.string.left_edge_nothing
            LeftEdge.SCREENSAVER -> R.string.home_screensaver
            LeftEdge.SLEEP -> R.string.home_sleep
            LeftEdge.INPUTS -> R.string.home_inputs
            LeftEdge.SETTINGS -> R.string.home_settings
        })) { viewModel.setLeftEdge(LeftEdge.entries[(action.ordinal + 1) % LeftEdge.entries.size]) }
    }
    item {
        val action = state.settings.rightEdge
        SettingRow(R.string.right_edge, stringResource(when (action) {
            app.fugueti.launcher.tv.data.RightEdge.NOTHING -> R.string.right_edge_nothing
            app.fugueti.launcher.tv.data.RightEdge.LOOP -> R.string.right_edge_loop
            app.fugueti.launcher.tv.data.RightEdge.FIRST_SUGGESTION -> R.string.right_edge_suggestion
        })) {
            val all = app.fugueti.launcher.tv.data.RightEdge.entries
            viewModel.setRightEdge(all[(action.ordinal + 1) % all.size])
        }
    }
    val sorted = state.allApps.sortedBy { it.label.lowercase() }
    items(sorted, key = { it.packageName }) { app ->
        val visible = state.settings.isVisible(app)
        val image = rememberAppImage(app)
        ListItem(
            selected = false,
            onClick = { viewModel.setVisible(app, !visible) },
            headlineContent = { Text(app.label, maxLines = 1) },
            supportingContent = {
                Text(stringResource(if (visible) R.string.settings_apps_visible else R.string.settings_apps_hidden))
            },
            leadingContent = {
                Box(Modifier.width(64.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))) {
                    image?.let {
                        Image(it.bitmap, contentDescription = null, contentScale = if (it.isBanner) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
            },
            trailingContent = { Switch(checked = visible, onCheckedChange = null) },
        )
    }
}

/**
 * Add apps to a folder: its apps (checked) and the grid's, by name; OK moves one in or out. One
 * order for both, so a toggled app stays under the focus.
 */
private fun LazyListScope.folderAppsItems(id: String, state: HomeUiState, viewModel: HomeViewModel) {
    val inside = state.apps.firstOrNull { it.folderId == id }?.folderApps.orEmpty()
    val all = (inside + state.apps.filter { !it.isFolder }).sortedBy { it.label.lowercase() }
    items(all, key = { it.packageName }) { app ->
        val checked = app in inside
        val image = rememberAppImage(app)
        ListItem(
            selected = false,
            // The last app stays: an empty folder would leave the grid (Remove folder does that).
            enabled = !(checked && inside.size == 1),
            onClick = { if (checked) viewModel.removeFromFolder(app.packageName) else viewModel.addToFolder(app.packageName, id) },
            headlineContent = { Text(app.label, maxLines = 1) },
            leadingContent = {
                Box(Modifier.width(64.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))) {
                    image?.let {
                        Image(it.bitmap, contentDescription = null, contentScale = if (it.isBanner) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
            },
            trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        )
    }
}

private fun LazyListScope.rowsItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit, onRequestChannels: () -> Unit) {
    // Like "Show weather": everything below the switch is disabled while rows are off.
    val on = state.settings.rowsEnabled
    item { SwitchRow(R.string.rows_show, R.string.settings_rows_desc, on) { viewModel.setRowsEnabled(!on) } }
    item {
        // "On · 2 hidden titles": titles dismissed with the X count too.
        val hidden = state.settings.featuredDismissed.size
        // A wallpaper plugin brings its own titles: the spotlight is off while it is on (the setting is kept).
        val status = if (state.settings.wallpaperBase == WallpaperBase.PLUGIN) stringResource(R.string.featured_off_plugin)
        else stringResource(if (state.settings.featuredEnabled) R.string.state_on else R.string.state_off) +
            if (hidden > 0) " · " + pluralStringResource(R.plurals.featured_restore_desc, hidden, hidden) else ""
        SettingRow(R.string.featured_title, status, chevron = true, enabled = on) { onNavigate(SettingsRoute.Featured) }
    }
    item {
        // "On · Below apps" / "Off · Below apps": the switch and the position at a glance.
        val status = stringResource(if (state.settings.rowsShown) R.string.state_on else R.string.state_off) + " · " +
            stringResource(if (state.settings.suggestionsFirst) R.string.rows_above_apps else R.string.rows_below_apps)
        SettingRow(R.string.rows_title, status, chevron = true, enabled = on) { onNavigate(SettingsRoute.RowLayout) }
    }
    item {
        val status = if (!state.channelsPermission) {
            stringResource(R.string.rows_permission_title)
        } else {
            val total = state.allRows.size
            pluralStringResource(R.plurals.sources_status, total, state.allRows.count { state.settings.isRowVisible(it) }, total)
        }
        SettingRow(R.string.sources_title, status, chevron = true, enabled = on) { onNavigate(SettingsRoute.Sources) }
    }
    item {
        val context = androidx.compose.ui.platform.LocalContext.current
        SettingRow(R.string.suggestions_reset, stringResource(R.string.suggestions_reset_desc)) {
            viewModel.resetSuggestions()
            android.widget.Toast.makeText(context, R.string.suggestions_reset_done, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

/** Rows: shown or not (Spotlight alone), and where they sit on the home screen. */
private fun LazyListScope.rowLayoutItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val shown = state.settings.rowsShown
    item { SwitchRow(R.string.rows_visible, R.string.rows_visible_desc, shown) { viewModel.setRowsShown(!shown) } }
    item {
        SwitchRow(R.string.rows_first, R.string.rows_first_desc, state.settings.suggestionsFirst, enabled = shown) {
            viewModel.setSuggestionsFirst(!state.settings.suggestionsFirst)
        }
    }
    item { SettingRow(R.string.row_order, stringResource(R.string.row_order_desc), chevron = true, enabled = shown && state.rows.size > 1) { onNavigate(SettingsRoute.RowOrder) } }
    item {
        SettingRow(R.string.card_titles, stringResource(if (state.settings.cardTitles) R.string.card_titles_focus else R.string.card_titles_never), enabled = shown) {
            viewModel.setCardTitles(!state.settings.cardTitles)
        }
    }
}

/**
 * The home rows in their order: OK picks one up, ▲ ▼ move it, OK drops it (saved), Back drops it
 * where it was. Same order as long press › Move row on the home screen.
 */
@Composable
private fun RowOrderEditor(state: HomeUiState, viewModel: HomeViewModel) {
    // Keyed by the row keys, not the list: a channel refresh with the same rows keeps the pick in progress.
    val saved = state.rows.map { it.key }
    var order by remember(saved) { mutableStateOf(saved) }
    var picked by remember { mutableStateOf<String?>(null) }
    val titles = state.rows.associate { it.key to it.title }
    val focus = remember { mutableMapOf<String, FocusRequester>() }
    LaunchedEffect(order) { picked?.let { k -> runCatching { focus[k]?.requestFocus() } } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.row_order_hint), fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        order.forEachIndexed { i, k -> key(k) {
            val isPicked = picked == k
            ListItem(
                selected = isPicked,
                onClick = {
                    if (isPicked) { viewModel.setRowOrder(order); picked = null } else picked = k
                },
                headlineContent = { Text(titles[k].orEmpty(), maxLines = 1) },
                supportingContent = { Text(stringResource(R.string.topbar_position_value, i + 1, order.size)) },
                trailingContent = { if (isPicked) Text("▲▼", fontSize = 18.sp) },
                modifier = Modifier.focusRequester(focus.requesterOf(k)).onPreviewKeyEvent { e ->
                    if (!isPicked) return@onPreviewKeyEvent false
                    val down = e.type == KeyEventType.KeyDown
                    when (e.key) {
                        Key.DirectionUp, Key.DirectionDown -> {
                            if (down) order = app.fugueti.launcher.tv.data.moveItem(order, k, if (e.key == Key.DirectionUp) -1 else 1)
                            true
                        }
                        Key.Back -> { if (!down) { order = saved; picked = null }; true }
                        else -> false
                    }
                },
            )
        } }
    }
}

/** Sources: every row the apps publish, all shown until the user turns one off. */
private fun LazyListScope.sourcesItems(state: HomeUiState, viewModel: HomeViewModel, onRequestChannels: () -> Unit) {
    // Fugueti adds no ads, but the apps' own rows may carry them (Sony Select, TCL Selected…).
    item { Text(stringResource(R.string.sources_ads_note), fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
    if (!state.channelsPermission) {
        item { SettingRow(R.string.rows_permission_title, stringResource(R.string.rows_permission_desc), onClick = onRequestChannels) }
        return
    }
    if (state.allRows.isEmpty()) {
        item { Text(stringResource(R.string.settings_rows_empty), color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(16.dp)) }
    }
    items(state.allRows, key = { it.key }) { row ->
        val shown = state.settings.isRowVisible(row)
        ListItem(
            selected = false,
            onClick = { viewModel.setRowVisible(row, !shown) },
            headlineContent = { Text(row.title, maxLines = 1) },
            supportingContent = { Text(stringResource(if (shown) R.string.row_shown else R.string.row_removed)) },
            trailingContent = { Switch(checked = shown, onCheckedChange = null) },
        )
    }
}

/** Spotlight: its own switch, and "Restore" for titles dismissed with the X on the home screen. */
private fun LazyListScope.featuredItems(state: HomeUiState, viewModel: HomeViewModel) {
    val plugin = state.settings.wallpaperBase == WallpaperBase.PLUGIN
    val on = state.settings.featuredEnabled && !plugin
    item {
        SwitchRow(R.string.featured_show, if (plugin) R.string.featured_off_plugin else R.string.featured_show_desc, on, enabled = !plugin) {
            viewModel.setFeaturedEnabled(!state.settings.featuredEnabled)
        }
    }
    item {
        // Cycles 3 → 5 → 10 on OK, like the clock style rows.
        val count = state.settings.featuredCount
        SettingRow(R.string.featured_count, pluralStringResource(R.plurals.featured_count_value, count, count), enabled = on) {
            val all = FeaturedRepository.COUNTS
            viewModel.setFeaturedCount(all[(all.indexOf(count) + 1) % all.size])
        }
    }
    item {
        val right = state.settings.featuredRight
        SettingRow(R.string.featured_side, stringResource(if (right) R.string.side_right else R.string.side_left), enabled = on) {
            viewModel.setFeaturedRight(!right)
        }
    }
    item {
        // Brings back only what Dismiss hid (Reset to default would wipe everything).
        val context = androidx.compose.ui.platform.LocalContext.current
        val hidden = state.settings.featuredDismissed.size
        SettingRow(
            R.string.featured_restore,
            pluralStringResource(R.plurals.featured_restore_desc, hidden, hidden),
            // Also brings back cards hidden from Continue watching, so it works with the spotlight off.
            enabled = hidden > 0,
        ) {
            viewModel.restoreFeatured()
            android.widget.Toast.makeText(context, R.string.featured_restored, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

private fun LazyListScope.wallpaperItems(
    state: HomeUiState,
    viewModel: HomeViewModel,
    system: SystemActions,
    providers: List<PluginWallpapers.Provider>,
    onNavigate: (SettingsRoute) -> Unit,
    onPickWallpaper: () -> Unit,
) {
    val s = state.settings
    item {
        val colorName = WallpaperColors.firstOrNull { it.argb == s.wallpaperColor }?.let { stringResource(it.name) }
        SettingRow(
            R.string.wallpaper_solid,
            if (s.wallpaperBase == WallpaperBase.SOLID) colorName ?: hexOf(s.wallpaperColor) else stringResource(R.string.wallpaper_solid_desc),
            checked = s.wallpaperBase == WallpaperBase.SOLID,
            chevron = true,
        ) { onNavigate(SettingsRoute.Colors) }
    }
    item {
        SettingRow(R.string.wallpaper_picture, stringResource(R.string.wallpaper_picture_desc), checked = s.wallpaperBase == WallpaperBase.PICTURE) {
            viewModel.setWallpaperBase(WallpaperBase.PICTURE)
        }
    }
    item {
        SettingRow(R.string.wallpaper_live, stringResource(R.string.wallpaper_live_desc), checked = s.wallpaperBase == WallpaperBase.LIVE) {
            viewModel.setWallpaperBase(WallpaperBase.LIVE)
        }
    }
    // Projectivy wallpaper plugins (Sofadrop...), one row each; the check is on the one in use
    // (the saved choice, or the first plugin for a setting saved before there was a choice).
    val active = if (s.wallpaperBase != WallpaperBase.PLUGIN) null
    else if (s.wallpaperPlugin == null) providers.firstOrNull()
    else providers.firstOrNull { it.component.flattenToString() == s.wallpaperPlugin }
    items(providers, key = { it.component.flattenToString() }) { provider ->
        ListItem(
            selected = false,
            onClick = { viewModel.setWallpaperPlugin(provider.component.flattenToString()) },
            headlineContent = { Text(provider.label) },
            supportingContent = { Text(stringResource(R.string.wallpaper_plugin_desc)) },
            trailingContent = if (provider == active) { { CheckIcon() } } else null,
        )
    }
    item {
        SettingRow(R.string.wallpaper_custom, stringResource(R.string.wallpaper_custom_desc), checked = s.wallpaperBase == WallpaperBase.CUSTOM) {
            onPickWallpaper()
        }
    }
    // Artwork credit (CC0 asks for nothing, but haven1 deserves it); opens the Fedora wiki page.
    item {
        val title = stringResource(R.string.wallpaper_picture)
        ListItem(
            selected = false,
            onClick = {
                if (!system.openUrl(WALLPAPER_CREDIT_URL)) onNavigate(SettingsRoute.Qr(title, WALLPAPER_CREDIT_URL, R.string.about_scan_link))
            },
            headlineContent = {
                Text(stringResource(R.string.wallpaper_credit), fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
            },
        )
    }
}

private fun LazyListScope.colorItems(
    state: HomeUiState,
    viewModel: HomeViewModel,
    focused: Int?,
    onFocus: (Int?) -> Unit,
    onNavigate: (SettingsRoute) -> Unit,
) {
    val s = state.settings
    val current = if (s.wallpaperBase == WallpaperBase.SOLID) s.wallpaperColor else null
    // Grid navigated with the D-pad; the last tile opens the hex keypad.
    val tiles: List<WallpaperColor?> = WallpaperColors + null
    tiles.chunked(4).forEach { row ->
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { color ->
                    val selected = color != null && color.argb == current
                    Surface(
                        onClick = { if (color != null) viewModel.setWallpaperColor(color.argb) else onNavigate(SettingsRoute.Hex) },
                        modifier = Modifier.weight(1f).aspectRatio(1f).onFocusChanged { if (it.isFocused) onFocus(color?.argb) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = color?.let { Color(it.argb) } ?: Color(0xFF1C2E3E),
                            focusedContainerColor = color?.let { Color(it.argb) } ?: Color(0xFF2A3F52),
                        ),
                        border = ClickableSurfaceDefaults.border(
                            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = if (selected) 0.9f else 0.18f))),
                            focusedBorder = Border(BorderStroke(3.dp, Color.White)),
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            when {
                                color == null -> Text("#", fontSize = 22.sp, color = Color.White)
                                selected -> Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = if (color.argb == 0xFFC4B59A.toInt()) Color.Black else Color.White)
                            }
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    item {
        val shown = focused ?: current
        val name = WallpaperColors.firstOrNull { it.argb == shown }?.let { stringResource(it.name) }
        Text(
            when {
                shown == null -> stringResource(R.string.wallpaper_hex)
                name != null -> "$name · ${hexOf(shown)}"
                else -> hexOf(shown)
            },
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 8.dp, start = 4.dp),
        )
    }
}

/** Hex keypad (0–9, A–F): quicker with a remote than the system keyboard. */
@Composable
private fun HexEditor(initial: Int, onSave: (Int) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(hexOf(initial).drop(1)) }
    // The current color is shown first; the first key typed starts a new value.
    var fresh by remember { mutableStateOf(true) }
    val valid = text.length == 6
    val color = if (valid) Color(0xFF000000.toInt() or text.toInt(16)) else Color(0xFF060F18)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF060F18))
                .border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#" + text.padEnd(6, '_'), fontSize = 24.sp, color = Color.White, modifier = Modifier.weight(1f))
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(color).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(8.dp)))
        }
        "0123456789ABCDEF".chunked(4).forEach { keys ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                keys.forEach { k -> HexKey(k.toString(), Modifier.weight(1f)) {
                    text = if (fresh) k.toString() else if (text.length < 6) text + k else text
                    fresh = false
                } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HexKey("⌫", Modifier.weight(1f)) {
                text = text.dropLast(1)
                fresh = false
            }
            HexKey("OK", Modifier.weight(1f), enabled = valid) {
                onSave(0xFF000000.toInt() or text.toInt(16))
                onDone()
            }
        }
    }
}

@Composable
private fun HexKey(label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xFF1C2E3E),
            contentColor = Color.White,
            focusedContainerColor = Color(0xFFE6F1F4),
            focusedContentColor = Color(0xFF111111),
            disabledContainerColor = Color(0xFF13212E),
            disabledContentColor = Color.White.copy(alpha = 0.3f),
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(label, fontSize = 18.sp) }
    }
}

private fun LazyListScope.weatherItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val s = state.settings
    // Everything below "Show weather" only applies to the weather: disabled while it is off.
    val on = s.weatherEnabled
    item {
        val layout = s.topBar
        SettingRow(R.string.topbar_clock_side, stringResource(if (layout.clockLeft) R.string.side_left else R.string.side_right)) {
            viewModel.setTopBar(layout.copy(clockLeft = !layout.clockLeft))
        }
    }
    item { SettingRow(R.string.clock_style, chevron = true) { onNavigate(SettingsRoute.ClockStyles) } }
    item { SwitchRow(R.string.weather_show, null, s.weatherEnabled) { viewModel.setWeatherEnabled(!s.weatherEnabled) } }
    item {
        SettingRow(R.string.clock_layout, stringResource(clockLayoutLabel(s.clockLayout).first), chevron = true, enabled = on) {
            onNavigate(SettingsRoute.ClockLayouts)
        }
    }
    item {
        val place = when {
            s.weatherCity.isBlank() -> stringResource(R.string.weather_city_auto)
            state.weatherPlaceNotFound -> stringResource(R.string.weather_city_not_found, s.weatherCity)
            else -> s.weatherCity
        }
        SettingRow(R.string.weather_city, place, chevron = true, enabled = on) {
            onNavigate(SettingsRoute.City)
        }
    }
    item {
        SettingRow(R.string.weather_temp_unit, stringResource(temperatureLabel(s.weatherImperial)), chevron = true, enabled = on) {
            onNavigate(SettingsRoute.Temperature)
        }
    }
    item {
        SettingRow(R.string.weather_wind_unit, stringResource(windLabel(s.weatherWindUnit)), chevron = true, enabled = on) {
            onNavigate(SettingsRoute.Wind)
        }
    }
    item {
        Text(
            stringResource(R.string.weather_attribution),
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(16.dp),
        )
    }
}

private fun clockLayoutLabel(layout: ClockLayout): Pair<Int, Int> = when (layout) {
    ClockLayout.LINE -> R.string.clock_layout_line to R.string.clock_layout_line_desc
    ClockLayout.BESIDE -> R.string.clock_layout_beside to R.string.clock_layout_beside_desc
    ClockLayout.BLOCK -> R.string.clock_layout_block to R.string.clock_layout_block_desc
    ClockLayout.MINIMAL -> R.string.clock_layout_minimal to R.string.clock_layout_minimal_desc
}

/** Shown in the layout preview while the real weather has not loaded (or is turned off). */
private val PreviewWeather = Weather(
    temperature = 23, imperial = false, icon = R.drawable.weather_partly, description = R.string.weather_partly_cloudy,
    place = "", minTemperature = 19, maxTemperature = 26, humidity = 72, windSpeed = 5.0, windDirection = 135,
)

private inline fun <reified E : Enum<E>> E.next(): E = enumValues<E>().let { it[(ordinal + 1) % it.size] }

/** Each row cycles through its values on click; the preview on the left updates live. */
private fun LazyListScope.clockStyleItems(style: ClockStyle, onChange: (ClockStyle) -> Unit) {
    item {
        SettingRow(R.string.clock_weight, stringResource(when (style.weight) {
            ClockWeight.THIN -> R.string.clock_weight_thin
            ClockWeight.LIGHT -> R.string.clock_weight_light
            ClockWeight.REGULAR -> R.string.clock_weight_regular
            ClockWeight.BOLD -> R.string.clock_weight_bold
        })) { onChange(style.copy(weight = style.weight.next())) }
    }
    item {
        SettingRow(R.string.clock_size, stringResource(when (style.size) {
            ClockSize.SMALL -> R.string.clock_size_small
            ClockSize.MEDIUM -> R.string.clock_size_medium
            ClockSize.LARGE -> R.string.clock_size_large
        })) { onChange(style.copy(size = style.size.next())) }
    }
    item {
        SettingRow(R.string.clock_date, stringResource(when (style.date) {
            ClockDate.NONE -> R.string.clock_date_none
            ClockDate.BELOW -> R.string.clock_date_below
            ClockDate.LEFT -> R.string.clock_date_left
            ClockDate.RIGHT -> R.string.clock_date_right
        })) { onChange(style.copy(date = style.date.next())) }
    }
    item {
        SettingRow(R.string.clock_format, stringResource(when (style.format) {
            ClockFormat.SYSTEM -> R.string.clock_format_system
            ClockFormat.H24 -> R.string.clock_format_24
            ClockFormat.H12 -> R.string.clock_format_12
        })) { onChange(style.copy(format = style.format.next())) }
    }
    item {
        SettingRow(R.string.clock_separator, stringResource(when (style.separator) {
            ClockSeparator.COLON -> R.string.clock_separator_colon
            ClockSeparator.SPACE -> R.string.clock_separator_space
            ClockSeparator.DOT -> R.string.clock_separator_dot
        })) { onChange(style.copy(separator = style.separator.next())) }
    }
}

@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes desc: Int?, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    ListItem(
        selected = false,
        enabled = enabled,
        onClick = onClick,
        headlineContent = { Text(stringResource(title)) },
        supportingContent = desc?.let { { Text(stringResource(it)) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

private fun LazyListScope.clockLayoutItems(state: HomeUiState, viewModel: HomeViewModel, onFocus: (ClockLayout) -> Unit) {
    // "Beside the clock" (the default) first, then the rest in declaration order.
    items(listOf(ClockLayout.BESIDE) + (ClockLayout.entries - ClockLayout.BESIDE), key = { it.name }) { layout ->
        val (name, desc) = clockLayoutLabel(layout)
        ListItem(
            selected = false,
            onClick = { viewModel.setClockLayout(layout) },
            modifier = Modifier.onFocusChanged { if (it.isFocused) onFocus(layout) },
            headlineContent = { Text(stringResource(name)) },
            supportingContent = { Text(stringResource(desc), maxLines = 2) },
            trailingContent = { if (state.settings.clockLayout == layout) CheckIcon() },
        )
    }
}

private fun windLabel(unit: WindUnit): Int = when (unit) {
    WindUnit.KMH -> R.string.wind_unit_kmh
    WindUnit.MS -> R.string.wind_unit_ms
    WindUnit.MPH -> R.string.wind_unit_mph
}

private fun temperatureLabel(imperial: Boolean): Int =
    if (imperial) R.string.temp_unit_fahrenheit else R.string.temp_unit_celsius

private fun LazyListScope.temperatureItems(state: HomeUiState, viewModel: HomeViewModel) {
    items(listOf(false, true), key = { it }) { imperial ->
        SettingRow(temperatureLabel(imperial), checked = state.settings.weatherImperial == imperial) { viewModel.setWeatherImperial(imperial) }
    }
}

private fun LazyListScope.windItems(state: HomeUiState, viewModel: HomeViewModel) {
    items(WindUnit.entries, key = { it.name }) { unit ->
        SettingRow(windLabel(unit), checked = state.settings.weatherWindUnit == unit) { viewModel.setWindUnit(unit) }
    }
}

@Composable
private fun CityEditor(initial: String, onSave: (String) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = TextStyle(fontFamily = FuguetiFont, color = Color.White, fontSize = 20.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                onSave(text)
                onDone()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.12f))
                .padding(16.dp),
        )
        Text(stringResource(R.string.weather_city_hint), fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
    }
}

private fun LazyListScope.aboutItems(system: SystemActions, onNavigate: (SettingsRoute) -> Unit) {
    item {
        val context = LocalContext.current
        val version = remember(context) {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.fugueti_rocket), contentDescription = null, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(20.dp)))
            Spacer(Modifier.height(12.dp))
            Text("Fugueti", fontSize = 26.sp, color = Color.White)
            Text(stringResource(R.string.about_version, version), fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
        }
    }
    if (!BuildConfig.PLAY_STORE) item { UpdateSection() }
    fun link(title: String, url: String) {
        if (!system.openUrl(url)) onNavigate(SettingsRoute.Qr(title, url, R.string.about_scan_link))
    }
    item {
        val title = stringResource(R.string.about_github)
        SettingRow(R.string.about_github, "github.com/fugueti/tv") { link(title, GITHUB_URL) }
    }
    item {
        val title = stringResource(R.string.about_developer)
        SettingRow(R.string.about_developer, stringResource(R.string.about_developer_role)) { link(title, DEVELOPER_URL) }
    }
    item {
        // Play build: one QR to the website's donate section (like the phone app), no wallet addresses.
        val title = stringResource(R.string.about_donate)
        SettingRow(R.string.about_donate, chevron = true) {
            onNavigate(
                if (BuildConfig.PLAY_STORE) SettingsRoute.Qr(title, DONATE_URL, R.string.about_donate_web_hint)
                else SettingsRoute.Donate,
            )
        }
    }
}

private const val DONATE_URL = "https://fugueti.app/#donate"

/**
 * Shown while Fugueti is not the default home. Opens the system's own way to
 * choose it; where the TV has none (Google TV), shows the fugueti.app/tv guide as a QR.
 */
@Composable
private fun DefaultHomeRow(onNavigate: (SettingsRoute) -> Unit, onGone: () -> Unit) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(DefaultHome.isDefault(context)) }
    // Back from the dialog or Settings: re-check, the row hides once Fugueti is the default.
    LifecycleResumeEffect(Unit) {
        isDefault = DefaultHome.isDefault(context)
        onPauseOrDispose { }
    }
    val title = stringResource(R.string.default_home_title)
    val showGuide = { onNavigate(SettingsRoute.Qr(title, DefaultHome.GUIDE_URL, R.string.default_home_guide)) }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = DefaultHome.isDefault(context)
    }
    // The row goes away with the focus on it: without this it lands on the home screen behind the panel.
    val shownFirst = remember { !isDefault }
    LaunchedEffect(isDefault) {
        if (isDefault && shownFirst) {
            withFrameNanos { }
            onGone()
        }
    }
    if (isDefault) return
    SettingRow(R.string.default_home_title, stringResource(R.string.default_home_desc)) {
        val role = DefaultHome.roleIntent(context)
        val settings = DefaultHome.settingsIntent(context)
        when {
            // Google TV accepts the role, yet Home still opens its own launcher (its HOME filter
            // outranks ours): skip the dialog, it would only look like it worked.
            DefaultHome.googleTvLauncherEnabled(context) ->
                onNavigate(SettingsRoute.Qr(title, DefaultHome.GUIDE_URL, R.string.default_home_google_tv))
            role != null -> roleRequest.launch(role)
            settings != null -> runCatching { context.startActivity(settings) }.onFailure { showGuide() }
            else -> showGuide()
        }
    }
}

private const val WALLPAPER_CREDIT_URL = "https://fedoraproject.org/wiki/File:I-see-stars.jpg"

/** Confirmation: Cancel first (and focused), so a stray OK does not wipe the setup. */
/** Back up now, then the saved backups (newest first); OK on one asks before restoring it. */
private fun LazyListScope.backupItems(backups: List<SettingsBackup.Entry>, onNavigate: (SettingsRoute) -> Unit, onBackup: () -> Unit) {
    item { SettingRow(R.string.backup_now, stringResource(R.string.backup_now_desc, SettingsBackup.PATH), onClick = onBackup) }
    if (backups.isEmpty()) item {
        Text(stringResource(R.string.backup_none), fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(16.dp))
    }
    items(backups, key = { it.uri.toString() }) { b ->
        ListItem(
            selected = false,
            onClick = { onNavigate(SettingsRoute.BackupRestore(b.uri.toString(), b.name, b.modified, deletable = !b.fromGithub)) },
            headlineContent = { Text(backupDate(b.modified)) },
            supportingContent = {
                Text(if (b.fromGithub) stringResource(R.string.backup_from_github, b.name) else b.name, maxLines = 1)
            },
            trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
        )
    }
}

private fun backupDate(millis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(millis))

private fun LazyListScope.backupRestoreItems(route: SettingsRoute.BackupRestore, onCancel: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    item {
        Text(
            stringResource(R.string.backup_restore_confirm, backupDate(route.modified)),
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
    item { SettingRow(R.string.reset_cancel, onClick = onCancel) }
    item { SettingRow(R.string.backup_restore, onClick = onRestore) }
    // A GitHub build backup belongs to that app: only it can delete the file.
    if (route.deletable) item { SettingRow(R.string.backup_delete, route.name, onClick = onDelete) }
}

private fun LazyListScope.manageItems(onNavigate: (SettingsRoute) -> Unit) {
    item { SettingRow(R.string.settings_backup, stringResource(R.string.settings_backup_desc), chevron = true) { onNavigate(SettingsRoute.Backup) } }
    item { SettingRow(R.string.reset_default, stringResource(R.string.reset_all_desc)) { onNavigate(SettingsRoute.Reset) } }
}

private fun LazyListScope.resetItems(onCancel: () -> Unit, onReset: () -> Unit) {
    item {
        Text(
            stringResource(R.string.reset_all_confirm),
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
    item { SettingRow(R.string.reset_cancel, onClick = onCancel) }
    item { SettingRow(R.string.reset_confirm, onClick = onReset) }
}

private fun LazyListScope.donateItems(onNavigate: (SettingsRoute) -> Unit, onFocus: (Donation) -> Unit) {
    item {
        Text(
            stringResource(R.string.donate_pick),
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
    }
    items(Donations, key = { it.address }) { donation ->
        ListItem(
            selected = false,
            onClick = { onNavigate(SettingsRoute.Qr(donation.title, donation.address, R.string.about_donate_hint)) },
            modifier = Modifier.onFocusChanged { if (it.isFocused) onFocus(donation) },
            headlineContent = { Text(donation.title, maxLines = 2) },
            supportingContent = { Text(shortAddress(donation.address), maxLines = 1) },
            leadingContent = { Box(Modifier.size(14.dp).clip(CircleShape).background(Color(donation.color))) },
            trailingContent = { Icon(painterResource(R.drawable.ic_qr), contentDescription = null) },
        )
    }
}

@Composable
private fun DonationPreview(donation: Donation, modifier: Modifier) {
    val qr = remember(donation.address) { qrBitmap(donation.address) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(qr, contentDescription = donation.address, modifier = Modifier.size(280.dp).clip(RoundedCornerShape(12.dp)))
            Text(donation.title, fontSize = 18.sp, color = Color(donation.color))
            Text(donation.address, fontSize = 14.sp, color = Color.White)
            Text(stringResource(R.string.about_donate_hint), fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

/**
 * Below the version, as in Fugueti Launcher's About: checks on open, then "Download update" →
 * progress → "Install update" (the system installer takes over).
 */
@Composable
private fun UpdateSection() {
    val context = LocalContext.current
    val state by Updates.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Updates.checkNow(context) }
    // Opened from the badge: the button takes focus, so OK downloads and then installs.
    val button = remember { FocusRequester() }
    val actionable = state is UpdateState.Available || state is UpdateState.Downloaded
    LaunchedEffect(state::class) {
        if (actionable) {
            delay(100)
            runCatching { button.requestFocus() }
        }
    }
    val note = Color.White.copy(alpha = 0.7f)
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (val s = state) {
            UpdateState.Idle -> Unit
            UpdateState.Checking -> Text(stringResource(R.string.update_checking), fontSize = 14.sp, color = note)
            UpdateState.UpToDate -> Text(stringResource(R.string.update_up_to_date), fontSize = 14.sp, color = note)
            UpdateState.Failed -> Text(stringResource(R.string.update_failed), fontSize = 14.sp, color = Color(0xFFFF8A80))
            is UpdateState.Available -> Button(onClick = { Updates.download(context) }, modifier = Modifier.focusRequester(button)) {
                Text(stringResource(R.string.update_download, s.update.version))
            }
            is UpdateState.Downloading -> {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxWidth(s.progress.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.update_downloading, (s.progress * 100).toInt()), fontSize = 13.sp, color = note)
            }
            is UpdateState.Downloaded -> Button(onClick = { Updates.install(context) }, modifier = Modifier.focusRequester(button)) {
                Text(stringResource(R.string.update_install, s.update.version))
            }
        }
    }
}

@Composable
private fun QrView(route: SettingsRoute.Qr) {
    val qr = remember(route.text) { qrBitmap(route.text) }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(qr, contentDescription = route.text, modifier = Modifier.size(240.dp).clip(RoundedCornerShape(8.dp)))
        Text(route.text, fontSize = 14.sp, color = Color.White)
        Text(stringResource(route.hint), fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
    }
}

// --- Items ---------------------------------------------------------------------------------------

@Composable
internal fun SettingRow(
    @StringRes title: Int,
    summary: String? = null,
    checked: Boolean = false,
    chevron: Boolean = false,
    enabled: Boolean = true,
    /** Sub-entry (a shortcut under its pill in Top bar). */
    indent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ListItem(
        selected = false,
        enabled = enabled,
        onClick = onClick,
        modifier = if (indent) modifier.padding(start = 24.dp) else modifier,
        headlineContent = { Text(stringResource(title)) },
        supportingContent = summary?.let { { Text(it, maxLines = 2) } },
        trailingContent = {
            when {
                checked -> CheckIcon()
                chevron -> Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
            }
        },
    )
}

@Composable
private fun CheckIcon() {
    // Light teal on the dark panel; the logo's deeper teal on a focused (light) row.
    val onLight = LocalContentColor.current.luminance() < 0.5f
    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = if (onLight) FuguetiTeal else MaterialTheme.colorScheme.primary)
}

private fun shortAddress(address: String): String =
    if (address.length > 34) "${address.take(16)}…${address.takeLast(14)}" else address
