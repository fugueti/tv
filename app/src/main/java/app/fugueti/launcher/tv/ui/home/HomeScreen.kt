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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.focusGroup
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.fugueti.launcher.tv.data.ChannelRepository
import app.fugueti.launcher.tv.data.FOLDER_PREFIX
import app.fugueti.launcher.tv.data.moveItem
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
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
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.AppSize
import app.fugueti.launcher.tv.data.RightEdge
import app.fugueti.launcher.tv.data.TvProgram
import app.fugueti.launcher.tv.system.SystemActions
import app.fugueti.launcher.tv.ui.components.AppTileContent
import app.fugueti.launcher.tv.ui.components.RoundAppContent
import app.fugueti.launcher.tv.ui.components.RoundTileCard
import app.fugueti.launcher.tv.data.AppStyle
import app.fugueti.launcher.tv.data.AppNames
import app.fugueti.launcher.tv.data.AddTile
import app.fugueti.launcher.tv.data.LeftEdge
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import app.fugueti.launcher.tv.ui.components.TileCard
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fugueti.launcher.tv.system.Updates
import app.fugueti.launcher.tv.ui.settings.SettingsPanel
import app.fugueti.launcher.tv.ui.settings.SettingsRoute
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.system.PluginWallpapers

// ~5% margins for the TV overscan safe area (960x540dp reference).
private val SafeHorizontal = 48.dp
private val Gap = 18.dp
private val BannerGap = 12.dp
private val BannerRowGap = 30.dp
/** Room the focused banner's name takes under the tile (it is drawn over the row gap). */
private val LabelRoom = 12.dp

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
    onPickIconImage: (String) -> Unit,
    onProfile: () -> Unit,
    onChooseAccount: () -> Unit,
) {
    var settingsStack by remember { mutableStateOf<List<SettingsRoute>>(emptyList()) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    // App folders: the open one (shown as a row under its tile), the app whose menu lists the
    // folders (Add to folder), and the folder being named.
    var openFolder by remember { mutableStateOf<String?>(null) }
    var folderPickFor by remember { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf<Pair<String, String>?>(null) }
    // A new folder goes to the end of the grid: after naming it, focus stays where its first app was.
    var namingReturn by remember { mutableStateOf<Int?>(null) }
    // An app left the grid (added to a folder): focus stays at its place, on the app that takes it.
    var refocusAt by remember { mutableStateOf<Int?>(null) }
    // Move inside an open folder: the app being moved and the folder's temporary order.
    var folderMove by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var programMenu by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val firstTile = remember { FocusRequester() }
    val firstRow = remember { FocusRequester() }
    val addFocus = remember { FocusRequester() }
    // Bumped by HOME: the top bar closes its long-press menu.
    var homeCount by remember { mutableIntStateOf(0) }
    // The app whose icon is being changed: focus returns to it, not to the first app.
    var iconEdited by remember { mutableStateOf<String?>(null) }
    val tileFocus = remember { mutableMapOf<String, FocusRequester>() }
    // Apps that left the grid drop their requester.
    LaunchedEffect(state.apps) {
        // Apps inside folders keep theirs (the open folder's tiles use them).
        val shown = state.apps.flatMapTo(HashSet()) { listOf(it.packageName) + it.folderApps.orEmpty().map { a -> a.packageName } }
        tileFocus.keys.retainAll(shown)
        val at = refocusAt ?: return@LaunchedEffect
        refocusAt = null
        withFrameNanos { }
        state.apps.getOrNull(at.coerceAtMost(state.apps.lastIndex))?.let { runCatching { tileFocus[it.packageName]?.requestFocus() } }
    }
    var topBarAppMoving by remember { mutableStateOf(false) }
    var topBarMoving by remember { mutableStateOf<app.fugueti.launcher.tv.data.TopBarItem?>(null) }
    // The bar as it was when a move began: Home cancels the move like it does for apps and rows.
    var topBarMoveStart by remember { mutableStateOf<app.fugueti.launcher.tv.data.TopBarLayout?>(null) }
    var addRevealed by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val suggestionsFirst = state.settings.suggestionsFirst && state.rows.isNotEmpty()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // The settings panel traps focus; the request is served only after it closes. The count is
    // read inside the effect, not as its key: a request (every HOME press) recomposed the whole
    // home screen, in the first frame after returning from an app.
    val homeFocusRequests = remember { mutableIntStateOf(0) }
    fun focusHome() {
        homeFocusRequests.intValue++
    }
    // Add apps (folder menu or the open folder's "+"): a list of the grid's apps to check; on close,
    // focus returns to the folder (through iconEdited, like Change icon).
    fun editFolder(id: String) {
        iconEdited = FOLDER_PREFIX + id
        settingsStack = listOf(SettingsRoute.FolderApps(id))
    }
    // First card of the first suggestion row (Right edge shortcut > First suggestion).
    val firstSuggestion = remember { FocusRequester() }
    // Right at the end of the apps (Fugueti > Apps > Right edge shortcut). A fresh press only, so a
    // held Right stops at the end instead of looping around.
    fun rightEdgeAction() {
        when (state.settings.rightEdge) {
            RightEdge.NOTHING -> Unit
            RightEdge.LOOP -> if (!runCatching { firstTile.requestFocus() }.getOrDefault(false)) scope.launch {
                gridState.scrollToItem(0)
                withFrameNanos { }
                runCatching { firstTile.requestFocus() }
            }
            // Off screen (suggestions first, long grid): scroll back to the top rows and retry.
            RightEdge.FIRST_SUGGESTION -> if (!runCatching { firstSuggestion.requestFocus() }.getOrDefault(false) && suggestionsFirst) scope.launch {
                gridState.scrollToItem(0)
                withFrameNanos { }
                runCatching { firstSuggestion.requestFocus() }
            }
        }
    }
    val focusRow by rememberUpdatedState(suggestionsFirst)
    val settingsClosed = settingsStack.isEmpty()
    LaunchedEffect(settingsClosed) {
        if (!settingsClosed) return@LaunchedEffect
        val edited = iconEdited
        iconEdited = null
        // Back from Change icon: focus the edited app, where the new icon shows.
        val back = edited != null && run {
            withFrameNanos { }
            // requestFocus() reports failure (tile not composed) by returning false, not by throwing.
            tileFocus[edited]?.let { runCatching { it.requestFocus() }.getOrDefault(false) } == true
        }
        snapshotFlow { homeFocusRequests.intValue }.filter { it > 0 }.drop(if (back) 1 else 0).collectLatest {
            withFrameNanos { }
            runCatching { (if (focusRow) firstRow else firstTile).requestFocus() }
            // Focusing the first app scrolls just enough to show it; show the highlight above too.
            withFrameNanos { }
            gridState.scrollToItem(0)
        }
    }

    // HOME while the launcher is open: close menus and return focus to the first app.
    LaunchedEffect(homePresses) {
        homePresses.collect {
            settingsStack = emptyList()
            menuFor = null
            programMenu = null
            addMenu = false
            openFolder = null
            naming = null
            folderMove = null
            homeCount++
            iconEdited = null
            if (topBarMoving != null) topBarMoveStart?.let(viewModel::setTopBar)
            topBarMoving = null
            viewModel.endMove(save = false)
            viewModel.endRowMove(save = false)
            gridState.scrollToItem(0)
            focusHome()
        }
    }
    LaunchedEffect(state.apps.isNotEmpty()) { if (state.apps.isNotEmpty()) focusHome() }

    // On the home screen Back does nothing; in move mode it cancels.
    BackHandler(enabled = state.movingPackage != null) { viewModel.endMove(save = false) }
    BackHandler(enabled = openFolder != null && state.movingPackage == null && folderMove == null) {
        val key = FOLDER_PREFIX + openFolder
        openFolder = null
        runCatching { tileFocus[key]?.requestFocus() }
    }
    BackHandler(enabled = folderMove != null) { folderMove = null }
    BackHandler(enabled = state.movingRow != null) { viewModel.endRowMove(save = false) }

    var clockOverflow by remember { mutableStateOf(0.dp) }
    val gridScrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 } }
    val update by Updates.available.collectAsStateWithLifecycle()
    // Every key press restarts the spotlight's idle timer. State objects, not delegates: only the
    // spotlight composables read them, so a key press or a rotation does not recompose the grid.
    val lastInput = remember { mutableIntStateOf(0) }
    // Left on the first item of a row: focus has nowhere to go, so run the user's chosen action.
    // onKeyEvent runs after the focused item (spotlight arrows, move mode) and before focus search.
    val leftEdge = state.settings.leftEdge
    // Rows start on the right in RTL languages: the "left edge" is the row's start, "+" its end.
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val startKey = if (rtl) Key.DirectionRight else Key.DirectionLeft
    val endKey = if (rtl) Key.DirectionLeft else Key.DirectionRight
    val idle = settingsStack.isEmpty() && menuFor == null && programMenu == null &&
        state.movingPackage == null && state.movingRow == null && topBarMoving == null
    // Long-press menus take the top bar's look (Fugueti > Top bar > Look: color and opacity).
    val topBarLook = state.settings.topBar
    CompositionLocalProvider(LocalPillColor provides Color(topBarLook.tint.rgb).copy(alpha = topBarLook.alpha)) {
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) { lastInput.intValue++ }; false }
        .onKeyEvent { e ->
            if (leftEdge == LeftEdge.NOTHING || !idle || e.key != startKey) return@onKeyEvent false
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            // Held Left keeps scrolling the row; only a fresh press at the edge runs the action.
            val moved = focusManager.moveFocus(if (rtl) FocusDirection.Right else FocusDirection.Left)
            if (!moved && e.nativeKeyEvent.repeatCount == 0) when (leftEdge) {
                LeftEdge.SCREENSAVER -> system.startScreensaver()
                LeftEdge.SLEEP -> system.openSleepTimer()
                LeftEdge.INPUTS -> system.openInputs()
                LeftEdge.SETTINGS -> system.openSettings()
                LeftEdge.NOTHING -> Unit
            }
            true
        }) {
        val featuredAll by viewModel.featured.collectAsStateWithLifecycle()
        // A wallpaper plugin (Sofadrop...) draws its own title art: no spotlight, and its space stays
        // empty so the art shows between the top bar and the apps.
        val context = LocalContext.current
        val pluginBackdrop = state.settings.wallpaperBase == WallpaperBase.PLUGIN
        // The chosen plugin was uninstalled: back to the default wallpaper (checked on every return home).
        val homeState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
        LaunchedEffect(pluginBackdrop, state.settings.wallpaperPlugin, state.allApps, homeState) {
            if (pluginBackdrop && homeState == Lifecycle.State.RESUMED &&
                PluginWallpapers.find(context, state.settings.wallpaperPlugin) == null
            ) viewModel.setWallpaperBase(WallpaperBase.SOLID)
        }
        val pluginCurrent by PluginWallpapers.current.collectAsStateWithLifecycle()
        val pluginItem = pluginCurrent.takeIf { pluginBackdrop }
        val pluginSettled by PluginWallpapers.settled.collectAsStateWithLifecycle()
        // The ▶ names the plugin it comes from ("Open Sofadrop title").
        val pluginName = remember(pluginBackdrop, state.settings.wallpaperPlugin, state.allApps) {
            if (pluginBackdrop) PluginWallpapers.find(context, state.settings.wallpaperPlugin)?.label else null
        }
        val featured = if (pluginBackdrop) emptyList() else featuredAll
        val featuredIndex = remember { mutableIntStateOf(0) }
        val heroFocused = remember { mutableStateOf(false) }
        val hasFeatured = featured.isNotEmpty()
        // The highlight arrives after the grid: the grid keeps "Apps" first and would leave it above
        // the screen. Scroll it in when the user is still at the top.
        LaunchedEffect(hasFeatured) {
            if (hasFeatured && gridState.firstVisibleItemIndex <= 2 && settingsStack.isEmpty()) {
                withFrameNanos { }
                gridState.scrollToItem(0)
            }
        }
        FeaturedBackdrop(
            settings = state.settings,
            customFile = viewModel.prefs.customWallpaperFile,
            featured = featured,
            index = featuredIndex,
            lastInput = lastInput,
            heroFocused = heroFocused,
            gridState = gridState,
            settingsOpen = settingsStack.isNotEmpty(),
        )

        val clockBottom = remember { mutableFloatStateOf(0f) }
        val gridTop = remember { mutableFloatStateOf(0f) }
        Column(Modifier.fillMaxSize()) {
            CompositionLocalProvider(app.fugueti.launcher.tv.ui.components.LocalClockBottom provides clockBottom) {
            TopBar(
                weather = state.weather,
                clockLayout = state.settings.clockLayout,
                clockStyle = state.settings.clockStyle,
                profileAccount = state.settings.profileAccount,
                onProfile = onProfile,
                onChooseAccount = onChooseAccount,
                onSearch = system::search,
                onInputs = system::openInputs,
                onSleep = system::openSleepTimer,
                onScreensaver = system::startScreensaver,
                onSystemPage = system::openSystemPage,
                onSettings = system::openSettings,
                onOpenWallpaper = pluginItem?.let { item -> { PluginWallpapers.open(context, item) } }
                    // Its first image is still loading: keep the ▶'s place (it does nothing yet).
                    ?: if (pluginBackdrop && !pluginSettled) ({ }) else null,
                openWallpaperFrom = pluginName,
                // With an update waiting, the Fugueti icon goes straight to About to install it.
                onLauncherSettings = {
                    settingsStack = if (update != null) listOf(SettingsRoute.Main, SettingsRoute.About) else listOf(SettingsRoute.Main)
                },
                updateBadge = update != null,
                layout = state.settings.topBar,
                onLayoutChange = viewModel::setTopBar,
                moving = topBarMoving,
                onMoving = {
                    if (it != null && topBarMoving == null) topBarMoveStart = state.settings.topBar
                    topBarMoving = it
                },
                closeMenus = homeCount,
                onOverflow = { clockOverflow = it },
                scrolled = gridScrolled,
                apps = state.settings.topBar.apps.mapNotNull { pkg -> state.allApps.firstOrNull { it.packageName == pkg } },
                onLaunchApp = onLaunch,
                onAppMoving = { topBarAppMoving = it },
                // Above the grid: a large clock hangs below the bar and the scrolled grid clipped it.
                modifier = Modifier.zIndex(1f).padding(start = SafeHorizontal, end = SafeHorizontal, top = 12.dp),
            )
            }

            // "round" = an icon style (Round or Square); Square only changes the outline.
            val round = state.settings.appStyle != AppStyle.BANNER
            val square = state.settings.appStyle == AppStyle.SQUARE
            val names = state.settings.appNames
            val columns = if (round) state.settings.appSize.iconColumns else state.settings.appSize.bannerColumns
            // Large banners: a wider gap and a smaller zoom, so the focused banner no longer covers its neighbors.
            val largeBanners = !round && state.settings.appSize == AppSize.LARGE
            val bannerGap = if (largeBanners) 24.dp else BannerGap
            // Android TV's default scrolls every focus change to a pivot ~30 % down the screen, so
            // moving along the first app row slid the spotlight under the top bar. Here a fully
            // visible item does not scroll; the rest (and the rows' posters) keep the TV behavior.
            val tvSpec = LocalBringIntoViewSpec.current
            CompositionLocalProvider(
                LocalBringIntoViewSpec provides remember(tvSpec) { KeepVisibleSpec(tvSpec) },
                app.fugueti.launcher.tv.ui.components.LocalTileZoom provides if (largeBanners) 1.12f else 1.2f,
            ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                contentPadding = PaddingValues(start = SafeHorizontal, end = SafeHorizontal, top = 4.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(if (round) Gap else bannerGap),
                // Banners: room under each row for the focused app's name.
                verticalArrangement = Arrangement.spacedBy(if (round && names == AppNames.NEVER) Gap else BannerRowGap),
                // Scrolled, tiles stop at the clock's bottom edge instead of passing under a tall clock.
                modifier = Modifier.fillMaxSize().onGloballyPositioned { gridTop.floatValue = it.boundsInWindow().top }.drawWithContent {
                    val cut = if (gridScrolled) clockBottom.floatValue - gridTop.floatValue else 0f
                    if (cut > 0f) clipRect(top = cut) { this@drawWithContent.drawContent() } else drawContent()
                },
            ) {
                if (pluginBackdrop) fullWidth("plugin-gap") { Spacer(Modifier.height(if (round) PluginGapRound else PluginGap)) }
                if (hasFeatured) fullWidth("featured") {
                    // The index is read here, inside the item: a rotation recomposes only this item.
                    val i = featuredIndex.intValue % featured.size
                    val current = featured[i]
                    FeaturedHero(
                        item = current,
                        index = i,
                        count = featured.size,
                        pillStyle = state.settings.topBar,
                        onOpen = { onOpenProgram(current.program) },
                        onStep = { featuredIndex.intValue = (i + it + featured.size) % featured.size },
                        onDismiss = {
                            // The last one: the spotlight goes away, so focus moves to the first app.
                            if (featured.size == 1) focusHome()
                            viewModel.dismissFeatured(current)
                        },
                        onFocus = {
                            heroFocused.value = it
                            // Focusing Resume nudged the grid ~15 dp; pin it to the top instead.
                            if (it) scope.launch { gridState.scrollToItem(0) }
                        },
                        modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                    )
                }

                // Suggestions first and no spotlight: the same air under the top bar the "Apps" title gets.
                if (suggestionsFirst && !hasFeatured) fullWidth("top-gap") { Spacer(Modifier.height(maxOf(0.dp, clockOverflow - 38.dp))) }
                val appsBlock: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit = {
                fullWidth("header") {
                    // The "Apps" title row absorbs ~38 dp of clock/weather overhang; beyond that the
                    // grid moves down so a tall clock (large, date, details) never covers the tiles.
                    Text(
                        // Without the spotlight, 20 dp of air under the top bar (more if the clock overhangs).
                        // Pulled down LabelRoom: title-to-tiles matches label-to-next-row below the grid.
                        modifier = Modifier.padding(top = if (hasFeatured || suggestionsFirst) 0.dp else maxOf(20.dp, clockOverflow - 18.dp))
                            .offset(y = if (round) 0.dp else LabelRoom),
                        text = stringResource(R.string.row_apps),
                        fontSize = 15.sp,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }

                if (!state.loading && state.apps.isEmpty()) {
                    fullWidth("empty") {
                        Text(stringResource(R.string.empty_apps), color = Color.White.copy(alpha = 0.7f))
                    }
                }

                val addTile = state.settings.addTile
                // With no apps left there is no last app to reveal it from: the tile is the only way back.
                val showAdd = state.apps.isEmpty() || addTile == AddTile.SHOWN || (addTile == AddTile.ON_RIGHT && addRevealed)
                val appCell: @Composable (Int, InstalledApp) -> Unit = { index, app ->
                    AppTile(
                        app = app,
                        moving = state.movingPackage == app.packageName,
                        menuOpen = menuFor == app.packageName,
                        index = index,
                        round = round,
                        square = square,
                        names = names,
                        columns = columns,
                        modifier = (if (index == 0) Modifier.focusRequester(firstTile) else Modifier)
                            .focusRequester(tileFocus.getOrPut(app.packageName) { FocusRequester() }).then(
                            // "+" on demand: Right on the last app brings it in and focuses it.
                            if (addTile == AddTile.ON_RIGHT && index == state.apps.lastIndex) Modifier.onPreviewKeyEvent { e ->
                                if (e.key != endKey || state.movingPackage != null || menuFor != null) return@onPreviewKeyEvent false
                                // Already shown: normal focus search reaches it (or retries if the jump failed).
                                if (addRevealed) return@onPreviewKeyEvent false
                                if (e.type == KeyEventType.KeyDown && !addRevealed) {
                                    addRevealed = true
                                    // The tile opens the next grid row, usually below the screen: scroll it in, then focus it.
                                    val at = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == app.packageName }?.index
                                    scope.launch {
                                        withFrameNanos { }
                                        // Keep the apps above it in view: the tile lands mid-screen, not at the top.
                                        if (at != null) gridState.animateScrollToItem(at + 1, -gridState.layoutInfo.viewportSize.height / 2)
                                        runCatching { addFocus.requestFocus() }
                                    }
                                }
                                true
                            } else Modifier,
                        ).then(
                            // Continuous: Right on a row's last app goes on to the next row's first, Left on a
                            // row's first back to the previous row's last. Right on the last app goes to "+"
                            // when it shows, else nowhere (focus search jumped to the row above).
                            Modifier.onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown || state.movingPackage != null || menuFor != null) return@onPreviewKeyEvent false
                                if (e.key == endKey && index == state.apps.lastIndex) {
                                    if (showAdd || addRevealed) runCatching { addFocus.requestFocus() } else if (e.nativeKeyEvent.repeatCount == 0) rightEdgeAction()
                                    return@onPreviewKeyEvent true
                                }
                                val to = when {
                                    e.key == endKey && index % columns == columns - 1 -> index + 1
                                    e.key == startKey && index % columns == 0 && index > 0 -> index - 1
                                    else -> return@onPreviewKeyEvent false
                                }
                                val next = state.apps.getOrNull(to) ?: return@onPreviewKeyEvent false
                                runCatching { tileFocus[next.packageName]?.requestFocus() == true }.getOrDefault(false)
                            },
                        ).then(
                            // Back on the first row (apps first): bring the spotlight (or the plugin's art,
                            // undimmed), or the "Apps" title and the clock's room, back into view.
                            if (index < columns && !suggestionsFirst) Modifier.onFocusChanged { f ->
                                if (f.isFocused && (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)) {
                                    scope.launch { gridState.animateScrollToItem(0) }
                                }
                            } else Modifier,
                        ),
                        onLaunch = {
                            if (app.isFolder) openFolder = if (openFolder == app.folderId) null else app.folderId
                            else onLaunch(app)
                        },
                        onOpenMenu = { folderPickFor = null; menuFor = app.packageName },
                        onCloseMenu = { menuFor = null },
                        // Built when the menu opens, not on every recomposition of the grid.
                        menuActions = menuActions@{
                            val folderId = app.folderId
                            // Move first, like the apps' menu.
                            if (folderId != null) return@menuActions listOf(
                                MenuAction(R.string.menu_move, R.drawable.ic_menu_move) { openFolder = null; viewModel.startMove(app.packageName) }.compact(),
                                MenuAction(R.string.menu_rename, R.drawable.ic_menu_edit) { naming = folderId to app.label }.compact(),
                                MenuAction(R.string.folder_add_apps, R.drawable.ic_add) { editFolder(folderId) }.compact(),
                                MenuAction(R.string.menu_remove_folder, R.drawable.ic_menu_remove) { openFolder = null; viewModel.deleteFolder(folderId) },
                            )
                            // Add to folder → the same menu again, listing the folders.
                            if (folderPickFor == app.packageName) return@menuActions state.settings.folders.map { f ->
                                MenuAction(0, R.drawable.ic_folder, f.name) {
                                    // The app leaves the grid: focus stays at its place, not on the top bar.
                                    refocusAt = index
                                    viewModel.addToFolder(app.packageName, f.id)
                                }
                            } + MenuAction(R.string.folder_new, R.drawable.ic_add) {
                                val name = context.getString(R.string.folder_default_name, state.settings.folders.size + 1)
                                namingReturn = index
                                naming = viewModel.createFolder(app.packageName, name) to name
                            }
                            // Always offered: without an icon pack, any picture can still be chosen.
                            listOfNotNull(
                                MenuAction(R.string.menu_move, R.drawable.ic_menu_move) { openFolder = null; viewModel.startMove(app.packageName) }.compact(),
                                MenuAction(R.string.menu_add_to_folder, R.drawable.ic_folder) {
                                    scope.launch { withFrameNanos { }; folderPickFor = app.packageName; menuFor = app.packageName }
                                }.compact(),
                                MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) { if (openFolder == null) refocusAt = index; viewModel.setVisible(app, false) }.compact(),
                                // Up to three apps in the top bar; with all taken, a message says so.
                                if (app.isInput) null
                                else if (app.packageName in state.settings.topBar.apps) MenuAction(R.string.menu_remove_top_bar, R.drawable.ic_menu_pin_top) {
                                    viewModel.setTopBar(state.settings.topBar.withApp(app.packageName, false))
                                }.compact()
                                else MenuAction(R.string.menu_add_top_bar, R.drawable.ic_menu_pin_top) {
                                    // Uninstalled pinned apps no longer show: they free their place.
                                    val bar = state.settings.topBar.apps.filter { p -> state.allApps.none { it.packageName == p } }
                                        .fold(state.settings.topBar) { b, p -> b.withApp(p, false) }
                                    if (bar.apps.size >= TopBarLayout.MAX_APPS)
                                        android.widget.Toast.makeText(context, R.string.top_bar_limit, android.widget.Toast.LENGTH_LONG).show()
                                    else viewModel.setTopBar(bar.withApp(app.packageName, true))
                                }.compact(),
                                // An input tile is not an app: no icon, info or uninstall.
                                if (app.isInput) null else MenuAction(R.string.menu_change_icon, R.drawable.ic_menu_image) {
                                    iconEdited = app.packageName
                                    settingsStack = listOf(SettingsRoute.AppIcon(app.packageName))
                                }.compact(),
                                if (app.isInput) null else MenuAction(R.string.menu_info, R.drawable.ic_menu_info) { system.openAppInfo(app.packageName) },
                                if (app.isInput || !system.installedFromPlay(app.packageName)) null
                                    else MenuAction(R.string.menu_play_store, R.drawable.ic_menu_play_store) { system.openPlayStore(app.packageName) },
                                if (app.isInput) null else MenuAction(R.string.menu_uninstall, R.drawable.ic_menu_uninstall) { system.uninstall(app.packageName) },
                            )
                        },
                        onMove = viewModel::moveBy,
                        onDrop = { viewModel.endMove(save = true) },
                    )
                }
                // An open folder: its apps in a row right under the folder's grid row.
                val openIndex = if (openFolder == null) -1 else state.apps.indexOfFirst { it.folderId == openFolder }
                val splitAt = if (openIndex >= 0) minOf(state.apps.size, (openIndex / columns + 1) * columns) else state.apps.size
                itemsIndexed(state.apps.take(splitAt), key = { _, app -> app.packageName }) { index, app -> appCell(index, app) }
                if (openIndex >= 0) fullWidth("folder-open") {
                    val shownFolder = state.apps[openIndex]
                    // While moving, the folder's apps in the temporary order.
                    val folder = folderMove?.let { (_, order) ->
                        val byPkg = shownFolder.folderApps.orEmpty().associateBy { it.packageName }
                        shownFolder.copy(folderApps = order.mapNotNull { byPkg[it] })
                    } ?: shownFolder
                    FolderRow(
                        folder = folder,
                        columns = columns,
                        gap = if (round) Gap else bannerGap,
                        rowGap = if (round && names == AppNames.NEVER) Gap else BannerRowGap,
                        // "+" at the end of the open folder: pick more apps for it.
                        addTile = if (folderMove != null) null else { modifier ->
                            val open = { shownFolder.folderId?.let { editFolder(it) }; Unit }
                            val addColor = Color(0xFFB4BCC4).copy(alpha = 0.10f)
                            val plus: @Composable BoxScope.() -> Unit = {
                                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.folder_add_apps), tint = Color.White,
                                    modifier = Modifier.align(Alignment.Center).size(36.dp))
                            }
                            Box(modifier) {
                                if (round) RoundTileCard(onClick = open, onLongClick = open, containerColor = addColor, shape = if (square) RoundedCornerShape(22) else CircleShape, content = plus)
                                else TileCard(onClick = open, onLongClick = open, containerColor = addColor, content = plus)
                            }
                        },
                    ) { index, app, modifier ->
                        AppTile(
                            app = app,
                            moving = folderMove?.first == app.packageName,
                            menuOpen = menuFor == app.packageName,
                            index = index,
                            round = round,
                            square = square,
                            names = names,
                            columns = columns,
                            modifier = modifier.focusRequester(tileFocus.getOrPut(app.packageName) { FocusRequester() }),
                            onLaunch = { onLaunch(app) },
                            onOpenMenu = { menuFor = app.packageName },
                            onCloseMenu = { menuFor = null },
                            menuActions = {
                                listOfNotNull(
                                    MenuAction(R.string.menu_move, R.drawable.ic_menu_move) {
                                        folderMove = app.packageName to folder.folderApps.orEmpty().map { it.packageName }
                                    }.compact(),
                                    MenuAction(R.string.menu_remove_from_folder, R.drawable.ic_menu_remove) {
                                        // The last one: the folder goes away, focus goes to the app back in the grid.
                                        if (folder.folderApps.orEmpty().size == 1) openFolder = null
                                        viewModel.removeFromFolder(app.packageName)
                                    }.compact(),
                                    MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) {
                                        // Hiding the last one empties the folder: it goes away.
                                        if (folder.folderApps.orEmpty().size == 1) openFolder = null
                                        viewModel.setVisible(app, false)
                                    }.compact(),
                                    if (app.isInput) null else MenuAction(R.string.menu_change_icon, R.drawable.ic_menu_image) {
                                        iconEdited = app.packageName
                                        settingsStack = listOf(SettingsRoute.AppIcon(app.packageName))
                                    }.compact(),
                                    if (app.isInput) null else MenuAction(R.string.menu_info, R.drawable.ic_menu_info) { system.openAppInfo(app.packageName) },
                                    if (app.isInput || !system.installedFromPlay(app.packageName)) null
                                        else MenuAction(R.string.menu_play_store, R.drawable.ic_menu_play_store) { system.openPlayStore(app.packageName) },
                                    if (app.isInput) null else MenuAction(R.string.menu_uninstall, R.drawable.ic_menu_uninstall) { system.uninstall(app.packageName) },
                                )
                            },
                            onMove = { delta ->
                                folderMove = folderMove?.let { (pkg, order) -> pkg to moveItem(order, pkg, delta) }
                            },
                            onDrop = {
                                folderMove?.let { (_, order) -> shownFolder.folderId?.let { viewModel.setFolderOrder(it, order) } }
                                folderMove = null
                            },
                        )
                    }
                }
                itemsIndexed(state.apps.drop(splitAt), key = { _, app -> app.packageName }) { i, app -> appCell(i + splitAt, app) }

                if (showAdd) item(key = "add") {
                    // Same frosted, see-through grey as the top-bar pills (was solid blue).
                    val addColor = Color(0xFFB4BCC4).copy(alpha = 0.10f)
                    val tile: @Composable (@Composable BoxScope.() -> Unit) -> Unit = { content ->
                        val open = { addRevealed = false; settingsStack = listOf(SettingsRoute.Main, SettingsRoute.Apps) }
                        val menu = { addMenu = true }
                        if (round) RoundTileCard(onClick = open, onLongClick = menu, containerColor = addColor, shape = if (square) RoundedCornerShape(22) else CircleShape, content = content)
                        else TileCard(onClick = open, onLongClick = menu, containerColor = addColor, content = content)
                    }
                    val addCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
                    // Long press: the other ways to show the tile, so it can be tucked away right here.
                    if (addMenu) AppMenu(
                        actions = buildList {
                            if (addTile != AddTile.ON_RIGHT) add(MenuAction(R.string.add_tile_on_right, R.drawable.ic_chevron_right) {
                                viewModel.setAddTile(AddTile.ON_RIGHT)
                                // The tile leaves the grid with focus on it.
                                focusHome()
                            })
                            if (addTile != AddTile.HIDDEN) add(MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) {
                                viewModel.setAddTile(AddTile.HIDDEN)
                                focusHome()
                            })
                            if (addTile != AddTile.SHOWN) add(MenuAction(R.string.add_tile_always_show, R.drawable.ic_add) { viewModel.setAddTile(AddTile.SHOWN) })
                        },
                        title = stringResource(R.string.add_tile),
                        anchor = remember { addCoords[0]?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero },
                        anchorShape = if (square) RoundedCornerShape(22) else if (round) CircleShape else RoundedCornerShape(6.dp),
                        onDismiss = {
                            addMenu = false
                            runCatching { addFocus.requestFocus() }
                        },
                    ) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF2A3038)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }
                    // On demand, it goes away again once focus leaves it (the first callback, before it is focused, is skipped).
                    var addHadFocus by remember { mutableStateOf(false) }
                    Box(Modifier.focusRequester(addFocus).onGloballyPositioned { addCoords[0] = it }.onPreviewKeyEvent { e ->
                        // The grid's end: Right goes nowhere, Left back to the last app (also from a new row).
                        if (e.type != KeyEventType.KeyDown || addMenu) return@onPreviewKeyEvent false
                        when (e.key) {
                            endKey -> { if (e.nativeKeyEvent.repeatCount == 0) rightEdgeAction(); true }
                            startKey -> state.apps.lastOrNull()?.let { runCatching { tileFocus[it.packageName]?.requestFocus() == true }.getOrDefault(false) } ?: false
                            else -> false
                        }
                    }.onFocusChanged {
                        if (it.hasFocus) addHadFocus = true
                        // The menu takes focus while open: that is not leaving the tile.
                        else if (addHadFocus && addTile == AddTile.ON_RIGHT && !addMenu) addRevealed = false
                    }) {
                    tile {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.tile_add_app),
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.Center).size(36.dp),
                        )
                    }
                    }
                }

                }
                val rowsBlock: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit = {
                if (!state.loading && state.settings.rowsEnabled && !state.channelsPermission) {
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
                                    focusedContentColor = Color(0xFF0B2E40),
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
                        // Suggestions first: the first row takes the initial focus instead of the first app.
                        Box(
                            // Below the apps, the focused banner's name needs room above the first row's title.
                            Modifier.padding(top = if (!suggestionsFirst && index == 0 && !round) LabelRoom else 0.dp)
                            // From the rows into the apps: Up lands on the first app of the grid's last line,
                            // Down (suggestions first) on the first app.
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown || state.movingRow != null || programMenu != null || openFolder != null) return@onPreviewKeyEvent false
                                if (state.apps.isEmpty()) return@onPreviewKeyEvent false
                                when {
                                    !suggestionsFirst && index == 0 && e.key == Key.DirectionUp -> {
                                        val addShown = state.settings.addTile == AddTile.SHOWN || (state.settings.addTile == AddTile.ON_RIGHT && addRevealed)
                                        val total = state.apps.size + if (addShown) 1 else 0
                                        val start = (total - 1) / columns * columns
                                        val target = if (start >= state.apps.size) addFocus else tileFocus[state.apps[start].packageName]
                                        runCatching { target?.requestFocus() == true }.getOrDefault(false)
                                    }
                                    suggestionsFirst && index == state.rows.lastIndex && e.key == Key.DirectionDown ->
                                        runCatching { firstTile.requestFocus() }.getOrDefault(false)
                                    else -> false
                                }
                            }.then(
                            if (suggestionsFirst && index == 0) Modifier.focusRequester(firstRow).focusGroup().onFocusChanged { f ->
                                // Suggestions first: back on the first row, the spotlight comes back into view.
                                if (f.hasFocus && hasFeatured && gridState.firstVisibleItemIndex > 0) scope.launch { gridState.animateScrollToItem(0) }
                            } else Modifier),
                        ) {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides tvSpec) {
                        ChannelRow(
                            row = row,
                            index = index,
                            moving = state.movingRow == row.key,
                            openMenu = programMenu?.takeIf { it.first == row.key }?.second,
                            onOpen = onOpenProgram,
                            onOpenMenu = { programMenu = row.key to it.id },
                            onCloseMenu = { programMenu = null },
                            menuActions = { program ->
                                // No Open: OK on the card already opens it.
                                listOf(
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
                            showTitle = state.settings.cardTitles,
                            onStartMove = { viewModel.startRowMove(row.key) },
                            onHideProgram = if (row.key == ChannelRepository.WATCH_NEXT_KEY) viewModel::hideProgram else null,
                            firstCardFocus = if (index == 0) firstSuggestion else null,
                            onHideRow = {
                                scope.launch {
                                    withFrameNanos { }
                                    if (!focusManager.moveFocus(FocusDirection.Down)) focusManager.moveFocus(FocusDirection.Up)
                                    viewModel.setRowVisible(row, false)
                                }
                            },
                        )
                        }
                        }
                    }
                }
                }
                if (suggestionsFirst) { rowsBlock(); appsBlock() } else { appsBlock(); rowsBlock() }
            }
            }
        }

        if (state.movingPackage != null || state.movingRow != null || topBarMoving != null || topBarAppMoving || folderMove != null) {
            Text(
                text = stringResource(when {
                    topBarMoving != null || topBarAppMoving -> R.string.topbar_move_hint
                    state.movingRow != null -> R.string.row_move_hint
                    else -> R.string.move_hint
                }),
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50))
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        naming?.let { (id, name) ->
            FolderNameDialog(
                initial = name,
                onSave = { viewModel.renameFolder(id, it) },
                onDismiss = {
                    naming = null
                    // A new folder: back to where its app was; a renamed one: back to the folder.
                    val back = namingReturn?.let { state.apps.getOrNull(it.coerceAtMost(state.apps.lastIndex))?.packageName }
                    namingReturn = null
                    runCatching { tileFocus[back ?: (FOLDER_PREFIX + id)]?.requestFocus() }
                },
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
                onPickIconImage = onPickIconImage,
            )
        }
    }
    }
}

/**
 * The focused app's name under its tile: at most [FOCUS_LABEL_MAX_TILES] tiles wide, centered on the
 * tile but shifted back inside the grid on the first and last columns (it went off screen there).
 */
private fun Modifier.focusLabelBounds(column: Int, columns: Int) = layout { measurable, constraints ->
    val tile = constraints.maxWidth
    val max = (tile * FOCUS_LABEL_MAX_TILES).toInt()
    val p = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = max))
    layout(tile, p.height) {
        val centered = (tile - p.width) / 2
        val x = when {
            p.width <= tile -> centered
            column == 0 -> 0
            column == columns - 1 -> tile - p.width
            else -> centered
        }
        p.placeRelative(x, 0)
    }
}

private const val FOCUS_LABEL_MAX_TILES = 1.9f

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
    round: Boolean,
    square: Boolean,
    names: AppNames,
    columns: Int,
    modifier: Modifier,
    onLaunch: () -> Unit,
    onOpenMenu: () -> Unit,
    onCloseMenu: () -> Unit,
    menuActions: () -> List<MenuAction>,
    onMove: (Int) -> Unit,
    onDrop: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    // Plain holder (not state): written on every layout pass while scrolling, read only when the menu opens.
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(moving, index) {
        if (moving) {
            runCatching { focus.requestFocus() }
            bringIntoView.bringIntoView()
        }
    }

    val card: @Composable (Modifier, @Composable BoxScope.() -> Unit) -> Unit = { m, content ->
        if (round) RoundTileCard(onClick = { if (!moving) onLaunch() }, onLongClick = { if (!moving) onOpenMenu() }, lifted = moving, modifier = m,
            shape = if (square) RoundedCornerShape(22) else CircleShape, content = content)
        else TileCard(onClick = { if (!moving) onLaunch() }, onLongClick = { if (!moving) onOpenMenu() }, lifted = moving, modifier = m, content = content)
    }
    val content: @Composable () -> Unit = {
        if (app.isFolder) FolderContent(app, round, square, columns)
        else if (round) RoundAppContent(app, square, columns) else AppTileContent(app)
    }
    var focused by remember { mutableStateOf(false) }
    Box(modifier) {
        card(
            Modifier
                .onFocusChanged { focused = it.isFocused }
                .focusRequester(focus)
                .onGloballyPositioned { coords[0] = it }
                .bringIntoViewRequester(bringIntoView)
                .onPreviewKeyEvent { event ->
                    if (!moving) return@onPreviewKeyEvent false
                    val down = event.type == KeyEventType.KeyDown
                    when (event.key) {
                        Key.DirectionLeft -> { if (down) onMove(-1); true }
                        Key.DirectionRight -> { if (down) onMove(1); true }
                        Key.DirectionUp -> { if (down) onMove(-columns); true }
                        Key.DirectionDown -> { if (down) onMove(columns); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> {
                            if (event.type == KeyEventType.KeyUp) onDrop()
                            true
                        }
                        else -> false
                    }
                },
        ) {
            content()
        }
        // The name under the card: on focus (like Google TV's Favorite Apps), always, or never.
        // Always composed, shown through the layer's alpha: a focus move changes no composition.
        if (names != AppNames.NEVER && !menuOpen) Text(
            app.label,
            fontSize = 13.sp,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            // Always shown: each name keeps to its own column (cut with …) so neighbors never overlap.
            // On focus: up to two tiles wide (cut with …), and kept inside the grid on the edge columns.
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (names == AppNames.ALWAYS) Modifier.fillMaxWidth().wrapContentHeight(unbounded = true)
                    else Modifier.focusLabelBounds(index % columns, columns))
                .offset(y = if (round) 22.dp else 24.dp)
                .zIndex(1f)
                .graphicsLayer { alpha = if (focused || names == AppNames.ALWAYS) 1f else 0f },
        )
        if (menuOpen) {
            AppMenu(
                actions = remember { menuActions() },
                title = app.label,
                anchor = remember { coords[0]?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero },
                anchorShape = if (square) RoundedCornerShape(22) else if (round) CircleShape else RoundedCornerShape(6.dp),
                onDismiss = {
                    onCloseMenu()
                    runCatching { focus.requestFocus() }
                },
            ) { content() }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/**
 * The wallpaper, or the spotlight's art in its place, plus the rotation: rotates like Google TV's,
 * but only after 10 s without a key press (never while the user navigates), and stops after
 * 5 minutes idle so a still home screen draws no frames. Also paused when scrolled off screen,
 * focused or in settings. Its own composable so the index and key presses it reads stay here.
 */
@Composable
private fun FeaturedBackdrop(
    settings: app.fugueti.launcher.tv.data.LauncherSettings,
    customFile: java.io.File,
    featured: List<app.fugueti.launcher.tv.data.Featured>,
    index: androidx.compose.runtime.MutableIntState,
    lastInput: androidx.compose.runtime.IntState,
    heroFocused: androidx.compose.runtime.State<Boolean>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    settingsOpen: Boolean,
) {
    // "Off screen" = its item scrolled out; focusing the apps nudges the grid a few dp, which
    // must not stop the rotation.
    val heroOffScreen by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
    // A plugin's art (title, synopsis, logos baked in) darkens as soon as the rows move up into it.
    val pluginCovered by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > PLUGIN_DIM_SCROLL_PX }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(featured.size, heroOffScreen, heroFocused.value, settingsOpen, lifecycle) {
        if (featured.size < 2 || heroOffScreen || heroFocused.value || settingsOpen) return@LaunchedEffect
        // Only while the home screen is in front: rotating behind another app switched the item
        // (new art decoded, a fade out and in, new text laid out) right as the user came back.
        // Back on the screen, the next rotation is 10 s away again.
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            // Key presses read here, in the effect: as a key of the effect they recomposed this
            // composable (and the wallpaper) on every press.
            snapshotFlow { lastInput.intValue }.collectLatest {
                repeat(FEATURED_IDLE_ROTATIONS) {
                    delay(10_000)
                    index.intValue = (index.intValue + 1) % featured.size
                }
            }
        }
    }
    val current = featured.getOrNull(index.intValue % featured.size.coerceAtLeast(1))
    val context = androidx.compose.ui.platform.LocalContext.current
    val lowRam = remember(context) { (context.applicationContext as app.fugueti.launcher.tv.FuguetiApp).lowRam }
    // Black fade under the art: a blue one washed the thumbnails out; black keeps them deep.
    val fadeColor = Color.Black
    // The shown art and the next one stay decoded (shading baked in), so a rotation only swaps
    // bitmaps: the next is prepared during the 10 s before its turn, not while it fades in.
    // Two at a time, not all three: 8 MB each at 1080p ARGB.
    val artCache = remember { mutableMapOf<String, androidx.compose.ui.graphics.ImageBitmap>() }
    val nextBackground = if (featured.size > 1) featured[(index.intValue + 1) % featured.size].background else null
    val art by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, current?.background, nextBackground) {
        suspend fun decoded(file: java.io.File) =
            artCache[file.path] ?: loadFeaturedArt(file, fadeColor, lowRam)?.also { artCache[file.path] = it }
        value = current?.background?.let { decoded(it) }
        nextBackground?.let { decoded(it) }
        artCache.keys.retainAll(setOfNotNull(current?.background?.path, nextBackground?.path))
    }
    // Scrolled down to the rows, the art fades back to the wallpaper (posters on a plain background).
    Wallpaper(settings, customFile, featuredArt = if (current != null && !heroOffScreen) art else null, dimPlugin = pluginCovered)
}

/** Spotlight rotations after the last key press: 30 × 10 s = 5 minutes, then it holds still. */
private const val FEATURED_IDLE_ROTATIONS = 30

/** No scroll for an item already fully on screen; otherwise [fallback] (the TV pivot). */
@OptIn(ExperimentalFoundationApi::class)
private class KeepVisibleSpec(private val fallback: BringIntoViewSpec) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (offset >= 0f && offset + size <= containerSize) 0f else fallback.calculateScrollDistance(offset, size, containerSize)
}

/** Empty space where a plugin wallpaper's title art shows (Sofadrop's "Centre left" text fits above the apps). */
private val PluginGap = 270.dp
/** Round and square tiles are taller than banners: less gap, so the focused name stays on screen. */
private val PluginGapRound = PluginGap - 36.dp

/** Rows moved up this far (px) over a plugin's art: it darkens. Focusing the first apps nudges the grid less. */
private const val PLUGIN_DIM_SCROLL_PX = 48
