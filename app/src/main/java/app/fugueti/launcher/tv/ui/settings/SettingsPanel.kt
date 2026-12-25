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
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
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
import app.fugueti.launcher.tv.ui.home.topBarItemName
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import app.fugueti.launcher.tv.data.AppNames
import app.fugueti.launcher.tv.data.LeftEdge
import app.fugueti.launcher.tv.data.hexOf
import app.fugueti.launcher.tv.data.AppTransparency
import app.fugueti.launcher.tv.data.RightEdge
import app.fugueti.launcher.tv.data.InstalledApp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.luminance
import app.fugueti.launcher.tv.ui.theme.FuguetiBorder
import app.fugueti.launcher.tv.ui.theme.FuguetiCard
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight
import app.fugueti.launcher.tv.ui.theme.FuguetiTeal
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.data.TopBarPill
import kotlin.math.roundToInt
import app.fugueti.launcher.tv.data.PillTint
import app.fugueti.launcher.tv.data.FeaturedRepository
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.ROW_PERCENTS
import app.fugueti.launcher.tv.data.TEXT_PERCENTS
import app.fugueti.launcher.tv.data.APP_PERCENTS
import app.fugueti.launcher.tv.data.WallpaperColors
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.ChooseEdit
import app.fugueti.launcher.tv.data.FOLDER_PREFIX
import app.fugueti.launcher.tv.ui.components.LocalTileInner
import app.fugueti.launcher.tv.ui.home.FolderContent
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.MutableState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import app.fugueti.launcher.tv.data.ClockLayout
import app.fugueti.launcher.tv.data.ClockWeight
import app.fugueti.launcher.tv.data.ClockSize
import app.fugueti.launcher.tv.data.ClockDate
import app.fugueti.launcher.tv.data.ClockFormat
import app.fugueti.launcher.tv.data.ClockSeparator
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.ui.home.ClockWeather
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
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
    data object ClockPage : SettingsRoute
    data object WeatherPage : SettingsRoute
    data object About : SettingsRoute
    data object Donate : SettingsRoute
    data object Reset : SettingsRoute
    data object ResetTopBar : SettingsRoute
    data object ResetSuggestions : SettingsRoute
    data object ResetApps : SettingsRoute
    data object ResetClock : SettingsRoute
    data object TextPage : SettingsRoute
    data class BackupDelete(val uri: String, val name: String, val modified: Long) : SettingsRoute
    data object Backup : SettingsRoute
    data object Manage : SettingsRoute
    data class BackupRestore(val uri: String, val name: String, val modified: Long, val deletable: Boolean = true) : SettingsRoute
    data object Featured : SettingsRoute
    data object RowsChoose : SettingsRoute
    data object RowsLook : SettingsRoute
    data object TopBar : SettingsRoute
    data object AppsChoose : SettingsRoute
    data object AppsLook : SettingsRoute
    data object AppsExtras : SettingsRoute
    data object TopBarShortcuts : SettingsRoute
    data object TopBarOrder : SettingsRoute
    data object TopBarLook : SettingsRoute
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

/** Clear on the left, where the home screen shows each change; nearly black under the menu's text. */
private val MenuShade = Brush.horizontalGradient(0.25f to Color.Transparent, 0.58f to Color.Black.copy(alpha = 0.92f), 0.7f to Color.Black.copy(alpha = 0.96f))

/** What the keys do, under the title of the pages where it is not just OK. */
private val PageHints = mapOf(
    SettingsRoute.TopBarShortcuts to R.string.topbar_edit_hint, SettingsRoute.TopBarOrder to R.string.topbar_edit_hint,
    SettingsRoute.AppsChoose to R.string.topbar_edit_hint, SettingsRoute.RowsChoose to R.string.topbar_edit_hint, SettingsRoute.RowsLook to R.string.choice_hint, SettingsRoute.Featured to R.string.choice_hint, SettingsRoute.AppsLook to R.string.choice_hint, SettingsRoute.AppsExtras to R.string.choice_hint,
    SettingsRoute.TopBarLook to R.string.choice_hint, SettingsRoute.ClockPage to R.string.choice_hint, SettingsRoute.WeatherPage to R.string.choice_hint,
    SettingsRoute.TextPage to R.string.choice_hint, SettingsRoute.Donate to R.string.donate_pick,
)

/** Settings of the clock and the weather, all under a small copy of them. */
private val ClockRoutes = setOf(SettingsRoute.Weather, SettingsRoute.ClockPage, SettingsRoute.WeatherPage, SettingsRoute.ResetClock)

/** Settings of the top bar, all under a small copy of it. */
private val BarRoutes = setOf(
    SettingsRoute.TopBar, SettingsRoute.TopBarShortcuts, SettingsRoute.TopBarOrder, SettingsRoute.TopBarLook, SettingsRoute.ResetTopBar,
)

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
    // Lives as long as the panel: closing it forgets where the user was.
    val opened = remember { OpenedRows() }
    @Suppress("NAME_SHADOWING")
    val onNavigate: (SettingsRoute) -> Unit = { to ->
        // Going in, a page starts at its top; only coming back returns to the row that was opened.
        opened.forget(to)
        opened.at(route).run { title = pressed }
        onNavigate(to)
    }
    val firstFocus = remember(route) { FocusRequester() }
    val rowHint = remember(route) { mutableStateOf<Int?>(null) }
    var donationPreview by remember { mutableStateOf(Donations.first()) }
    // Solid: the focused tile's color (null = the "#" tile), named in the caption under the grid.
    var colorFocus by remember { mutableStateOf<Int?>(null) }
    val colorChosen = remember { FocusRequester() }
    // Top bar: the entry focused in its editors, lit in the small bar above them.
    var barFocus by remember(route) { mutableStateOf<String?>(null) }
    // Choose apps: its own list while it is open, so a row turned off stays under the focus.
    val appsEdit = remember(route, state.allApps.map { it.packageName }) { mutableStateOf(ChooseEdit.of(state.allApps, state.settings)) }
    val appsFolders = remember(appsEdit) { state.apps.filter { it.isFolder } }
    val rowsEdit = remember(route, state.allRows.map { it.key }.toSet()) { mutableStateOf(ChooseEdit.ofRows(state.allRows, state.settings)) }
    val moved = remember(route) { mutableStateOf<String?>(null) }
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

    fun reset(action: () -> Unit) {
        action()
        Toast.makeText(context, R.string.reset_done, Toast.LENGTH_SHORT).show()
        onBack()
    }

    // In Donate the QR fills the free area: an opaque backdrop keeps the home screen from competing with it.
    // Elsewhere the whole screen is dimmed, darker toward the menu, with no panel edge.
    val backdrop = if (route == SettingsRoute.Donate) Modifier.background(Color.Black) else Modifier.background(Color.Black.copy(alpha = 0.4f)).background(MenuShade)
    Box(Modifier.fillMaxSize().then(backdrop)) {
        // In Donate, the focused item's QR shows large in the free area left of the panel.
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
                .padding(top = 40.dp, start = 24.dp, end = 24.dp)
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } },
        ) {
            Text(text = title(route), style = MaterialTheme.typography.headlineSmall, color = Color.White, modifier = Modifier.padding(start = MenuInset))
            // Whose page it is: the app of an icon, the folder that gets the apps.
            when (route) {
                is SettingsRoute.AppIcon -> state.allApps.firstOrNull { it.packageName == route.packageName }?.label
                is SettingsRoute.FolderApps -> state.apps.firstOrNull { it.folderId == route.id }?.label
                else -> null
            }?.let { MenuNote(it) }
            // The main menu fits whole on the screen.
            val tight = route == SettingsRoute.Main
            Spacer(Modifier.height(if (tight) 8.dp else 16.dp))
            if (route in BarRoutes) {
                BarPreview(state, barFocus)
            }
            if (route in ClockRoutes) ClockPreview(state)
            // Outside the list: it stays while the list scrolls.
            PageHints[route]?.let { MenuNote(stringResource(rowHint.value ?: it), Modifier.padding(bottom = 12.dp)) }
            key(route) {
                if (route is SettingsRoute.AppIcon) AppIconPicker(route.packageName, state, viewModel, firstFocus, onPickIconImage, onBack)
                else CompositionLocalProvider(LocalOpenedRow provides remember { opened.at(route) }, LocalRowHint provides rowHint) { LazyColumn(
                    state = remember { opened.list(route) },
                    modifier = Modifier.fillMaxSize().focusRequester(firstFocus),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(if (tight) 0.dp else 4.dp),
                ) {
                    when (route) {
                        is SettingsRoute.AppIcon -> Unit
                        SettingsRoute.Main -> mainItems(onNavigate) { firstFocus.tryFocus() }
                        SettingsRoute.Apps -> appsItems(state, viewModel, onNavigate)
                        SettingsRoute.AppsChoose -> appsChooseItems(appsEdit, moved, appsFolders, opened.list(route), state, viewModel)
                        SettingsRoute.AppsLook -> appsLookItems(state, viewModel)
                        SettingsRoute.AppsExtras -> appsExtrasItems(state, viewModel)
                        is SettingsRoute.FolderApps -> folderAppsItems(route.id, state, viewModel)
                        SettingsRoute.Wallpaper -> wallpaperItems(state, viewModel, system, plugins, onNavigate, onPickWallpaper)
                        SettingsRoute.Colors -> colorItems(state, viewModel, colorChosen, colorFocus, { colorFocus = it }, onNavigate)
                        SettingsRoute.Hex -> item { HexEditor(state.settings.wallpaperColor, viewModel::setWallpaperColor, onBack) }
                        SettingsRoute.Rows -> rowsItems(state, viewModel, onNavigate, onRequestChannels)
                        SettingsRoute.Featured -> featuredItems(state, viewModel)
                        SettingsRoute.RowsChoose -> rowsChooseItems(rowsEdit, moved, opened.list(route), state, viewModel, onRequestChannels)
                        SettingsRoute.RowsLook -> rowsLookItems(state, viewModel)
                        SettingsRoute.TextPage -> textItems(state, viewModel)
                        SettingsRoute.TopBar -> topBarItems(state, viewModel, onNavigate)
                        SettingsRoute.TopBarShortcuts -> item { ShortcutsEditor(state, viewModel::setTopBar) { barFocus = it } }
                        SettingsRoute.TopBarOrder -> item { PillsEditor(state, viewModel::setTopBar) { barFocus = it } }
                        SettingsRoute.TopBarLook -> topBarLookItems(state, viewModel)
                        SettingsRoute.Weather -> clockWeatherItems(state, onNavigate)
                        SettingsRoute.ClockPage -> clockItems(state, viewModel)
                        SettingsRoute.WeatherPage -> weatherItems(state, viewModel, onNavigate)
                        SettingsRoute.City -> item { CityEditor(state.settings.weatherCity, viewModel::setWeatherCity, onBack) }
                        SettingsRoute.About -> aboutItems(system, onNavigate)
                        SettingsRoute.Manage -> manageItems(onNavigate)
                        SettingsRoute.Reset -> confirmItems({ stringResource(R.string.reset_all_confirm) }, R.string.reset_confirm, onBack) { reset(viewModel::resetAll) }
                        SettingsRoute.ResetTopBar -> confirmItems({ stringResource(R.string.topbar_reset_desc) }, R.string.topbar_reset, onBack) { reset(viewModel::resetTopBar) }
                        SettingsRoute.ResetClock -> confirmItems({ stringResource(R.string.clock_reset_desc) }, R.string.clock_reset, onBack) { reset(viewModel::resetClock) }
                        SettingsRoute.ResetApps -> confirmItems({ stringResource(R.string.apps_reset_desc) }, R.string.apps_reset, onBack) { reset(viewModel::resetApps) }
                        SettingsRoute.ResetSuggestions -> confirmItems({ stringResource(R.string.suggestions_reset_desc) }, R.string.suggestions_reset, onBack) { reset(viewModel::resetSuggestions) }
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
                        }, onDelete = { onNavigate(SettingsRoute.BackupDelete(route.uri, route.name, route.modified)) })
                        is SettingsRoute.BackupDelete -> confirmItems({ backupDate(route.modified) + "\n" + route.name }, R.string.backup_delete, onBack) {
                            scope.launch {
                                val ok = SettingsBackup.delete(context, Uri.parse(route.uri))
                                Toast.makeText(context, if (ok) R.string.backup_deleted else R.string.backup_delete_failed, Toast.LENGTH_SHORT).show()
                                // Its own page goes too: past it, to the list.
                                onBack()
                                if (ok) onBack()
                            }
                        }
                        SettingsRoute.Donate -> donateItems(onNavigate) { donationPreview = it }
                        is SettingsRoute.Qr -> item { QrView(route) }
                    } }
                }
            }
        }
    }
    LaunchedEffect(route) {
        val back = opened.at(route)
        if (back.title != null || back.focused) {
            // The row takes the focus itself once it is laid out; if it is gone, the first one does.
            repeat(3) { withFrameNanos { } }
            if (back.focused) { back.focused = false; return@LaunchedEffect }
        }
        if (route == SettingsRoute.Colors) {
            repeat(2) { withFrameNanos { } }
            if (runCatching { colorChosen.requestFocus() }.isSuccess) return@LaunchedEffect
        }
        runCatching { firstFocus.requestFocus() }
    }
    // Allowing the suggestions removes the row that asked, and the focus with it: the next key would
    // go to the home screen behind the menu.
    val asked = remember { mutableStateOf(state.channelsPermission) }
    LaunchedEffect(state.channelsPermission) {
        if (asked.value == state.channelsPermission) return@LaunchedEffect
        asked.value = state.channelsPermission
        repeat(2) { withFrameNanos { } }
        runCatching { firstFocus.requestFocus() }
    }
}

@Composable
private fun title(route: SettingsRoute): String = when (route) {
    is SettingsRoute.AppIcon -> stringResource(R.string.menu_change_icon)
    SettingsRoute.Main -> stringResource(R.string.app_name)
    SettingsRoute.Apps -> stringResource(R.string.settings_apps)
    SettingsRoute.AppsChoose -> stringResource(R.string.apps_choose)
    SettingsRoute.AppsLook -> stringResource(R.string.topbar_look)
    SettingsRoute.AppsExtras -> stringResource(R.string.apps_extras)
    is SettingsRoute.FolderApps -> stringResource(R.string.folder_add_apps)
    SettingsRoute.Wallpaper -> stringResource(R.string.settings_wallpaper)
    SettingsRoute.Colors -> stringResource(R.string.wallpaper_solid)
    SettingsRoute.Hex -> stringResource(R.string.wallpaper_hex)
    SettingsRoute.Rows -> stringResource(R.string.settings_rows)
    SettingsRoute.Weather -> stringResource(R.string.settings_weather)
    SettingsRoute.City -> stringResource(R.string.weather_city)
    SettingsRoute.ClockPage -> stringResource(R.string.clock_title)
    SettingsRoute.WeatherPage -> stringResource(R.string.weather_title)
    SettingsRoute.About -> stringResource(R.string.settings_about)
    SettingsRoute.Reset -> stringResource(R.string.reset_default)
    SettingsRoute.ResetTopBar -> stringResource(R.string.topbar_reset)
    SettingsRoute.ResetSuggestions -> stringResource(R.string.suggestions_reset)
    SettingsRoute.ResetApps -> stringResource(R.string.apps_reset)
    SettingsRoute.ResetClock -> stringResource(R.string.clock_reset)
    is SettingsRoute.BackupDelete -> stringResource(R.string.backup_delete)
    SettingsRoute.Backup -> stringResource(R.string.settings_backup)
    SettingsRoute.Manage -> stringResource(R.string.settings_manage)
    is SettingsRoute.BackupRestore -> stringResource(R.string.backup_restore)
    SettingsRoute.Featured -> stringResource(R.string.featured_title)
    SettingsRoute.RowsChoose -> stringResource(R.string.rows_choose)
    SettingsRoute.RowsLook -> stringResource(R.string.topbar_look)
    SettingsRoute.TextPage -> stringResource(R.string.settings_text)
    SettingsRoute.TopBar -> stringResource(R.string.settings_top_bar)
    SettingsRoute.TopBarLook -> stringResource(R.string.topbar_look)
    SettingsRoute.TopBarShortcuts -> stringResource(R.string.topbar_shortcuts)
    SettingsRoute.TopBarOrder -> stringResource(R.string.topbar_order)
    SettingsRoute.Donate -> stringResource(R.string.about_donate)
    is SettingsRoute.Qr -> route.title
}

// A row that opens a page says what the page has; the values are on the page itself.

// --- Screens -----------------------------------------------------------------------------------------

private fun LazyListScope.mainItems(onNavigate: (SettingsRoute) -> Unit, onDefaultHomeGone: () -> Unit) {
    item { DefaultHomeRow(onNavigate, onDefaultHomeGone) }
    item { SettingRow(R.string.settings_top_bar, stringResource(R.string.settings_top_bar_desc), chevron = true) { onNavigate(SettingsRoute.TopBar) } }
    item { SettingRow(R.string.settings_weather, stringResource(R.string.settings_weather_desc), chevron = true) { onNavigate(SettingsRoute.Weather) } }
    item { SettingRow(R.string.settings_apps, stringResource(R.string.settings_apps_desc), chevron = true) { onNavigate(SettingsRoute.Apps) } }
    item { SettingRow(R.string.settings_rows, stringResource(R.string.settings_rows_desc), chevron = true) { onNavigate(SettingsRoute.Rows) } }
    item { SettingRow(R.string.settings_text, stringResource(R.string.settings_text_desc), chevron = true) { onNavigate(SettingsRoute.TextPage) } }
    item { SettingRow(R.string.settings_wallpaper, stringResource(R.string.settings_wallpaper_desc), chevron = true) { onNavigate(SettingsRoute.Wallpaper) } }
    item { SettingRow(R.string.settings_manage, stringResource(R.string.settings_manage_desc), chevron = true) { onNavigate(SettingsRoute.Manage) } }
    item {
        // "Version 0.0.4", or "Update available" when the updater found one (same as the badge).
        val context = LocalContext.current
        val update by Updates.available.collectAsStateWithLifecycle()
        val desc = if (update != null) stringResource(R.string.update_available)
        else stringResource(R.string.about_version, Updates.currentVersion(context))
        SettingRow(R.string.settings_about, desc, chevron = true) { onNavigate(SettingsRoute.About) }
    }
}

/** Top bar: its shortcuts, the order of its pills and its look. */
private fun LazyListScope.topBarItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val layout = state.settings.topBar
    item {
        val names = layout.shownShortcuts.map { stringResource(topBarItemName(it)) }.joinToString(" · ")
        SettingRow(R.string.topbar_shortcuts, names, chevron = true) { onNavigate(SettingsRoute.TopBarShortcuts) }
    }
    item {
        val names = layout.pills.filter { it != TopBarPill.OPEN_TITLE && (it == TopBarPill.SHORTCUTS || layout.isShown(it.items.single())) }
            .map { stringResource(if (it == TopBarPill.SHORTCUTS) R.string.topbar_shortcuts else topBarItemName(it.items.single())) }
        SettingRow(R.string.topbar_order, names.joinToString(" · "), chevron = true) { onNavigate(SettingsRoute.TopBarOrder) }
    }
    item {
        SettingRow(R.string.topbar_look, stringResource(R.string.topbar_look_desc), chevron = true) { onNavigate(SettingsRoute.TopBarLook) }
    }
    item {
        SettingRow(R.string.topbar_reset, stringResource(R.string.topbar_reset_desc), chevron = true, enabled = !state.settings.hasDefaultTopBar) { onNavigate(SettingsRoute.ResetTopBar) }
    }
}

/** Pill size, opacity and color: ◀ ▶ changes them; the bar above updates live. */
private fun LazyListScope.topBarLookItems(state: HomeUiState, viewModel: HomeViewModel) {
    val layout = state.settings.topBar
    item {
        ChoiceRow(R.string.clock_size, TopBarLayout.SIZES.indices.toList(), layout.size, { stringResource(barSizeLabel(it)) }) { viewModel.setTopBar(layout.copy(size = it)) }
    }
    item {
        ChoiceRow(R.string.topbar_opacity, TopBarLayout.OPACITIES.indices.toList(), layout.opacity, { barOpacityLabel(it) }) { viewModel.setTopBar(layout.copy(opacity = it)) }
    }
    item { ChoiceRow(R.string.topbar_color, PillTint.entries, layout.tint, { stringResource(pillTintName(it)) }) { viewModel.setTopBar(layout.copy(tint = it)) } }
}

private fun barSizeLabel(size: Int): Int = when (size) {
    0 -> R.string.clock_size_small
    1 -> R.string.clock_size_medium
    else -> R.string.clock_size_large
}

@Composable
private fun barOpacityLabel(index: Int): String = stringResource(R.string.topbar_percent, (TopBarLayout.OPACITIES[index.coerceIn(TopBarLayout.OPACITIES.indices)] * 100).roundToInt())

private fun pillTintName(tint: PillTint): Int = when (tint) {
    PillTint.FROST -> R.string.color_frost
    PillTint.BLACK -> R.string.color_black
    PillTint.WHITE -> R.string.color_white
    PillTint.OCEAN -> R.string.color_ocean
    PillTint.PLUM -> R.string.color_plum
    PillTint.PINE -> R.string.color_pine
    PillTint.WINE -> R.string.color_wine
}

/** Apps: which ones show, how they look, and what else the grid does. */
private fun LazyListScope.appsItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val s = state.settings
    // Like "Show suggestions": everything below the switch is disabled while the apps are off.
    val on = s.appsShown
    item { SwitchRow(R.string.apps_show, R.string.apps_show_desc, on) { viewModel.setAppsShown(!on) } }
    item {
        val shown = state.allApps.count { s.isVisible(it) }
        val status = pluralStringResource(R.plurals.sources_status, state.allApps.size, shown, state.allApps.size)
        SettingRow(R.string.apps_choose, status, chevron = true, enabled = on) { onNavigate(SettingsRoute.AppsChoose) }
    }
    item {
        SettingRow(R.string.topbar_look, stringResource(R.string.apps_look_desc), chevron = true, enabled = on) { onNavigate(SettingsRoute.AppsLook) }
    }
    item {
        SettingRow(R.string.apps_extras, stringResource(R.string.apps_extras_desc), chevron = true, enabled = on) { onNavigate(SettingsRoute.AppsExtras) }
    }
    item { SettingRow(R.string.apps_reset, stringResource(R.string.apps_reset_desc), chevron = true, enabled = !s.hasDefaultApps) { onNavigate(SettingsRoute.ResetApps) } }
}

private fun appStyleLabel(style: AppStyle): Int = when (style) {
    AppStyle.BANNER -> R.string.app_style_banner
    AppStyle.ROUND -> R.string.app_style_round
    AppStyle.SQUARE -> R.string.app_style_square
}

@Composable
private fun TransparencyRow(@StringRes label: Int, value: AppTransparency, onPick: (AppTransparency) -> Unit) =
    ChoiceRow(label, AppTransparency.entries, value, {
        if (it.alpha == 1f) stringResource(R.string.state_off) else stringResource(R.string.topbar_percent, 100 - (it.alpha * 100).roundToInt())
    }, onPick = onPick)

private fun LazyListScope.appsLookItems(state: HomeUiState, viewModel: HomeViewModel) {
    val s = state.settings
    item { ChoiceRow(R.string.app_style, AppStyle.entries, s.appStyle, { stringResource(appStyleLabel(it)) }, onPick = viewModel::setAppStyle) }
    item { PercentRow(R.string.app_size, s.appScale, APP_PERCENTS, onChange = viewModel::setAppScale) }
    item { SwitchRow(R.string.apps_one_line, R.string.apps_one_line_desc, s.appsOneLine) { viewModel.setAppsOneLine(!s.appsOneLine) } }
    item { PercentRow(R.string.row_spacing, s.appRowSpacing, ROW_PERCENTS, onChange = viewModel::setAppRowSpacing) }
    item {
        ChoiceRow(R.string.app_names, AppNames.entries, s.appNames, {
            stringResource(when (it) {
                AppNames.FOCUS -> R.string.app_names_focus
                AppNames.ALWAYS -> R.string.app_names_always
                AppNames.NEVER -> R.string.app_names_never
            })
        }, onPick = viewModel::setAppNames)
    }
    item { TransparencyRow(R.string.app_transparency, s.appTransparency, viewModel::setAppTransparency) }
    item {
        val context = LocalContext.current
        val packs by androidx.compose.runtime.produceState(emptyList<app.fugueti.launcher.tv.system.IconPacks.Pack>()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.fugueti.launcher.tv.system.IconPacks.installed(context) }
        }
        // None, then each installed pack; a pack no longer installed counts as none.
        ChoiceRow(
            R.string.icon_pack, listOf(null) + packs.map { it.packageName }, s.iconPack.takeIf { p -> packs.any { it.packageName == p } },
            { p -> packs.firstOrNull { it.packageName == p }?.label ?: stringResource(R.string.icon_pack_none) },
            enabled = packs.isNotEmpty(), onPick = viewModel::setIconPack,
        )
    }
}

private fun addTileLabel(tile: AddTile): Int = when (tile) {
    AddTile.SHOWN -> R.string.add_tile_shown
    AddTile.ON_RIGHT -> R.string.add_tile_on_right
    AddTile.HIDDEN -> R.string.add_tile_hidden
}

private fun LazyListScope.appsExtrasItems(state: HomeUiState, viewModel: HomeViewModel) {
    val s = state.settings
    item {
        ChoiceRow(R.string.add_tile, AddTile.entries, s.addTile, {
            stringResource(addTileLabel(it))
        }, desc = { R.string.add_tile_desc }, onPick = viewModel::setAddTile)
    }
    item { SwitchRow(R.string.input_tiles, R.string.input_tiles_desc, s.inputTiles) { viewModel.setInputTiles(!s.inputTiles) } }
    item {
        ChoiceRow(R.string.left_edge, LeftEdge.entries, s.leftEdge, {
            stringResource(when (it) {
                LeftEdge.MENU -> R.string.quick_menu
                LeftEdge.NOTHING -> R.string.state_off
                LeftEdge.SCREENSAVER -> R.string.home_screensaver
                LeftEdge.SLEEP -> R.string.home_sleep
                LeftEdge.INPUTS -> R.string.home_inputs
                LeftEdge.SETTINGS -> R.string.home_settings
            })
        }, onPick = viewModel::setLeftEdge)
    }
    item {
        ChoiceRow(R.string.right_edge, RightEdge.entries, s.rightEdge, {
            stringResource(when (it) {
                RightEdge.NOTHING -> R.string.state_off
                RightEdge.LOOP -> R.string.right_edge_loop
                RightEdge.FIRST_SUGGESTION -> R.string.right_edge_suggestion
            })
        }, onPick = viewModel::setRightEdge)
    }
}

/** Every app: the home screen's in its order (a folder's under it), then the hidden ones. OK shows or hides, ◀ ▶ moves. */
private fun LazyListScope.appsChooseItems(
    edit: MutableState<ChooseEdit>,
    moved: MutableState<String?>,
    folders: List<InstalledApp>,
    list: LazyListState,
    state: HomeUiState,
    viewModel: HomeViewModel,
) {
    val now = edit.value
    val apps = state.allApps.associateBy { it.packageName }
    val rows = now.grid.flatMap { listOf(it) + now.folders[it].orEmpty() }
    fun move(key: String, delta: Int) {
        val next = edit.value.moved(key, delta, free = apps[key]?.let { app -> state.settings.isVisible(app) && state.settings.folders.none { key in it.apps } } == true)
        if (next === edit.value) return
        list.keepFor(next.grid.flatMap { listOf(it) + next.folders[it].orEmpty() }.indexOf(key))
        moved.value = key
        edit.value = next
        val folder = next.folderOf(key)
        if (folder != null) viewModel.setFolderOrder(folder.removePrefix(FOLDER_PREFIX), next.folders.getValue(folder)) else viewModel.setAppOrder(next.grid)
    }
    val row: @Composable LazyItemScope.(String) -> Unit = { key ->
        val app = apps[key] ?: folders.firstOrNull { it.packageName == key }
        if (app != null) AppChooseRow(
            app = app,
            visible = app.isFolder || state.settings.isVisible(app),
            inFolder = now.folderOf(key) != null,
            index = rows.indexOf(key).takeIf { it >= 0 && moved.value == key },
            onSettled = { moved.value = null },
            onToggle = { if (!app.isFolder) viewModel.setVisible(app, !state.settings.isVisible(app)) },
            onMove = { move(key, it) },
        )
    }
    items(rows, key = { it }) { row(it) }
    if (now.hidden.isNotEmpty()) item(key = "hidden-title") { HiddenTitle() }
    items(now.hidden, key = { it }) { row(it) }
}

@Composable
internal fun HiddenTitle() =
    MenuNote(stringResource(R.string.settings_apps_hidden), Modifier.padding(top = 12.dp, bottom = 4.dp))

/**
 * Before a row moves to [index]: the list stays where it is (it would follow its first row when that is
 * the one moving), unless the row lands off screen: it takes the focus back itself, so it has to be drawn.
 */
private fun LazyListState.keepFor(index: Int) {
    val seen = layoutInfo.visibleItemsInfo
    if (seen.isNotEmpty() && index in seen.first().index..seen.last().index) requestScrollToItem(firstVisibleItemIndex, firstVisibleItemScrollOffset)
    else requestScrollToItem((index - 2).coerceAtLeast(0))
}

@Composable
private fun AppChooseRow(app: InstalledApp, visible: Boolean, inFolder: Boolean, index: Int?, onSettled: () -> Unit, onToggle: () -> Unit, onMove: (Int) -> Unit) {
    ChooseRow(app.label, visible, index, onSettled, onToggle, onMove, Modifier.padding(start = if (inFolder) 24.dp else 0.dp), canHide = !app.isFolder) {
        AppThumb(app, Modifier.graphicsLayer { alpha = if (visible) 1f else 0.5f })
    }
}

/** An app (or a folder) in small, before its name in a list. */
@Composable
private fun AppThumb(app: InstalledApp, modifier: Modifier = Modifier) {
    val image = if (app.isFolder) null else rememberAppImage(app)
    Box(modifier.width(50.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))) {
        if (app.isFolder) CompositionLocalProvider(LocalTileInner provides 0.4f) { FolderContent(app, round = false, square = false, columns = 16) }
        image?.let {
            Image(it.bitmap, contentDescription = null, contentScale = if (it.isBanner) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

/** OK shows or hides, ◀ ▶ moves. [index]: its place in the list when it is the one being moved, which keeps the focus and stays on screen. */
@Composable
private fun ChooseRow(
    label: String,
    visible: Boolean,
    index: Int?,
    onSettled: () -> Unit,
    onToggle: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier = Modifier,
    canHide: Boolean = true,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val view = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(index) {
        if (index == null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focus.requestFocus() }
        // Done with the move, or the row would take the focus again each time it scrolls back in.
        scope.launch { view.bringIntoView() }
        onSettled()
    }
    MenuRow(
        dense = true,
        enabled = enabled,
        onClick = onToggle,
        modifier = modifier.bringIntoViewRequester(view).focusRequester(focus).onPreviewKeyEvent { e ->
            val step = when (e.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onPreviewKeyEvent false
            }
            if (enabled && e.type == KeyEventType.KeyDown) onMove(step)
            true
        },
        headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.graphicsLayer { alpha = if (visible) 1f else 0.6f }) },
        leadingContent = icon?.let { { it() } },
        trailingContent = { if (canHide) Switch(checked = visible, onCheckedChange = null) },
    )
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
        MenuRow(
            dense = true,
            // The last app stays: an empty folder would leave the grid (Remove folder does that).
            enabled = !(checked && inside.size == 1),
            onClick = { if (checked) viewModel.removeFromFolder(app.packageName) else viewModel.addToFolder(app.packageName, id) },
            headlineContent = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { AppThumb(app) },
            trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        )
    }
}

private fun LazyListScope.rowsItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit, onRequestChannels: () -> Unit) {
    // Like "Show weather": everything below the switch is disabled while rows are off.
    val on = state.settings.rowsEnabled
    item { SwitchRow(R.string.rows_show, R.string.settings_rows_desc, on) { viewModel.setRowsEnabled(!on) } }
    item {
        val status = if (!state.channelsPermission) {
            stringResource(R.string.rows_permission_title)
        } else if (!state.settings.rowsShown) {
            stringResource(R.string.state_off)
        } else {
            val total = state.allRows.size
            pluralStringResource(R.plurals.sources_status, total, state.allRows.count { state.settings.isRowVisible(it) }, total)
        }
        SettingRow(R.string.rows_choose, status, chevron = true, enabled = on) { onNavigate(SettingsRoute.RowsChoose) }
    }
    item {
        val s = state.settings
        SettingRow(R.string.topbar_look, stringResource(R.string.rows_look_desc), chevron = true, enabled = on && s.rowsShown) { onNavigate(SettingsRoute.RowsLook) }
    }
    item {
        // A wallpaper plugin brings its own titles: the spotlight is off while it is on (the setting is kept).
        val status = if (state.settings.wallpaperBase == WallpaperBase.PLUGIN) stringResource(R.string.featured_off_plugin)
        else stringResource(R.string.featured_desc)
        SettingRow(R.string.featured_title, status, chevron = true, enabled = on) { onNavigate(SettingsRoute.Featured) }
    }
    item { SettingRow(R.string.suggestions_reset, stringResource(R.string.suggestions_reset_desc), chevron = true, enabled = !state.settings.hasDefaultSuggestions) { onNavigate(SettingsRoute.ResetSuggestions) } }
}

/** What the apps and the suggestions share on the home screen: names, titles and how the focus stands out. */
private fun LazyListScope.textItems(state: HomeUiState, viewModel: HomeViewModel) {
    item { PercentRow(R.string.text_size, state.settings.textScale, TEXT_PERCENTS, onChange = viewModel::setTextScale) }
    item { SwitchRow(R.string.row_titles, R.string.row_titles_desc, state.settings.rowTitles) { viewModel.setRowTitles(!state.settings.rowTitles) } }
    item { SwitchRow(R.string.dim_unfocused, R.string.dim_unfocused_desc, state.settings.dimUnfocused) { viewModel.setDimUnfocused(!state.settings.dimUnfocused) } }
}

/** Where the rows sit on the home screen, and how their cards look. */
private fun LazyListScope.rowsLookItems(state: HomeUiState, viewModel: HomeViewModel) {
    item {
        ChoiceRow(R.string.rows_position, listOf(true, false), state.settings.suggestionsFirst, { stringResource(if (it) R.string.rows_above_apps else R.string.rows_below_apps) }, onPick = viewModel::setSuggestionsFirst)
    }
    item { PercentRow(R.string.card_size, state.settings.cardSize, ROW_PERCENTS, onChange = viewModel::setCardSize) }
    item { PercentRow(R.string.poster_size, state.settings.posterSize, ROW_PERCENTS, onChange = viewModel::setPosterSize) }
    item { PercentRow(R.string.row_spacing, state.settings.rowSpacing, ROW_PERCENTS, onChange = viewModel::setRowSpacing) }
    // Same name, place and order of choices as the apps' own.
    item {
        ChoiceRow(R.string.app_names, listOf(true, false), state.settings.cardTitles, { stringResource(if (it) R.string.app_names_focus else R.string.app_names_never) }, onPick = viewModel::setCardTitles)
    }
    item { TransparencyRow(R.string.card_transparency, state.settings.cardTransparency, viewModel::setCardTransparency) }
}

/** Every row the apps publish: the home screen's in its order, then the hidden ones. All shown until the user turns one off. */
private fun LazyListScope.rowsChooseItems(
    edit: MutableState<ChooseEdit>,
    moved: MutableState<String?>,
    list: LazyListState,
    state: HomeUiState,
    viewModel: HomeViewModel,
    onRequestChannels: () -> Unit,
) {
    val on = state.settings.rowsShown
    item { SwitchRow(R.string.rows_visible, R.string.rows_visible_desc, on) { viewModel.setRowsShown(!on) } }
    if (!state.channelsPermission) {
        item { SettingRow(R.string.rows_permission_title, stringResource(R.string.rows_permission_desc), onClick = onRequestChannels) }
        return
    }
    // Fugueti adds no ads, but the apps' own rows may carry them (Sony Select, TCL Selected…).
    item { MenuNote(stringResource(if (state.allRows.isEmpty()) R.string.settings_rows_empty else R.string.sources_ads_note), Modifier.padding(vertical = 8.dp)) }
    val above = 2
    val rows = state.allRows.associateBy { it.key }
    val now = edit.value
    val row: @Composable LazyItemScope.(String) -> Unit = { key ->
        rows[key]?.let { r ->
            val visible = state.settings.isRowVisible(r)
            ChooseRow(
                label = r.title,
                visible = visible,
                enabled = on,
                index = now.grid.indexOf(key).takeIf { it >= 0 && moved.value == key },
                onSettled = { moved.value = null },
                onToggle = { viewModel.setRowVisible(r, !visible) },
                onMove = { delta ->
                    val next = edit.value.moved(key, delta, free = visible)
                    if (next !== edit.value) {
                        list.keepFor(above + next.grid.indexOf(key))
                        moved.value = key
                        edit.value = next
                        viewModel.setRowOrder(next.grid)
                    }
                },
            )
        }
    }
    items(now.grid, key = { it }) { row(it) }
    if (now.hidden.isNotEmpty()) item(key = "hidden-title") { HiddenTitle() }
    items(now.hidden, key = { it }) { row(it) }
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
        ChoiceRow(R.string.featured_count, FeaturedRepository.COUNTS, state.settings.featuredCount, { pluralStringResource(R.plurals.featured_count_value, it, it) }, enabled = on, onPick = viewModel::setFeaturedCount)
    }
    item {
        val right = state.settings.featuredRight
        ChoiceRow(R.string.featured_side, listOf(false, true), right, { stringResource(if (it) R.string.side_right else R.string.side_left) }, enabled = on, onPick = viewModel::setFeaturedRight)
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
        SettingRow(R.string.wallpaper_live, stringResource(R.string.wallpaper_live_desc), checked = s.wallpaperBase == WallpaperBase.LIVE) {
            viewModel.setWallpaperBase(WallpaperBase.LIVE)
        }
    }
    item {
        SettingRow(R.string.wallpaper_picture, stringResource(R.string.wallpaper_picture_desc), checked = s.wallpaperBase == WallpaperBase.PICTURE) {
            viewModel.setWallpaperBase(WallpaperBase.PICTURE)
        }
    }
    // Projectivy wallpaper plugins (Sofadrop...), one row each; the check is on the one in use
    // (the saved choice, or the first plugin for a setting saved before there was a choice).
    val active = if (s.wallpaperBase != WallpaperBase.PLUGIN) null
    else if (s.wallpaperPlugin == null) providers.firstOrNull()
    else providers.firstOrNull { it.component.flattenToString() == s.wallpaperPlugin }
    items(providers, key = { it.component.flattenToString() }) { provider ->
        MenuRow(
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
        MenuRow(
            onClick = {
                if (!system.openUrl(WALLPAPER_CREDIT_URL)) onNavigate(SettingsRoute.Qr(title, WALLPAPER_CREDIT_URL, R.string.about_scan_link))
            },
            headlineContent = {
                Text(stringResource(R.string.wallpaper_credit), fontSize = 14.sp, modifier = Modifier.graphicsLayer { alpha = 0.7f })
            },
        )
    }
}

private fun LazyListScope.colorItems(
    state: HomeUiState,
    viewModel: HomeViewModel,
    chosen: FocusRequester,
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
                    // Where the page opens: the color in use, or "#" for one that is not in the grid.
                    val opensHere = selected || color == null && current != null && WallpaperColors.none { it.argb == current }
                    Surface(
                        onClick = { if (color != null) viewModel.setWallpaperColor(color.argb) else onNavigate(SettingsRoute.Hex) },
                        modifier = Modifier.weight(1f).aspectRatio(1f).then(if (opensHere) Modifier.focusRequester(chosen) else Modifier).onFocusChanged { if (it.isFocused) onFocus(color?.argb) },
                        shape = ClickableSurfaceDefaults.shape(MenuShape),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = color?.let { Color(it.argb) } ?: FuguetiCard,
                            focusedContainerColor = color?.let { Color(it.argb) } ?: FuguetiBorder,
                        ),
                        border = ClickableSurfaceDefaults.border(
                            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = if (selected) 0.9f else 0.18f))),
                            focusedBorder = Border(BorderStroke(3.dp, Color.White)),
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = MenuTileScale),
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
        MenuNote(
            when {
                shown == null -> stringResource(R.string.wallpaper_hex)
                name != null -> "$name · ${hexOf(shown)}"
                else -> hexOf(shown)
            },
            Modifier.padding(top = 8.dp),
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
    val color = if (valid) Color(0xFF000000.toInt() or text.toInt(16)) else Color.Black
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.menuField(),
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
            containerColor = FuguetiCard,
            contentColor = Color.White,
            focusedContainerColor = FuguetiLight,
            focusedContentColor = FuguetiInk,
            disabledContainerColor = Color(0xFF161616),
            disabledContentColor = Color.White.copy(alpha = 0.3f),
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(label, fontSize = 18.sp) }
    }
}

/** The two halves, each with a summary of what is chosen. */
private fun LazyListScope.clockWeatherItems(state: HomeUiState, onNavigate: (SettingsRoute) -> Unit) {
    val s = state.settings
    item {
        SettingRow(R.string.clock_title, stringResource(R.string.clock_desc), chevron = true) { onNavigate(SettingsRoute.ClockPage) }
    }
    item {
        SettingRow(R.string.weather_title, stringResource(R.string.weather_desc), chevron = true) { onNavigate(SettingsRoute.WeatherPage) }
    }
    item { SettingRow(R.string.clock_reset, stringResource(R.string.clock_reset_desc), chevron = true, enabled = !s.hasDefaultClock) { onNavigate(SettingsRoute.ResetClock) } }
}

private fun LazyListScope.weatherItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val s = state.settings
    // Everything below "Show weather" is disabled while it is off.
    val on = s.weatherEnabled
    item { SwitchRow(R.string.weather_show, null, s.weatherEnabled) { viewModel.setWeatherEnabled(!s.weatherEnabled) } }
    item {
        // From the least to the most shown.
        val layouts = listOf(ClockLayout.BESIDE, ClockLayout.MINIMAL, ClockLayout.LINE, ClockLayout.BLOCK)
        ChoiceRow(R.string.clock_layout, layouts, s.clockLayout, { stringResource(clockLayoutLabel(it).first) }, enabled = on, desc = { clockLayoutLabel(it).second }, onPick = viewModel::setClockLayout)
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
        ChoiceRow(R.string.weather_temp_unit, listOf(false, true), s.weatherImperial, { stringResource(temperatureLabel(it)) }, enabled = on, onPick = viewModel::setWeatherImperial)
    }
    // The only layout with the wind.
    if (s.clockLayout == ClockLayout.BLOCK) item {
        ChoiceRow(R.string.weather_wind_unit, WindUnit.entries, s.weatherWindUnit, { stringResource(windLabel(it)) }, enabled = on, onPick = viewModel::setWindUnit)
    }
    item {
        MenuNote(stringResource(R.string.weather_attribution), Modifier.padding(vertical = 12.dp))
    }
}

private fun clockLayoutLabel(layout: ClockLayout): Pair<Int, Int> = when (layout) {
    ClockLayout.LINE -> R.string.clock_layout_line to R.string.clock_layout_line_desc
    ClockLayout.BESIDE -> R.string.clock_layout_beside to R.string.clock_layout_beside_desc
    ClockLayout.BLOCK -> R.string.clock_layout_block to R.string.clock_layout_block_desc
    ClockLayout.MINIMAL -> R.string.clock_layout_minimal to R.string.clock_layout_minimal_desc
}

/** The clock and weather in small, on the side they have on the home screen: the panel covers the real ones on the right. */
@Composable
private fun ClockPreview(state: HomeUiState) {
    val s = state.settings
    val left = s.topBar.clockLeft
    // Always as tall: the list below does not move with the size or the layout.
    Box(
        Modifier.fillMaxWidth().height(116.dp).padding(bottom = 12.dp).background(MenuCard, MenuShape).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        ClockWeather(
            s.clockLayout,
            s.clockStyle,
            if (s.weatherEnabled) state.weather ?: PreviewWeather else null,
            modifier = Modifier.layout { measurable, room ->
                // Laid out as on the home screen, then shrunk; the largest combinations a little more.
                val p = measurable.measure(Constraints())
                val scale = minOf(0.85f, room.maxWidth / p.width.toFloat(), room.maxHeight / p.height.toFloat())
                layout((p.width * scale).roundToInt(), (p.height * scale).roundToInt()) {
                    p.placeWithLayer(0, 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
                }
            },
            alignStart = left,
        )
    }
}

/** Shown in the preview while the real weather has not loaded (or is turned off). */
private val PreviewWeather = Weather(
    temperature = 23, imperial = false, icon = R.drawable.weather_partly, description = R.string.weather_partly_cloudy,
    place = "", minTemperature = 19, maxTemperature = 26, humidity = 72, windSpeed = 5.0, windDirection = 135,
)

private fun clockWeightLabel(weight: ClockWeight): Int = when (weight) {
    ClockWeight.THIN -> R.string.clock_weight_thin
    ClockWeight.LIGHT -> R.string.clock_weight_light
    ClockWeight.REGULAR -> R.string.clock_weight_regular
    ClockWeight.BOLD -> R.string.clock_weight_bold
}

private fun clockSizeLabel(size: ClockSize): Int = when (size) {
    ClockSize.SMALL -> R.string.clock_size_small
    ClockSize.MEDIUM -> R.string.clock_size_medium
    ClockSize.LARGE -> R.string.clock_size_large
}

/** ◀ ▶ goes through each row's values; the preview above updates live. */
private fun LazyListScope.clockItems(state: HomeUiState, viewModel: HomeViewModel) {
    val style = state.settings.clockStyle
    val bar = state.settings.topBar
    val onChange = viewModel::setClockStyle
    item {
        ChoiceRow(R.string.topbar_clock_side, listOf(true, false), bar.clockLeft, { stringResource(if (it) R.string.side_left else R.string.side_right) }) {
            viewModel.setTopBar(bar.copy(clockLeft = it))
        }
    }
    item { ChoiceRow(R.string.clock_size, ClockSize.entries, style.size, { stringResource(clockSizeLabel(it)) }) { onChange(style.copy(size = it)) } }
    item { ChoiceRow(R.string.clock_weight, ClockWeight.entries, style.weight, { stringResource(clockWeightLabel(it)) }) { onChange(style.copy(weight = it)) } }
    item {
        ChoiceRow(R.string.clock_date, ClockDate.entries, style.date, {
            stringResource(when (it) {
                ClockDate.NONE -> R.string.clock_date_none
                ClockDate.BELOW -> R.string.clock_date_below
                ClockDate.LEFT -> R.string.clock_date_left
                ClockDate.RIGHT -> R.string.clock_date_right
            })
        }) { onChange(style.copy(date = it)) }
    }
    item {
        ChoiceRow(R.string.clock_format, ClockFormat.entries, style.format, {
            stringResource(when (it) {
                ClockFormat.SYSTEM -> R.string.clock_format_system
                ClockFormat.H24 -> R.string.clock_format_24
                ClockFormat.H12 -> R.string.clock_format_12
            })
        }) { onChange(style.copy(format = it)) }
    }
    item {
        ChoiceRow(R.string.clock_separator, ClockSeparator.entries, style.separator, {
            stringResource(when (it) {
                ClockSeparator.COLON -> R.string.clock_separator_colon
                ClockSeparator.SPACE -> R.string.clock_separator_space
                ClockSeparator.DOT -> R.string.clock_separator_dot
            })
        }) { onChange(style.copy(separator = it)) }
    }
}

@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes desc: Int?, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    MenuRow(
        enabled = enabled,
        onClick = onClick,
        // ◀ turns off and ▶ on, like the other rows' values.
        modifier = Modifier.onArrows(null) { if (enabled && checked != it > 0) onClick() },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = desc?.let { { Text(stringResource(it)) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

private fun windLabel(unit: WindUnit): Int = when (unit) {
    WindUnit.KMH -> R.string.wind_unit_kmh
    WindUnit.MS -> R.string.wind_unit_ms
    WindUnit.MPH -> R.string.wind_unit_mph
}

private fun temperatureLabel(imperial: Boolean): Int =
    if (imperial) R.string.temp_unit_fahrenheit else R.string.temp_unit_celsius

@Composable
private fun CityEditor(initial: String, onSave: (String) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = MenuFieldStyle,
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                onSave(text)
                onDone()
            }),
            modifier = Modifier.leaveDown().menuField(),
        )
        MenuNote(stringResource(R.string.weather_city_hint))
        // For who closed the keyboard without its Done key.
        SettingRow(R.string.folder_save) {
            onSave(text)
            onDone()
        }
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
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = Color.White)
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

/** Back up now, then the saved backups (newest first); OK on one asks before restoring it. */
private fun LazyListScope.backupItems(backups: List<SettingsBackup.Entry>, onNavigate: (SettingsRoute) -> Unit, onBackup: () -> Unit) {
    item { SettingRow(R.string.backup_now, stringResource(R.string.backup_now_desc, SettingsBackup.PATH), onClick = onBackup) }
    if (backups.isEmpty()) item {
        MenuNote(stringResource(R.string.backup_none), Modifier.padding(vertical = 12.dp))
    }
    items(backups, key = { it.uri.toString() }) { b ->
        MenuRow(
            onClick = { onNavigate(SettingsRoute.BackupRestore(b.uri.toString(), b.name, b.modified, deletable = !b.fromGithub)) },
            headlineContent = { Text(backupDate(b.modified)) },
            supportingContent = {
                Text(if (b.fromGithub) stringResource(R.string.backup_from_github, b.name) else b.name, maxLines = 2)
            },
            trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
        )
    }
}

private fun backupDate(millis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(millis))

private fun LazyListScope.backupRestoreItems(route: SettingsRoute.BackupRestore, onCancel: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    item {
        MenuNote(stringResource(R.string.backup_restore_confirm, backupDate(route.modified)), Modifier.padding(bottom = 12.dp))
    }
    item { SettingRow(R.string.reset_cancel, onClick = onCancel) }
    item { SettingRow(R.string.backup_restore, onClick = onRestore) }
    // A GitHub build backup belongs to that app: only it can delete the file.
    if (route.deletable) item { SettingRow(R.string.backup_delete, route.name, chevron = true, onClick = onDelete) }
}

private fun LazyListScope.manageItems(onNavigate: (SettingsRoute) -> Unit) {
    item { SettingRow(R.string.settings_backup, stringResource(R.string.settings_backup_desc), chevron = true) { onNavigate(SettingsRoute.Backup) } }
    item { SettingRow(R.string.reset_default, stringResource(R.string.reset_all_desc), chevron = true) { onNavigate(SettingsRoute.Reset) } }
}

/** What is about to be lost, then Cancel first (and focused), so a stray OK does not wipe anything. */
private fun LazyListScope.confirmItems(text: @Composable () -> String, @StringRes confirm: Int, onCancel: () -> Unit, onConfirm: () -> Unit) {
    item {
        MenuNote(text(), Modifier.padding(bottom = 12.dp))
    }
    item { SettingRow(R.string.reset_cancel, onClick = onCancel) }
    item { SettingRow(confirm, onClick = onConfirm) }
}

private fun LazyListScope.donateItems(onNavigate: (SettingsRoute) -> Unit, onFocus: (Donation) -> Unit) {
    items(Donations, key = { it.address }) { donation ->
        MenuRow(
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
            Image(qr, contentDescription = donation.address, modifier = Modifier.size(280.dp).clip(MenuShape))
            Text(donation.title, fontSize = 18.sp, color = Color(donation.color))
            Text(donation.address, fontSize = 14.sp, color = Color.White)
            MenuNote(stringResource(R.string.about_donate_hint))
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
                Text(stringResource(R.string.update_downloading, (s.progress * 100).toInt()), fontSize = 14.sp, color = note)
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
        // Nothing to press here, but the focus must not go to the home screen behind.
        Modifier.fillMaxWidth().focusable(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(qr, contentDescription = route.text, modifier = Modifier.size(240.dp).clip(MenuShape))
        Text(route.text, fontSize = 14.sp, color = Color.White)
        MenuNote(stringResource(route.hint))
    }
}

// --- Items ---------------------------------------------------------------------------------------

/** The row of a page that opened the next one, so Back lands on it and not on the first. */
internal class OpenedRow {
    var title: Int? = null
    /** The row whose click is running: it only counts as opened if that goes to another page. */
    var pressed: Int? = null
    var focused = false
}

/** Where the user left each page of the open panel. */
private class OpenedRows {
    private val rows = mutableMapOf<SettingsRoute, OpenedRow>()
    private val lists = mutableMapOf<SettingsRoute, LazyListState>()

    fun at(route: SettingsRoute) = rows.getOrPut(route) { OpenedRow() }
    fun list(route: SettingsRoute) = lists.getOrPut(route) { LazyListState() }
    fun forget(route: SettingsRoute) { rows.remove(route); lists.remove(route) }
}

private val LocalOpenedRow = staticCompositionLocalOf<OpenedRow?> { null }

@Composable
internal fun SettingRow(
    @StringRes title: Int,
    summary: String? = null,
    checked: Boolean = false,
    chevron: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val opened = LocalOpenedRow.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (opened != null && opened.title == title) {
            opened.title = null
            opened.focused = runCatching { focus.requestFocus() }.getOrDefault(false) != false
        }
    }
    MenuRow(
        enabled = enabled,
        onClick = { opened?.pressed = title; onClick(); opened?.pressed = null },
        modifier = modifier.focusRequester(focus),
        headlineContent = { Text(stringResource(title)) },
        supportingContent = summary?.let { { Text(it, maxLines = 2) } },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (checked) CheckIcon()
                if (chevron) Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
            }
        },
    )
}

/** One of a few values: ◀ ▶ go through them and stop at the ends, OK goes to the next and around. */
@Composable
internal fun <T> ChoiceRow(
    @StringRes title: Int,
    options: List<T>,
    current: T,
    label: @Composable (T) -> String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    /** What the current value does, under the title. */
    desc: (T) -> Int? = { null },
    onPick: (T) -> Unit,
) {
    // Ahead of the saved one, so two quick presses are two steps. The saves arrive later, one by one:
    // those of its own picks are not news, or a held key would step from an old value.
    var value by remember { mutableStateOf(current) }
    val picks = remember { mutableListOf<T>() }
    LaunchedEffect(current) {
        val own = picks.indexOf(current)
        if (own >= 0) picks.subList(0, own + 1).clear() else { picks.clear(); value = current }
    }
    var focused by remember { mutableStateOf(false) }
    val at = options.indexOf(value)
    fun pick(index: Int) {
        // By position: null is a valid option (no icon pack). A disabled row still gets the focus and its keys.
        if (!enabled || index !in options.indices) return
        val next = options[index]
        if (next == value) return
        value = next
        picks += next
        onPick(next)
    }
    MenuRow(
        enabled = enabled,
        onClick = { pick((at + 1) % options.size) },
        modifier = modifier.onFocusChanged { focused = it.isFocused }.onArrows(R.string.choice_hint) { pick(at + it) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = desc(value)?.let { { Text(stringResource(it), maxLines = 2) } },
        trailingContent = { RowValue(label(value), focused, less = at > 0, more = at < options.lastIndex) },
    )
}

/** A row's value between its arrows. They are always there, seen on focus, so the value does not move. */
@Composable
private fun RowValue(text: String, focused: Boolean, less: Boolean, more: Boolean) {
    fun Modifier.arrow(on: Boolean) = graphicsLayer { alpha = if (!focused) 0f else if (on) 1f else 0.25f }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("◀", fontSize = 12.sp, modifier = Modifier.arrow(less))
        Text(text, fontSize = 14.sp, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.widthIn(max = 130.dp))
        Text("▶", fontSize = 12.sp, modifier = Modifier.arrow(more))
    }
}

/** Repeats of a held key that still go one by one: about a second. */
private const val HELD_REPEATS = 10

/** ◀ (-1) and ▶ (1), again while held ([onHeld] takes over once it has been a while). [hint]: what they do, shown under the page's title while the row has the focus. */
@Composable
private fun Modifier.onArrows(@StringRes hint: Int?, onHeld: ((Int) -> Unit)? = null, onStep: (Int) -> Unit): Modifier {
    val pageHint = LocalRowHint.current
    return onFocusChanged { if (it.isFocused) pageHint?.value = hint }.onPreviewKeyEvent { e ->
        val step = when (e.key) {
            Key.DirectionLeft -> -1
            Key.DirectionRight -> 1
            else -> return@onPreviewKeyEvent false
        }
        if (e.type == KeyEventType.KeyDown) (onHeld?.takeIf { e.nativeKeyEvent.repeatCount > HELD_REPEATS } ?: onStep)(step)
        true
    }
}

/** A free percentage: ◀ ▶ step it by 1 (held, by 5 after a moment), OK goes back to 100%. The home screen behind follows. */
@Composable
private fun PercentRow(@StringRes title: Int, saved: Int, range: IntRange, onChange: (Int) -> Unit) {
    // Its own value, not the saved one: that arrives later, and a held key would step from an old number.
    var value by remember { mutableIntStateOf(saved) }
    var focused by remember { mutableStateOf(false) }
    fun set(to: Int) {
        val next = to.coerceIn(range)
        if (next != value) { value = next; onChange(next) }
    }
    MenuRow(
        onClick = { set(100) },
        modifier = Modifier.onFocusChanged { focused = it.isFocused }.onArrows(R.string.percent_hint, onHeld = { set(value + it * 5) }) { set(value + it) },
        headlineContent = { Text(stringResource(title)) },
        trailingContent = { RowValue(stringResource(R.string.topbar_percent, value), focused, less = value > range.first, more = value < range.last) },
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
