package app.fugueti.launcher.tv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.TvProgram
import app.fugueti.launcher.tv.system.SystemActions
import app.fugueti.launcher.tv.ui.components.AppTileContent
import app.fugueti.launcher.tv.ui.components.LocalAppImageLoader
import app.fugueti.launcher.tv.ui.components.TileCard
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fugueti.launcher.tv.system.Updates
import app.fugueti.launcher.tv.ui.settings.SettingsPanel
import app.fugueti.launcher.tv.ui.settings.SettingsRoute
import kotlinx.coroutines.flow.Flow

const val COLUMNS = 6

// ~5% margins for the TV overscan safe area (960x540dp reference).
private val SafeHorizontal = 48.dp
private val Gap = 18.dp

@Composable
fun HomeScreen(
    state: HomeUiState,
    viewModel: HomeViewModel,
    system: SystemActions,
    homePresses: Flow<Unit>,
    onLaunch: (InstalledApp) -> Unit,
    onOpenProgram: (TvProgram) -> Unit,
    onRequestChannels: () -> Unit,
    onPickWallpaper: () -> Unit,
) {
    var settingsStack by remember { mutableStateOf<List<SettingsRoute>>(emptyList()) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var programMenu by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var focusedApp by remember { mutableStateOf<InstalledApp?>(null) }
    var focusedColor by remember { mutableStateOf<Color?>(null) }
    val firstTile = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val loader = LocalAppImageLoader.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // The settings panel traps focus; the request is served only after it closes.
    var homeFocusRequests by remember { mutableIntStateOf(0) }
    fun focusHome() {
        homeFocusRequests++
    }
    LaunchedEffect(homeFocusRequests, settingsStack.isEmpty()) {
        if (homeFocusRequests > 0 && settingsStack.isEmpty()) {
            withFrameNanos { }
            runCatching { firstTile.requestFocus() }
        }
    }

    // HOME while the launcher is open: close menus and return focus to the first app.
    LaunchedEffect(homePresses) {
        homePresses.collect {
            settingsStack = emptyList()
            menuFor = null
            programMenu = null
            viewModel.endMove(save = false)
            viewModel.endRowMove(save = false)
            gridState.scrollToItem(0)
            focusHome()
        }
    }
    LaunchedEffect(state.apps.isNotEmpty()) { if (state.apps.isNotEmpty()) focusHome() }
    LaunchedEffect(focusedApp, state.settings.wallpaperDynamic) {
        if (state.settings.wallpaperDynamic) focusedApp?.let { focusedColor = loader?.load(it)?.color }
    }

    // On the home screen Back does nothing; in move mode it cancels.
    BackHandler(enabled = state.movingPackage != null) { viewModel.endMove(save = false) }
    BackHandler(enabled = state.movingRow != null) { viewModel.endRowMove(save = false) }

    var clockOverflow by remember { mutableStateOf(0.dp) }
    val gridScrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 } }
    val update by Updates.available.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        Wallpaper(state.settings, viewModel.prefs.customWallpaperFile, focusedColor)

        Column(Modifier.fillMaxSize()) {
            TopBar(
                weather = state.weather,
                clockLayout = state.settings.clockLayout,
                clockStyle = state.settings.clockStyle,
                onSearch = system::search,
                onInputs = system::openInputs,
                onSleep = system::openSleepTimer,
                onSettings = system::openSettings,
                // With an update waiting, the Fugueti icon goes straight to About to install it.
                onLauncherSettings = {
                    settingsStack = if (update != null) listOf(SettingsRoute.Main, SettingsRoute.About) else listOf(SettingsRoute.Main)
                },
                updateBadge = update != null,
                onOverflow = { clockOverflow = it },
                scrolled = gridScrolled,
                modifier = Modifier.padding(start = SafeHorizontal, end = SafeHorizontal, top = 24.dp),
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                state = gridState,
                contentPadding = PaddingValues(start = SafeHorizontal, end = SafeHorizontal, top = 4.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalArrangement = Arrangement.spacedBy(Gap),
                modifier = Modifier.fillMaxSize(),
            ) {
                fullWidth("header") {
                    // The "Apps" title row absorbs ~38 dp of clock/weather overhang; beyond that the
                    // grid moves down so a tall clock (large, date, details) never covers the tiles.
                    Text(
                        modifier = Modifier.padding(top = (clockOverflow - 38.dp).coerceAtLeast(0.dp)),
                        text = stringResource(R.string.row_apps),
                        fontSize = 22.sp,
                        color = Color.White,
                    )
                }

                if (!state.loading && state.apps.isEmpty()) {
                    fullWidth("empty") {
                        Text(stringResource(R.string.empty_apps), color = Color.White.copy(alpha = 0.7f))
                    }
                }

                items(state.apps, key = { it.packageName }) { app ->
                    AppTile(
                        app = app,
                        moving = state.movingPackage == app.packageName,
                        menuOpen = menuFor == app.packageName,
                        index = state.apps.indexOf(app),
                        modifier = if (app == state.apps.first()) Modifier.focusRequester(firstTile) else Modifier,
                        onLaunch = { onLaunch(app) },
                        onOpenMenu = { menuFor = app.packageName },
                        onCloseMenu = { menuFor = null },
                        onFocused = { focusedApp = app },
                        menuActions = listOf(
                            MenuAction(R.string.menu_move, R.drawable.ic_menu_move) { viewModel.startMove(app.packageName) },
                            MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) { viewModel.setVisible(app, false) },
                            MenuAction(R.string.menu_info, R.drawable.ic_menu_info) { system.openAppInfo(app.packageName) },
                            MenuAction(R.string.menu_uninstall, R.drawable.ic_menu_uninstall) { system.uninstall(app.packageName) },
                        ),
                        onMove = viewModel::moveBy,
                        onDrop = { viewModel.endMove(save = true) },
                    )
                }

                item(key = "add") {
                    TileCard(
                        onClick = { settingsStack = listOf(SettingsRoute.Main, SettingsRoute.Apps) },
                        containerColor = Color(0xFF3B82F6),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.tile_add_app),
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.Center).size(36.dp),
                        )
                    }
                }

                if (!state.loading && !state.channelsPermission) {
                    fullWidth("rows-permission") {
                        // Box: the full-span item forces min=max width; the Box lets the card keep its own width.
                        Box(Modifier.padding(top = 12.dp)) {
                            Surface(
                                onClick = onRequestChannels,
                                modifier = Modifier.width(460.dp),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color(0xCC1F3B57),
                                    contentColor = Color.White,
                                    focusedContainerColor = Color.White,
                                    focusedContentColor = Color(0xFF10283A),
                                ),
                            ) {
                                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                                    Text(stringResource(R.string.rows_permission_title), fontSize = 16.sp)
                                    Text(stringResource(R.string.rows_permission_desc), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                state.rows.forEachIndexed { index, row ->
                    fullWidth("row:${row.key}") {
                        ChannelRow(
                            row = row,
                            index = index,
                            moving = state.movingRow == row.key,
                            openMenu = programMenu?.takeIf { it.first == row.key }?.second,
                            onOpen = onOpenProgram,
                            onOpenMenu = { programMenu = row.key to it.id },
                            onCloseMenu = { programMenu = null },
                            menuActions = { program ->
                                listOf(
                                    MenuAction(R.string.menu_open, R.drawable.ic_menu_open) { onOpenProgram(program) },
                                    MenuAction(R.string.menu_move_row, R.drawable.ic_menu_move_row) { viewModel.startRowMove(row.key) },
                                    MenuAction(R.string.menu_remove_row, R.drawable.ic_menu_remove) {
                                        // Move focus to the neighboring row before this one disappears;
                                        // otherwise focus falls to the first item on screen (search).
                                        scope.launch {
                                            withFrameNanos { }
                                            withFrameNanos { }
                                            if (!focusManager.moveFocus(FocusDirection.Down)) focusManager.moveFocus(FocusDirection.Up)
                                            viewModel.setRowVisible(row, false)
                                        }
                                    },
                                )
                            },
                            onMoveRow = viewModel::moveRowBy,
                            onDropRow = { viewModel.endRowMove(save = true) },
                        )
                    }
                }
            }
        }

        if (state.movingPackage != null || state.movingRow != null) {
            Text(
                text = stringResource(if (state.movingRow != null) R.string.row_move_hint else R.string.move_hint),
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50))
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        if (settingsStack.isNotEmpty()) {
            SettingsPanel(
                route = settingsStack.last(),
                state = state,
                viewModel = viewModel,
                system = system,
                onNavigate = { settingsStack = settingsStack + it },
                onBack = {
                    settingsStack = settingsStack.dropLast(1)
                    if (settingsStack.isEmpty()) focusHome()
                },
                onPickWallpaper = onPickWallpaper,
                onRequestChannels = onRequestChannels,
            )
        }
    }
}

/**
 * App card in the grid, with the long-press menu and move mode: arrows move the card (consuming
 * the whole key press), OK saves on key-up and Back cancels (through the BackHandler).
 */
@Composable
private fun AppTile(
    app: InstalledApp,
    moving: Boolean,
    menuOpen: Boolean,
    index: Int,
    modifier: Modifier,
    onLaunch: () -> Unit,
    onOpenMenu: () -> Unit,
    onCloseMenu: () -> Unit,
    onFocused: () -> Unit,
    menuActions: List<MenuAction>,
    onMove: (Int) -> Unit,
    onDrop: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(moving, index) {
        if (moving) {
            runCatching { focus.requestFocus() }
            bringIntoView.bringIntoView()
        }
    }

    Box(modifier) {
        TileCard(
            onClick = { if (!moving) onLaunch() },
            onLongClick = { if (!moving) onOpenMenu() },
            lifted = moving,
            modifier = Modifier
                .focusRequester(focus)
                .onGloballyPositioned { bounds = it.boundsInWindow() }
                .bringIntoViewRequester(bringIntoView)
                .onFocusChanged { if (it.isFocused) onFocused() }
                .onPreviewKeyEvent { event ->
                    if (!moving) return@onPreviewKeyEvent false
                    val down = event.type == KeyEventType.KeyDown
                    when (event.key) {
                        Key.DirectionLeft -> { if (down) onMove(-1); true }
                        Key.DirectionRight -> { if (down) onMove(1); true }
                        Key.DirectionUp -> { if (down) onMove(-COLUMNS); true }
                        Key.DirectionDown -> { if (down) onMove(COLUMNS); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> {
                            if (event.type == KeyEventType.KeyUp) onDrop()
                            true
                        }
                        else -> false
                    }
                },
        ) {
            AppTileContent(app)
        }
        if (menuOpen) {
            AppMenu(
                actions = menuActions,
                title = app.label,
                anchor = bounds,
                anchorShape = RoundedCornerShape(6.dp),
                onDismiss = {
                    onCloseMenu()
                    runCatching { focus.requestFocus() }
                },
            ) { AppTileContent(app) }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
