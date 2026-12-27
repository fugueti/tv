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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.MaterialTheme
import app.fugueti.launcher.tv.ui.theme.FuguetiCard
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.appGrid
import app.fugueti.launcher.tv.data.RightEdge
import app.fugueti.launcher.tv.data.TvProgram
import app.fugueti.launcher.tv.system.SystemActions
import app.fugueti.launcher.tv.ui.components.AppTileContent
import app.fugueti.launcher.tv.ui.components.LocalTileAlpha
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
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.data.cardScale
import app.fugueti.launcher.tv.system.PluginWallpapers

// ~5% margins for the TV overscan safe area (960x540dp reference).
private val SafeHorizontal = 48.dp
private val AppRowGap = 30.dp
/** Room the focused app's name takes under the tile (it is drawn over the row gap). */
private val LabelRoom = 12.dp
/** Between the top bar and a line of apps right under it: its focused tile grows. */
private val LineRoom = 5.dp
/** What each gap under the apps gives back when their names are off. */
private val NoNameCut = 10.dp
/** The least gap that keeps a name clear of the tile under it. */
private val NameLine = 26.dp
/** How far a name is from its tile, past the tile's zoom (less when the lines are closer together). */
private val NameDrop = 5.dp
/** The same in one line, where there is room for the look of the suggestions' titles... */
private val LineNameDrop = 10.dp
/** ...and what the first row moves down for it. */
private val LineNameRoom = 2.dp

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
    // Apps off (Fugueti > Apps > Show apps): for this screen there are none, and the suggestions come first.
    val fullState = state
    val appsShown = state.settings.appsShown
    @Suppress("NAME_SHADOWING")
    val state = remember(fullState) { if (appsShown) fullState else fullState.copy(apps = emptyList(), settings = fullState.settings.copy(suggestionsFirst = true)) }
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
    // Or on this one (package): the neighbor in the open folder, or the app back from it.
    var refocusOn by remember { mutableStateOf<String?>(null) }
    // Uninstall was opened for this app: if it does go away, focus moves as with Hide.
    var uninstalling by remember { mutableStateOf<Uninstalling?>(null) }
    // Move inside an open folder: the app being moved and the folder's temporary order.
    var folderMove by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var programMenu by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val firstTile = remember { FocusRequester() }
    val firstRow = remember { FocusRequester() }
    val addFocus = remember { FocusRequester() }
    val topBarFocus = remember { FocusRequester() }
    val resumeFocus = remember { FocusRequester() }
    // ◀ held on the first app: Hide, Settings and Move beside the apps.
    var appsMenu by remember { mutableStateOf(false) }
    // Bumped by HOME: the top bar closes its long-press menu.
    val homeCount = remember { mutableIntStateOf(0) }
    // The app whose icon is being changed: focus returns to it, not to the first app.
    var iconEdited by remember { mutableStateOf<String?>(null) }
    val tileFocus = remember { mutableMapOf<String, FocusRequester>() }
    val gridState = rememberLazyGridState()
    val rowKeeper = remember(gridState) { RowKeeper(gridState) }
    val scope = rememberCoroutineScope()
    // The grid item of the first app, for scrolling to an app that is off screen (set below, where
    // what comes before the apps is known). Plain holder: only read in callbacks.
    val firstAppItem = remember { IntArray(1) }
    val latest by rememberUpdatedState(state)
    // Between the grid's side margins.
    val gridWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 2 * 48f
    var addRevealed by remember { mutableStateOf(false) }
    fun addShown() = !state.loading && appsShown && (state.apps.isEmpty() || state.settings.addTile == AddTile.SHOWN || (state.settings.addTile == AddTile.ON_RIGHT && addRevealed))
    // Fugueti > Apps > Look > One line: every app is in one grid item, a list that scrolls sideways.
    val lineState = androidx.compose.foundation.lazy.rememberLazyListState()
    /** Grid item of the app at [index]; one past the last app is the "+" tile. */
    fun gridItem(index: Int): Int {
        if (latest.settings.appsOneLine && index >= 0) {
            val after = index - maxOf(1, latest.apps.size + if (addShown()) 1 else 0)
            if (after < 0) return firstAppItem[0]
            return firstAppItem[0] + 1 + after + if (openFolder != null && latest.apps.any { it.folderId == openFolder }) 1 else 0
        }
        val columns = latest.settings.let { appGrid(it.appStyle, it.appScale, gridWidth) }.columns
        val open = if (openFolder == null) -1 else latest.apps.indexOfFirst { it.folderId == openFolder }
        // The open folder is one more item, after its grid row.
        val folderRow = if (open >= 0 && index >= minOf(latest.apps.size, (open / columns + 1) * columns)) 1 else 0
        return firstAppItem[0] + index + folderRow
    }
    /** One line: brings the app (or "+") at [index] into it. True if it was already there. */
    fun showInLine(index: Int): Boolean {
        if (!latest.settings.appsOneLine || index !in 0..latest.apps.size - if (addShown()) 0 else 1) return true
        if (lineState.layoutInfo.visibleItemsInfo.any { it.index == index }) return true
        lineState.requestScrollToItem(index)
        return false
    }
    suspend fun focusApp(index: Int): Boolean {
        val app = latest.apps.getOrNull(index.coerceAtMost(latest.apps.lastIndex)) ?: return false
        showInLine(latest.apps.indexOf(app))
        return gridState.focusItem(gridItem(latest.apps.indexOf(app))) { tileFocus[app.packageName] }
    }
    /** The tile of [packageName], in the grid or in the open folder. */
    suspend fun focusApp(packageName: String): Boolean {
        val index = latest.apps.indexOfFirst { it.packageName == packageName }
        showInLine(index)
        return gridState.focusItem(if (index >= 0) gridItem(index) else -1) { tileFocus[packageName] }
    }
    // One jump at a time: a held arrow must not restart the scroll it is waiting for.
    val jump = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    /** Focus to grid position [index] (see [gridItem]), right away when it is on screen. */
    fun jumpTo(index: Int, target: () -> FocusRequester?) {
        if (jump[0]?.isActive == true) return
        val item = gridItem(index)
        if (showInLine(index) && gridState.isOnScreen(item) && target().tryFocus()) return
        jump[0] = scope.launch { gridState.focusItem(item, target) }
    }
    fun jumpToApp(index: Int) = jumpTo(index) { latest.apps.getOrNull(index)?.let { tileFocus[it.packageName] } }
    // Apps that left the grid drop their requester.
    LaunchedEffect(state.apps) {
        // Apps inside folders keep theirs (the open folder's tiles use them).
        val shown = state.apps.flatMapTo(HashSet()) { listOf(it.packageName) + it.folderApps.orEmpty().map { a -> a.packageName } }
        tileFocus.keys.retainAll(shown)
        // The open folder lost its last app.
        if (openFolder != null && state.apps.none { it.folderId == openFolder }) openFolder = null
        uninstalling?.takeIf { it.packageName !in shown }?.let {
            uninstalling = null
            if (it.neighbor != null && it.neighbor in shown) refocusOn = it.neighbor else refocusAt = it.index
        }
        val at = refocusAt
        val on = refocusOn
        if (at == null && on == null) return@LaunchedEffect
        withFrameNanos { }
        if (on == null || !focusApp(on)) at?.let { focusApp(it) }
        refocusAt = null
        refocusOn = null
    }
    // One line: a cancelled move puts the app back where it was, maybe off screen. The line goes with it.
    val lastMoving = remember { arrayOfNulls<String>(1) }
    LaunchedEffect(state.movingPackage) {
        val ended = lastMoving[0]
        lastMoving[0] = state.movingPackage
        if (ended == null || state.movingPackage != null || !latest.settings.appsOneLine) return@LaunchedEffect
        withFrameNanos { }
        focusApp(ended)
    }
    var topBarAppMoving by remember { mutableStateOf(false) }
    var topBarMoving by remember { mutableStateOf<app.fugueti.launcher.tv.data.TopBarItem?>(null) }
    // The bar as it was when a move began: Home cancels the move like it does for apps and rows.
    var topBarMoveStart by remember { mutableStateOf<app.fugueti.launcher.tv.data.TopBarLayout?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    val suggestionsFirst = state.settings.suggestionsFirst && state.rows.isNotEmpty()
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
    // Each suggestion row's list and cards, by row key.
    val rowFocus = remember { mutableMapOf<String, RowFocus>() }
    LaunchedEffect(state.rows) { rowFocus.keys.retainAll(state.rows.mapTo(HashSet()) { it.key }) }
    /** First or [last] card of the suggestion row at [index]. */
    fun jumpToRow(index: Int, last: Boolean = false) {
        val row = state.rows.getOrNull(index) ?: return
        // Above the "Apps" title, or after the last app and the "+".
        val offset = if (suggestionsFirst) -1 - state.rows.size else state.apps.size + if (addShown()) 1 else 0
        jumpTo(offset + index) { rowFocus[row.key]?.edge(row, last) }
    }
    /** The last app, or the "+" after it. */
    fun jumpToAppsEnd() { if (!appsShown) topBarFocus.tryFocus() else if (addShown()) jumpTo(state.apps.size) { addFocus } else jumpToApp(state.apps.lastIndex) }
    // The suggestion row with the focus, and its place.
    val heldRow = remember { HeldRow() }
    LaunchedEffect(state.rows) {
        val menu = programMenu
        val gone = (heldRow.key ?: menu?.first)?.takeIf { key -> state.rows.none { it.key == key } }
        // The app took away the card whose menu was open: the menu went with it, so it no longer counts as
        // open (▲ from the first row and the left edge action wait for menus to close).
        if (menu != null && state.rows.none { r -> r.key == menu.first && r.programs.any { it.id == menu.second } }) programMenu = null
        if (gone == null) return@LaunchedEffect
        // The app took away the whole row under the focus: on to the one that takes its place.
        withFrameNanos { }
        if (heldRow.key == gone) heldRow.key = null
        if (state.rows.isEmpty()) jumpToAppsEnd() else jumpToRow(heldRow.at.coerceAtMost(state.rows.lastIndex))
    }
    // Right at the end of the apps (Fugueti > Apps > Tiles & arrow keys). A fresh press only, so a
    // held Right stops at the end instead of looping around.
    fun rightEdgeAction() {
        when (state.settings.rightEdge) {
            RightEdge.NOTHING -> Unit
            RightEdge.LOOP -> jumpToApp(0)
            RightEdge.FIRST_SUGGESTION -> jumpToRow(0)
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
            focusApp(edited)
        }
        snapshotFlow { homeFocusRequests.intValue }.filter { it > 0 }.drop(if (back) 1 else 0).collectLatest {
            withFrameNanos { }
            // Settings may have been opened from the end of a long grid: the first tile is not
            // composed there and could not take focus.
            gridState.scrollToItem(0)
            if (!focusRow) showInLine(0)
            val shown = latest.settings.appsShown
            val focused = gridState.focusItem(-1) { if (focusRow) firstRow else if (!shown) resumeFocus else if (latest.apps.isEmpty()) addFocus else firstTile }
            // Neither apps, rows nor spotlight.
            if (!focused && !shown) topBarFocus.tryFocus()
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
            appsMenu = false
            openFolder = null
            naming = null
            folderMove = null
            homeCount.intValue++
            iconEdited = null
            if (topBarMoving != null) topBarMoveStart?.let(viewModel::setTopBar)
            topBarMoving = null
            viewModel.endMove(save = false)
            viewModel.endRowMove(save = false)
            gridState.scrollToItem(0)
            focusHome()
        }
    }
    val homeReady = !state.loading && (!appsShown || state.apps.isNotEmpty())
    LaunchedEffect(homeReady, appsShown) { if (homeReady) focusHome() }
    // Moved above or below the suggestions from the quick menu: the focus goes with the apps.
    val appsMoved = remember { booleanArrayOf(false) }
    LaunchedEffect(suggestionsFirst) {
        if (!appsMoved[0]) return@LaunchedEffect
        appsMoved[0] = false
        if (!suggestionsFirst) { focusHome(); return@LaunchedEffect }
        // Laid out in the new order first: the focused app is kept, off screen, and would not scroll by itself.
        repeat(2) { withFrameNanos { } }
        gridState.animateScrollToItem(gridItem(0), -gridState.layoutInfo.viewportSize.height / 2)
        focusApp(0)
    }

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
    val gridScrolled by rememberScrollFlag(gridState) { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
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
    // ◀ went down on the first app and is still held.
    val startHeld = remember { booleanArrayOf(false) }
    val idle = settingsStack.isEmpty() && menuFor == null && programMenu == null &&
        state.movingPackage == null && state.movingRow == null && topBarMoving == null
    // Folders and the spotlight's pill take the top bar's look (Fugueti > Top bar > Look: color and opacity).
    val topBarLook = state.settings.topBar
    CompositionLocalProvider(LocalPillColor provides Color(topBarLook.tint.rgb).copy(alpha = topBarLook.alpha)) {
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) { lastInput.intValue++ }; false }
        .onKeyEvent { e ->
            if (leftEdge == LeftEdge.NOTHING || leftEdge == LeftEdge.MENU || !idle || e.key != startKey) return@onKeyEvent false
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            // Held Left keeps scrolling the row; only a fresh press at the edge runs the action.
            val moved = focusManager.moveFocus(if (rtl) FocusDirection.Right else FocusDirection.Left)
            if (!moved && e.nativeKeyEvent.repeatCount == 0) when (leftEdge) {
                LeftEdge.SCREENSAVER -> system.startScreensaver()
                LeftEdge.SLEEP -> system.openSleepTimer()
                LeftEdge.INPUTS -> system.openInputs()
                LeftEdge.SETTINGS -> system.openSettings()
                LeftEdge.NOTHING, LeftEdge.MENU -> Unit
            }
            true
        }) {
        val featuredAll by viewModel.featured.collectAsStateWithLifecycle()
        // A wallpaper plugin (Sofadrop...) draws its own title art: no spotlight, and its space stays
        // empty so the art shows between the top bar and the apps.
        val context = LocalContext.current
        val resources = LocalResources.current
        val pluginBackdrop = state.settings.wallpaperBase == WallpaperBase.PLUGIN
        // The chosen plugin was uninstalled: back to the default wallpaper (checked on every return home).
        // Watched inside the effect: read here, the lifecycle recomposed the whole screen on every return.
        val homeLifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(pluginBackdrop, state.settings.wallpaperPlugin, state.allApps, homeLifecycle) {
            if (pluginBackdrop) homeLifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (PluginWallpapers.find(context, state.settings.wallpaperPlugin) == null) viewModel.setWallpaperBase(WallpaperBase.SOLID)
            }
        }
        val pluginCurrent by PluginWallpapers.current.collectAsStateWithLifecycle()
        val pluginItem = pluginCurrent.takeIf { pluginBackdrop }
        val pluginSettled by PluginWallpapers.settled.collectAsStateWithLifecycle()
        // The ▶ names the plugin it comes from ("Open Sofadrop title").
        val pluginName by produceState<String?>(null, pluginBackdrop, state.settings.wallpaperPlugin, state.allApps) {
            value = if (pluginBackdrop) PluginWallpapers.find(context, state.settings.wallpaperPlugin)?.label else null
        }
        val featured = if (pluginBackdrop) emptyList() else featuredAll
        val featuredIndex = remember { mutableIntStateOf(0) }
        val heroFocused = remember { mutableStateOf(false) }
        // Set when a row gains focus, never on loss: an open menu holds the focus meanwhile.
        val pastFirstRow = remember { mutableStateOf(false) }
        val hasFeatured = featured.isNotEmpty()
        // Up from the first line below the spotlight: always Resume. Hidden, it waits behind that line, and
        // with small tiles and no titles the focus search took it for something lower and skipped it.
        fun upToResume(e: androidx.compose.ui.input.key.KeyEvent) = e.key == Key.DirectionUp && hasFeatured &&
            runCatching { resumeFocus.requestFocus() }.getOrDefault(false) != false
        // The spotlight comes after the channels are read, the apps before: they start where they will stay.
        val featuredSettled by viewModel.featuredSettled.collectAsStateWithLifecycle()
        val heroPlace = hasFeatured || (!featuredSettled && !pluginBackdrop && state.settings.rowsEnabled && state.settings.featuredEnabled)
        // What the grid shows before the first app, item by item (same conditions as below).
        val permissionCard = !state.loading && state.settings.rowsEnabled && !state.channelsPermission
        // Allowed: the card goes away with the focus, and the next key would land on the top bar.
        val cardShown = remember { mutableStateOf(false) }
        LaunchedEffect(permissionCard) {
            if (cardShown.value && !permissionCard && settingsStack.isEmpty()) focusHome()
            cardShown.value = permissionCard
        }
        SideEffect {
            val noApps = !state.loading && appsShown && state.apps.isEmpty()
            firstAppItem[0] = 1 + // the "Apps" title
                (if (pluginBackdrop) 1 else 0) + (if (heroPlace) 1 else 0) + (if (noApps) 1 else 0) +
                if (!suggestionsFirst) 0
                else (if (heroPlace) 0 else 1) + (if (permissionCard) 1 else 0) + state.rows.size
        }
        // The highlight arrives after the grid: the grid keeps "Apps" first and would leave it above
        // the screen. Scroll it in when the user is still at the top.
        LaunchedEffect(heroPlace) {
            if (heroPlace && gridState.firstVisibleItemIndex <= 2 && settingsStack.isEmpty()) {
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
            pastFirstRow = pastFirstRow,
        )

        // Card scale of each row, by its key in the grid.
        val rowScales = remember(state.rows, state.settings.cardSize, state.settings.posterSize) {
            state.rows.associate { "row:${it.key}" to state.settings.cardScale(it) }
        }
        val lightNow = remember { arrayOfNulls<SectionLight>(1) }
        val light = remember(state.settings.dimUnfocused) {
            SectionLight(scope, lightNow[0]?.section ?: APPS_SECTION, state.settings.dimUnfocused).also { lightNow[0] = it }
        }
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
                scrolled = { gridScrolled },
                apps = state.settings.topBar.apps.mapNotNull { pkg -> state.allApps.firstOrNull { it.packageName == pkg } },
                onLaunchApp = onLaunch,
                onAppMoving = { topBarAppMoving = it },
                // Above the grid: a large clock hangs below the bar and the scrolled grid clipped it.
                modifier = Modifier.zIndex(1f).padding(start = SafeHorizontal, end = SafeHorizontal, top = 12.dp)
                    .focusRequester(topBarFocus).focusGroup()
                    .onFocusChanged { if (it.hasFocus) light.focus("top-bar") },
            )
            }

            // "round" = an icon style (Round or Square); Square only changes the outline.
            val round = state.settings.appStyle != AppStyle.BANNER
            val square = state.settings.appStyle == AppStyle.SQUARE
            val names = state.settings.appNames
            val grid = remember(state.settings.appStyle, state.settings.appScale, gridWidth) { appGrid(state.settings.appStyle, state.settings.appScale, gridWidth) }
            val columns = grid.columns
            val tileWidth = grid.tile.dp
            val tileGap = grid.gap.dp
            // The last column's cell takes what is left of the line: its tile keeps the size of the others.
            val appsLit = Modifier.section(light, APPS_SECTION, state.settings.appTransparency.alpha)
            val tileCell = Modifier.wrapContentWidth(Alignment.Start).width(tileWidth).then(appsLit)
            val textScale = state.settings.textScale / 100f
            val rowTitles = state.settings.rowTitles
            // What the rows' title line adds to (or takes from) their usual height.
            val titleGrowth = if (rowTitles) homeLineGrowth(textScale) else -TitleLine
            // Android TV's default scrolls every focus change to a pivot ~30 % down the screen, so
            // moving along the first app row slid the spotlight under the top bar. Here a fully
            // visible item does not scroll; the rest (and the rows' posters) keep the TV behavior.
            val tvSpec = LocalBringIntoViewSpec.current
            val density = androidx.compose.ui.platform.LocalDensity.current
            val topCut = { clockBottom.floatValue - gridTop.floatValue }
            val heroSlack = with(density) { HeroSlack.toPx() }
            val softScroll by rememberUpdatedState { hasFeatured && gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= heroSlack }
            fun scaleAt(index: Int) = state.rows.getOrNull(index)?.let { rowScales["row:${it.key}"] } ?: 1f
            val aboveRow by rememberUpdatedState { index: Int, rowTop: Float? ->
                val info = gridState.layoutInfo
                fun top(key: String) = info.visibleItemsInfo.firstOrNull { it.key == key }?.offset?.y?.toFloat()
                val y = when {
                    index > 0 -> top("row:${state.rows.getOrNull(index - 1)?.key}")
                        // Coming up, it is not laid out yet; rows differ only in the size of their cards.
                        ?: info.visibleItemsInfo.firstOrNull { it.key == "row:${state.rows.getOrNull(index)?.key}" }?.let { it.offset.y - it.size.height - info.mainAxisItemSpacing -
                            with(density) { (CardHeight * (scaleAt(index - 1) - scaleAt(index))).toPx() } }
                        // ▼▼ ahead of the scroll: both are kept composed below the screen, where the grid does not list them.
                        ?: rowKeeper.height("row:${state.rows.getOrNull(index - 1)?.key}")?.let { h -> rowTop?.minus(info.beforeContentPadding + h + info.mainAxisItemSpacing) }
                    suggestionsFirst -> null
                    else -> top("header")
                }
                y?.let { it - maxOf(0f, topCut() - info.beforeContentPadding) }
            }
            val underBar by rememberUpdatedState { index: Int ->
                if (maxOf(scaleAt(index), scaleAt(index - 1)) > 1f || textScale > 1f) maxOf(gridState.layoutInfo.beforeContentPadding.toFloat(), topCut()) else null
            }
            // The first row's title has the focused app's name above it, inside its item.
            val firstTitleRoom = if (!suggestionsFirst && names != AppNames.NEVER) with(density) { firstRowRoom(state.settings).toPx() } else 0f
            val offScreenRow by rememberUpdatedState { index: Int ->
                rowKeeper.offScreenTop(index, state.rows.map { "row:${it.key}" })?.let { it + gridState.layoutInfo.beforeContentPadding + if (index == 0) firstTitleRoom else 0f }
            }
            val rowScroll = remember(tvSpec, gridState) {
                RowScroll(
                    scope, gridState, tvSpec, { gridTop.floatValue },
                    above = { index, rowTop -> aboveRow(index, rowTop) },
                    underBar = { index -> underBar(index) },
                    offScreen = { index -> offScreenRow(index) },
                    screen = { rowKeeper.screen },
                    soft = { softScroll() },
                )
            }
            CompositionLocalProvider(
                LocalBringIntoViewSpec provides remember(tvSpec, density, textScale) { with(density) { KeepVisibleSpec(tvSpec, (NameRoom + homeLineGrowth(textScale).coerceAtLeast(0.dp)).toPx(), TileMax.toPx()) } },
                app.fugueti.launcher.tv.ui.components.LocalTileAlpha provides state.settings.appTransparency.alpha,
                app.fugueti.launcher.tv.ui.components.LocalTileZoom provides if (grid.largeBanners) 1.12f else 1.2f,
                app.fugueti.launcher.tv.ui.components.LocalTileInner provides grid.inner,
                LocalHomeTextScale provides textScale,
            ) {
            // Larger names take more of the gap under the tiles they are drawn over; without names it closes up.
            val namesShown = names != AppNames.NEVER
            val nameGrowth = if (namesShown) homeLineGrowth(textScale).coerceAtLeast(0.dp) else 0.dp
            val appSpacing = state.settings.appRowSpacing / 100f
            // Apps' row spacing: a percentage of the gap, but a name never runs into the tile below it.
            val rowGap = if (namesShown) maxOf(AppRowGap * appSpacing, NameLine) + nameGrowth else (AppRowGap - NoNameCut) * appSpacing
            val titled = titledLine(state.settings)
            // A larger app grows further over its name.
            val zoomed = grid.tile * (if (round) 1f else 9f / 16) * (if (grid.largeBanners) 0.06f else 0.1f)
            val nameDrop = if (titled) LineNameDrop + (zoomed - if (round) 7.5f else 5.5f).dp else (rowGap - nameGrowth - NameLine + 1.dp).coerceIn(0.dp, NameDrop)
            // The gap is also the one under "Apps", which stays as close to its tiles as always.
            val titleExtra = AppRowGap + nameGrowth - rowGap
            // Row spacing: a percentage of the empty space between one row and the next title. The grid's
            // own gap is shared with the apps, so the rows take the difference (at 50% they reach into it).
            val rowExtra = (AppRowGap + 10.dp) * (state.settings.rowSpacing / 100f - 1f) + AppRowGap - rowGap
            // The rows' place in the grid: after the spotlight (or its gap), or at the very end.
            val rowItems by rememberUpdatedState {
                val first = if (suggestionsFirst) 1 + (if (pluginBackdrop) 1 else 0) + (if (permissionCard) 1 else 0)
                    else gridState.layoutInfo.totalItemsCount - state.rows.size
                first until first + state.rows.size
            }
            // The apps next to the rows, when nothing else is in between.
            val appItems = if (suggestionsFirst || permissionCard || openFolder != null || !appsShown) 0
                else if (state.settings.appsOneLine) 1 else state.apps.size + if (addShown()) 1 else 0
            // With every line of apps kept, their title and the spotlight too: built again on the way up, it froze the scroll.
            val appsKept by rememberUpdatedState {
                val kept = if (state.settings.appsOneLine) appItems else appsToKeep(appItems, columns)
                if (kept > 0 && kept == appItems) kept + 2 else kept
            }
            // Next to what is kept composed off screen, ▲ and ▼ name their target: Compose would look for the
            // nearest one, and the place it has for the kept ones can be an old one (see RowKeeper.offScreenTop).
            /** How far down from its place under the top bar the line of the app at [index] is; null if unknown. */
            fun lineTop(index: Int): Float? {
                val info = gridState.layoutInfo
                val item = gridItem(index)
                val seen = info.visibleItemsInfo.filter { it.index in gridItem(0)..gridItem(maxOf(0, appItems - 1)) }
                val top = seen.firstOrNull { it.index == item }?.offset?.y
                    ?: seen.firstOrNull()?.let { it.offset.y + (item / columns - it.index / columns) * (it.size.height + info.mainAxisItemSpacing) }
                return top?.let { it - maxOf(0f, topCut() - info.beforeContentPadding) - with(density) { LineRoom.toPx() } }
            }
            /** ▲ from the app (or "+") at [index] to the one over it. False: not composed, or it takes more than that. */
            fun focusAppAbove(index: Int): Boolean {
                val to = index - columns
                if (appItems == 0 || state.settings.appsOneLine || to < 0 || jump[0]?.isActive == true) return false
                if (!tileFocus[state.apps.getOrNull(to)?.packageName].tryFocus()) return false
                // The first line brings back what is over it instead.
                if (to >= columns) rowScroll.showLine { lineTop(to) }
                return true
            }
            /** ▲ or ▼ to the first card of the suggestion row at [index]. False: as above. */
            fun focusRow(index: Int): Boolean {
                val focus = rowFocus[state.rows.getOrNull(index)?.key] ?: return false
                return rowKeeper.keeps(index) && jump[0]?.isActive != true && focus.list.firstVisibleItemIndex == 0 && focus.first.tryFocus()
            }
            LaunchedEffect(rowKeeper) { rowKeeper.run(rows = { rowItems() }, before = { appsKept() }) }
            LaunchedEffect(rowKeeper, homeLifecycle) { homeLifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { rowKeeper.onScreen() } }
            LazyVerticalGrid(
                columns = TileCells(columns, tileWidth),
                state = gridState,
                contentPadding = PaddingValues(start = SafeHorizontal, end = SafeHorizontal, top = 4.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(tileGap),
                // Room under each row for the focused app's name.
                verticalArrangement = Arrangement.spacedBy(rowGap),
                // Scrolled, tiles stop at the clock's bottom edge instead of passing under a tall clock.
                modifier = Modifier.fillMaxSize().then(rowKeeper.modifier).onGloballyPositioned { gridTop.floatValue = it.boundsInWindow().top }.drawWithContent {
                    val cut = if (gridScrolled) cleanCut(gridState.layoutInfo, clockBottom.floatValue - gridTop.floatValue, density, rowScales, titleGrowth) else 0f
                    if (cut > 0f) clipRect(top = cut) { this@drawWithContent.drawContent() } else drawContent()
                },
            ) {
                if (pluginBackdrop) fullWidth("plugin-gap") { Spacer(Modifier.height(PluginGap)) }
                // The same air above the next title in every style, so the row under the apps fits whole.
                val heroTuck = HeroBottom + rowGap + (if (suggestionsFirst) 0.dp else LabelRoom) - HeroAir +
                    // One line: the first row's cards end above the bottom of the screen, not a few dp past it.
                    (if (titled && !suggestionsFirst) LineHeroCut else 0.dp) +
                    // No title between them: the apps come up into its place.
                    if (rowTitles || suggestionsFirst) 0.dp else rowGap - LabelRoom
                // Clock and text on the same side: what hangs below the bar (large digits, date, weather)
                // moves the spotlight down just enough not to cover its logo.
                val heroTop = HeroTop + if (state.settings.topBar.clockLeft != state.settings.featuredRight) maxOf(0.dp, clockOverflow - HeroClockRoom) else 0.dp
                if (heroPlace) fullWidth("featured") {
                    if (!hasFeatured) {
                        Spacer(Modifier.height(heroTop + HeroTextHeight - heroTuck + HeroBottom))
                        return@fullWidth
                    }
                    if (appItems > 0) KeepRow(rowKeeper, -appItems - 2)
                    // The index is read here, inside the item: a rotation recomposes only this item.
                    val i = featuredIndex.intValue % featured.size
                    val current = featured[i]
                    FeaturedHero(
                        item = current,
                        index = i,
                        count = featured.size,
                        pillStyle = state.settings.topBar,
                        tuck = heroTuck,
                        atEnd = state.settings.featuredRight,
                        resumeFocus = resumeFocus,
                        onDown = { focusHome() },
                        scrolled = {
                            if (gridState.firstVisibleItemIndex > 0) Float.MAX_VALUE else gridState.firstVisibleItemScrollOffset - heroSlack
                        },
                        onOpen = { onOpenProgram(current.program) },
                        onStep = { featuredIndex.intValue = (i + it + featured.size) % featured.size },
                        onDismiss = {
                            // The last one: the spotlight goes away, so focus moves to the first app.
                            if (featured.size == 1) focusHome()
                            viewModel.dismissFeatured(current)
                        },
                        onFocus = {
                            heroFocused.value = it
                            if (it) light.focus("featured")
                            // Focusing Resume nudged the grid ~15 dp; pin it to the top instead.
                            if (it) rowScroll.toTop(animate = false)
                        },
                        modifier = Modifier.then(rowKeeper.drawLater("featured")).wholeAtTop(gridState, "featured", HeroSlack, cut = { 0f }, fadeMs = FEATURED_LEAVE_MS).padding(top = heroTop, bottom = HeroBottom),
                    )
                }

                // Suggestions first and no spotlight: the same air under the top bar the "Apps" title gets.
                if (suggestionsFirst && !heroPlace) fullWidth("top-gap") { Spacer(Modifier.height(maxOf(0.dp, clockOverflow - 26.dp))) }
                val appsBlock: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit = {
                // Nothing yet, rather than a title over an empty grid.
                if (!state.loading && appsShown) fullWidth("header") {
                    if (appItems > 0) KeepRow(rowKeeper, -appItems - 1)
                    // The "Apps" title row absorbs ~38 dp of clock/weather overhang; beyond that the
                    // grid moves down so a tall clock (large, date, details) never covers the tiles.
                    val air = if (heroPlace || suggestionsFirst) 0.dp else maxOf(20.dp, clockOverflow - 6.dp)
                    // Hidden, it still keeps the air above the apps.
                    if (!rowTitles) Spacer(Modifier.extraBelow(if (heroPlace && !suggestionsFirst) 0.dp else titleExtra).height(air)) else Text(
                        // Without the spotlight, 20 dp of air under the top bar (more if the clock overhangs).
                        // Pulled down LabelRoom: title-to-tiles matches label-to-next-row below the grid.
                        modifier = Modifier.extraBelow(titleExtra).section(light, APPS_SECTION).wholeAtBottom(gridState, rowKeeper, "header", AppsNeed).wholeAtTop(gridState, "header", TitleGive, topCut).padding(top = air)
                            .offset(y = LabelRoom),
                        text = stringResource(R.string.row_apps),
                        maxLines = 1,
                        style = homeTextStyle(15),
                        color = HomeTitleColor,
                    )
                }

                if (!state.loading && appsShown && state.apps.isEmpty()) {
                    fullWidth("empty") {
                        Text(stringResource(R.string.empty_apps), color = Color.White.copy(alpha = 0.7f))
                    }
                }

                val addTile = state.settings.addTile
                // With no apps left there is no last app to reveal it from: the tile is the only way back.
                val showAdd = !state.loading && appsShown && (state.apps.isEmpty() || addTile == AddTile.SHOWN || (addTile == AddTile.ON_RIGHT && addRevealed))
                val oneLine = state.settings.appsOneLine
                // Apps in each line: all of them, or a line of the grid.
                val perLine = if (oneLine) maxOf(1, state.apps.size + if (showAdd) 1 else 0) else columns
                val quickActions = buildList {
                    add(QuickAction(R.drawable.ic_menu_hide, R.string.menu_hide) {
                        firstTile.tryFocus()
                        appsMenu = false
                        viewModel.setAppsShown(false)
                        android.widget.Toast.makeText(context, R.string.apps_hidden, android.widget.Toast.LENGTH_LONG).show()
                    })
                    add(QuickAction(R.drawable.ic_settings, R.string.home_settings) {
                        firstTile.tryFocus()
                        appsMenu = false
                        settingsStack = listOf(SettingsRoute.Main, SettingsRoute.Apps)
                    })
                    // Only two places: over the suggestions or under them.
                    if (state.rows.isNotEmpty()) add(QuickAction(R.drawable.ic_menu_move_row, if (suggestionsFirst) R.string.quick_move_up else R.string.quick_move_down) {
                        firstTile.tryFocus()
                        appsMenu = false
                        appsMoved[0] = true
                        viewModel.setSuggestionsFirst(!suggestionsFirst)
                    })
                }
                // The first line makes room for the buttons.
                val asideBy = quickMenuWidth(quickActions.size) * if (rtl) -1 else 1
                val aside = Modifier.graphicsLayer { translationX = asideBy.toPx() }
                val appCell: @Composable (Int, InstalledApp) -> Unit = { index, app ->
                    // In one line, the grid item is the whole line (below).
                    if (!oneLine && appItems > 0) KeepRow(rowKeeper, index - appItems)
                    Box {
                    AppTile(
                        app = app,
                        moving = state.movingPackage == app.packageName,
                        menuOpen = menuFor == app.packageName,
                        index = index,
                        round = round,
                        square = square,
                        names = names,
                        columns = perLine,
                        imageColumns = grid.imageColumns,
                        settled = { rowKeeper.settled },
                        nameDrop = nameDrop,
                        titled = titled,
                        lastInLine = index == perLine - 1,
                        modifier = tileCell.then(if (appsMenu && index < perLine) aside else Modifier).then(if (index == 0) Modifier.focusRequester(firstTile) else Modifier)
                            .focusRequester(tileFocus.requesterOf(app.packageName)).then(
                            // "+" on demand: Right on the last app brings it in and focuses it.
                            if (addTile == AddTile.ON_RIGHT && index == state.apps.lastIndex) Modifier.onPreviewKeyEvent { e ->
                                if (e.key != endKey || state.movingPackage != null || menuFor != null) return@onPreviewKeyEvent false
                                // Already shown: normal focus search reaches it (or retries if the jump failed).
                                if (addRevealed) return@onPreviewKeyEvent false
                                if (e.type == KeyEventType.KeyDown && !addRevealed) {
                                    addRevealed = true
                                    // The tile opens the next grid row, usually below the screen: scroll it in, then focus it.
                                    if (oneLine) scope.launch {
                                        withFrameNanos { }
                                        lineState.animateScrollToItem(state.apps.size)
                                        runCatching { addFocus.requestFocus() }
                                    } else {
                                    val at = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == app.packageName }?.index
                                    scope.launch {
                                        withFrameNanos { }
                                        // Keep the apps above it in view: the tile lands mid-screen, not at the top.
                                        if (at != null) gridState.animateScrollToItem(at + 1, -gridState.layoutInfo.viewportSize.height / 2)
                                        runCatching { addFocus.requestFocus() }
                                    }
                                    }
                                }
                                true
                            } else Modifier,
                        ).then(
                            // Continuous: Right on a row's last app goes on to the next row's first, Left on a
                            // row's first back to the previous row's last. Right on the last app goes to "+"
                            // when it shows, else nowhere (focus search jumped to the row above).
                            Modifier.onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyUp && e.key == startKey && startHeld[0]) {
                                    startHeld[0] = false
                                    if (suggestionsFirst) jumpToRow(state.rows.lastIndex, last = true)
                                    return@onPreviewKeyEvent true
                                }
                                if (e.type != KeyEventType.KeyDown || state.movingPackage != null || menuFor != null) return@onPreviewKeyEvent false
                                if (index < perLine && !suggestionsFirst && upToResume(e)) return@onPreviewKeyEvent true
                                if (e.key == Key.DirectionUp && focusAppAbove(index)) return@onPreviewKeyEvent true
                                if (e.key == Key.DirectionDown && appItems > 0 && index / perLine == (state.apps.size - if (showAdd) 0 else 1) / perLine && focusRow(0)) return@onPreviewKeyEvent true
                                if (e.key == endKey && index == state.apps.lastIndex) {
                                    if (showAdd || addRevealed) jumpTo(index + 1) { addFocus } else if (e.nativeKeyEvent.repeatCount == 0) rightEdgeAction()
                                    return@onPreviewKeyEvent true
                                }
                                val to = when {
                                    e.key == endKey && index % perLine == perLine - 1 -> index + 1
                                    e.key == startKey && index % perLine == 0 && index > 0 -> index - 1
                                    // Held, it opens the quick menu, as in the rows.
                                    e.key == startKey && index == 0 && leftEdge == LeftEdge.MENU -> {
                                        if (e.nativeKeyEvent.repeatCount == 0) startHeld[0] = true
                                        else if (startHeld[0]) { startHeld[0] = false; appsMenu = true }
                                        return@onPreviewKeyEvent true
                                    }
                                    // Suggestions first: back to their last card, unless ◀ has a shortcut here.
                                    e.key == startKey && index == 0 && suggestionsFirst && leftEdge == LeftEdge.NOTHING -> {
                                        if (e.nativeKeyEvent.repeatCount == 0) jumpToRow(state.rows.lastIndex, last = true)
                                        return@onPreviewKeyEvent true
                                    }
                                    else -> return@onPreviewKeyEvent false
                                }
                                if (to !in state.apps.indices) return@onPreviewKeyEvent false
                                // Consumed even while it scrolls there: unconsumed, Left would run the edge shortcut.
                                jumpToApp(to)
                                true
                            },
                        ).then(
                            // Back on the first row (apps first): bring the spotlight (or the plugin's art,
                            // undimmed), or the "Apps" title and the clock's room, back into view.
                            if (index < perLine && !suggestionsFirst) Modifier.onFocusChanged { f ->
                                if (f.isFocused && (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)) {
                                    rowScroll.toTop(animate = true)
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
                                MenuAction(R.string.menu_remove_folder, R.drawable.ic_menu_remove) {
                                    openFolder = null
                                    // Its first app takes the folder's place.
                                    refocusAt = index
                                    viewModel.deleteFolder(folderId)
                                },
                            )
                            // Add to folder → the same menu again, listing the folders.
                            if (folderPickFor == app.packageName) return@menuActions state.settings.folders.filter { f -> f.apps.any { p -> state.allApps.any { it.packageName == p } } }.map { f ->
                                MenuAction(0, R.drawable.ic_folder, f.name) {
                                    // The app leaves the grid: focus stays at its place, not on the top bar.
                                    refocusAt = index
                                    viewModel.addToFolder(app.packageName, f.id)
                                }
                            } + MenuAction(R.string.folder_new, R.drawable.ic_add) {
                                val name = freeFolderName(state.settings.folders.map { it.name }) { resources.getString(R.string.folder_default_name, it) }
                                namingReturn = index
                                naming = viewModel.createFolder(app.packageName, name) to name
                            }
                            // Always offered: without an icon pack, any picture can still be chosen.
                            listOfNotNull(
                                MenuAction(R.string.menu_move, R.drawable.ic_menu_move) { openFolder = null; viewModel.startMove(app.packageName) }.compact(),
                                MenuAction(R.string.menu_add_to_folder, R.drawable.ic_folder) {
                                    scope.launch { withFrameNanos { }; folderPickFor = app.packageName; menuFor = app.packageName }
                                }.compact(),
                                MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) { refocusAt = index; viewModel.setVisible(app, false) }.compact(),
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
                                if (app.isInput) null else MenuAction(R.string.menu_uninstall, R.drawable.ic_menu_uninstall) {
                                    uninstalling = Uninstalling(app.packageName, index)
                                    system.uninstall(app.packageName)
                                },
                            )
                        },
                        onMove = viewModel::moveBy,
                        onDrop = { viewModel.endMove(save = true) },
                    )
                    if (index == 0 && appsMenu) Box(Modifier.matchParentSize()) {
                        QuickMenu(
                            quickActions, onClose = { appsMenu = false; firstTile.tryFocus() }, onLeave = { appsMenu = false },
                            modifier = Modifier.align(Alignment.CenterStart).wrapContentSize(Alignment.CenterStart, unbounded = true),
                        )
                    }
                    }
                }
                val addCell: @Composable () -> Unit = {
                    // Same frosted, see-through grey as the top-bar pills (was solid blue).
                    val addColor = Color(0xFFB4BCC4).copy(alpha = 0.10f)
                    val tile: @Composable (@Composable BoxScope.() -> Unit) -> Unit = { content ->
                        val open = { addRevealed = false; settingsStack = listOf(SettingsRoute.Main, SettingsRoute.Apps, SettingsRoute.AppsChoose) }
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
                                jump[0] = scope.launch { withFrameNanos { }; focusApp(state.apps.lastIndex) }
                            })
                            if (addTile != AddTile.HIDDEN) add(MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) {
                                viewModel.setAddTile(AddTile.HIDDEN)
                                jump[0] = scope.launch { withFrameNanos { }; focusApp(state.apps.lastIndex) }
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
                        Box(Modifier.fillMaxSize().background(FuguetiCard), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp * grid.inner))
                        }
                    }
                    // On demand, it goes away again once focus leaves it (the first callback, before it is focused, is skipped).
                    var addHadFocus by remember { mutableStateOf(false) }
                    Box(tileCell.then(if (appsMenu && state.apps.size < perLine) aside else Modifier).focusRequester(addFocus).onGloballyPositioned { addCoords[0] = it }.onPreviewKeyEvent { e ->
                        // The grid's end: Right goes nowhere, Left back to the last app (also from a new row).
                        if (e.type != KeyEventType.KeyDown || addMenu) return@onPreviewKeyEvent false
                        if (state.apps.size < perLine && !suggestionsFirst && upToResume(e)) return@onPreviewKeyEvent true
                        if (e.key == Key.DirectionUp && focusAppAbove(state.apps.size)) return@onPreviewKeyEvent true
                        if (e.key == Key.DirectionDown && appItems > 0 && focusRow(0)) return@onPreviewKeyEvent true
                        when (e.key) {
                            endKey -> { if (e.nativeKeyEvent.repeatCount == 0) rightEdgeAction(); true }
                            startKey -> if (state.apps.isEmpty()) false else { jumpToApp(state.apps.lastIndex); true }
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
                            contentDescription = stringResource(R.string.apps_choose),
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.Center).size(36.dp * grid.inner),
                        )
                    }
                    }
                }
                if (oneLine && (showAdd || state.apps.isNotEmpty())) fullWidth("apps-line") {
                    if (appItems > 0) KeepRow(rowKeeper, -1)
                    // TV's usual place for the focus: the app before stays in view.
                    CompositionLocalProvider(LocalBringIntoViewSpec provides tvSpec) {
                        androidx.compose.foundation.lazy.LazyRow(
                            state = lineState,
                            modifier = Modifier.bleed(SafeHorizontal, LineBleed + nameGrowth),
                            horizontalArrangement = Arrangement.spacedBy(tileGap),
                            contentPadding = PaddingValues(horizontal = SafeHorizontal, vertical = LineBleed + nameGrowth),
                        ) {
                            itemsIndexed(state.apps, key = { _, app -> app.packageName }, contentType = { _, _ -> "app" }) { index, app -> appCell(index, app) }
                            if (showAdd) item(key = "add") { addCell() }
                        }
                    }
                }
                // An open folder: its apps in a row right under the folder's grid row.
                val openIndex = if (openFolder == null) -1 else state.apps.indexOfFirst { it.folderId == openFolder }
                val splitAt = if (openIndex >= 0) minOf(state.apps.size, (openIndex / perLine + 1) * perLine) else state.apps.size
                if (!oneLine) itemsIndexed(state.apps.take(splitAt), key = { _, app -> app.packageName }, contentType = { _, _ -> "app" }) { index, app -> appCell(index, app) }
                if (openIndex >= 0) fullWidth("folder-open") {
                    val shownFolder = state.apps[openIndex]
                    // While moving, the folder's apps in the temporary order.
                    val folder = folderMove?.let { (_, order) ->
                        val byPkg = shownFolder.folderApps.orEmpty().associateBy { it.packageName }
                        shownFolder.copy(folderApps = order.mapNotNull { byPkg[it] })
                    } ?: shownFolder
                    Box(appsLit) { FolderRow(
                        folder = folder,
                        columns = columns,
                        tile = tileWidth,
                        gap = tileGap,
                        rowGap = rowGap,
                        // "+" at the end of the open folder: pick more apps for it.
                        addTile = if (folderMove != null) null else { modifier ->
                            val open = { shownFolder.folderId?.let { editFolder(it) }; Unit }
                            val addColor = Color(0xFFB4BCC4).copy(alpha = 0.10f)
                            val plus: @Composable BoxScope.() -> Unit = {
                                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.folder_add_apps), tint = Color.White,
                                    modifier = Modifier.align(Alignment.Center).size(36.dp * grid.inner))
                            }
                            Box(modifier) {
                                if (round) RoundTileCard(onClick = open, onLongClick = open, containerColor = addColor, shape = if (square) RoundedCornerShape(22) else CircleShape, content = plus)
                                else TileCard(onClick = open, onLongClick = open, containerColor = addColor, content = plus)
                            }
                        },
                        // Move mode and the menu have their own keys.
                        navigate = folderMove == null && menuFor == null,
                    ) { index, app, modifier ->
                        // Leaving the folder: focus goes to the next app in it, else the one before.
                        val members = folder.folderApps.orEmpty()
                        val neighbor = (members.getOrNull(index + 1) ?: members.getOrNull(index - 1))?.packageName
                        AppTile(
                            app = app,
                            moving = folderMove?.first == app.packageName,
                            menuOpen = menuFor == app.packageName,
                            index = index,
                            round = round,
                            square = square,
                            names = names,
                            columns = columns,
                            imageColumns = grid.imageColumns,
                            settled = { rowKeeper.settled },
                            nameDrop = if (titled) 0.dp else nameDrop,
                            modifier = modifier.focusRequester(tileFocus.requesterOf(app.packageName)),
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
                                        if (neighbor == null) openFolder = null
                                        refocusOn = neighbor ?: app.packageName
                                        viewModel.removeFromFolder(app.packageName)
                                    }.compact(),
                                    MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) {
                                        // Hiding the last one empties the folder: it goes away, and the next app takes its place.
                                        if (neighbor == null) { openFolder = null; refocusAt = openIndex } else refocusOn = neighbor
                                        viewModel.setVisible(app, false)
                                    }.compact(),
                                    if (app.isInput) null else MenuAction(R.string.menu_change_icon, R.drawable.ic_menu_image) {
                                        iconEdited = app.packageName
                                        settingsStack = listOf(SettingsRoute.AppIcon(app.packageName))
                                    }.compact(),
                                    if (app.isInput) null else MenuAction(R.string.menu_info, R.drawable.ic_menu_info) { system.openAppInfo(app.packageName) },
                                    if (app.isInput || !system.installedFromPlay(app.packageName)) null
                                        else MenuAction(R.string.menu_play_store, R.drawable.ic_menu_play_store) { system.openPlayStore(app.packageName) },
                                    if (app.isInput) null else MenuAction(R.string.menu_uninstall, R.drawable.ic_menu_uninstall) {
                                        uninstalling = Uninstalling(app.packageName, openIndex, neighbor)
                                        system.uninstall(app.packageName)
                                    },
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
                    } }
                }
                if (!oneLine) itemsIndexed(state.apps.drop(splitAt), key = { _, app -> app.packageName }, contentType = { _, _ -> "app" }) { i, app -> appCell(i + splitAt, app) }

                if (showAdd && !oneLine) item(key = "add") {
                    if (appItems > 0) KeepRow(rowKeeper, -1)
                    addCell()
                }

                }
                val rowsBlock: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit = {
                if (permissionCard) {
                    fullWidth("rows-permission") {
                        // Box: the full-span item forces min=max width; the Box lets the card keep its own width.
                        Box(Modifier.section(light, "rows-permission").padding(top = 12.dp)) {
                            Surface(
                                onClick = onRequestChannels,
                                modifier = Modifier.width(460.dp),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = FuguetiCard,
                                    contentColor = Color.White,
                                    focusedContainerColor = FuguetiLight,
                                    focusedContentColor = FuguetiInk,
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

                val cardAlpha = state.settings.cardTransparency.alpha
                state.rows.forEachIndexed { index, row ->
                    fullWidth("row:${row.key}", contentType = "row") {
                        val cardScale = rowScales["row:${row.key}"] ?: 1f
                        val titleRoom = if (!suggestionsFirst && index == 0 && namesShown) firstRowRoom(state.settings) else 0.dp
                        // Suggestions first: the first row takes the initial focus instead of the first app.
                        Box(
                            // Below the apps, the focused app's name needs room above the first row's title.
                            Modifier.then(rowKeeper.measured("row:${row.key}")).then(rowKeeper.drawLater("row:${row.key}")).extraBelow(rowExtra).section(light, "row:${row.key}", cardAlpha).wholeAtBottom(gridState, rowKeeper, "row:${row.key}", rowNeed(cardScale) + titleGrowth + titleRoom)
                            .padding(top = titleRoom)
                            .onFocusChanged {
                                if (it.hasFocus) { pastFirstRow.value = index > 0; heldRow.key = row.key; heldRow.at = index }
                                // Kept when focus left because the row itself did (see above).
                                else if (heldRow.key == row.key && latest.rows.any { r -> r.key == row.key }) heldRow.key = null
                                // The first one under the spotlight goes back to the top instead (below).
                                if (it.hasFocus && !(suggestionsFirst && hasFeatured && index == 0)) rowScroll.enter()
                            }
                            // From the rows into the apps: Up lands on the first app of the grid's last line,
                            // Down (suggestions first) on the first app.
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown || state.movingRow != null || programMenu != null || openFolder != null) return@onPreviewKeyEvent false
                                when {
                                    !suggestionsFirst && index == 0 && e.key == Key.DirectionUp -> {
                                        val total = state.apps.size + if (addShown()) 1 else 0
                                        val start = if (state.settings.appsOneLine) 0 else (total - 1) / columns * columns
                                        if (start >= state.apps.size) jumpTo(start) { addFocus } else jumpToApp(start)
                                        rowScroll.showLine { lineTop(start) }
                                        true
                                    }
                                    suggestionsFirst && index == 0 && upToResume(e) -> true
                                    appsShown && suggestionsFirst && index == state.rows.lastIndex && e.key == Key.DirectionDown -> {
                                        if (state.apps.isEmpty()) jumpTo(0) { addFocus } else jumpToApp(0)
                                        true
                                    }
                                    e.key == Key.DirectionUp && index > 0 -> focusRow(index - 1)
                                    e.key == Key.DirectionDown && index < state.rows.lastIndex -> focusRow(index + 1)
                                    else -> false
                                }
                            }.then(
                            if (suggestionsFirst && index == 0) Modifier.focusRequester(firstRow).focusGroup().onFocusChanged { f ->
                                // Suggestions first: back on the first row, the spotlight comes back into view.
                                if (f.hasFocus && hasFeatured && gridState.firstVisibleItemIndex > 0) rowScroll.toTop(animate = true)
                            } else Modifier),
                        ) {
                        KeepRow(rowKeeper, index)
                        CompositionLocalProvider(LocalBringIntoViewSpec provides tvSpec) {
                        ChannelRow(
                            row = row,
                            index = index,
                            moving = state.movingRow == row.key,
                            rowScroll = rowScroll,
                            rowTitle = rowTitles,
                            titleModifier = Modifier.sectionSolid(light, "row:${row.key}", cardAlpha).wholeAtTop(gridState, "row:${row.key}", titleRoom + TitleGive, topCut),
                            openMenu = programMenu?.takeIf { it.first == row.key }?.second,
                            onOpen = onOpenProgram,
                            onOpenMenu = { programMenu = row.key to it.id },
                            onCloseMenu = { programMenu = null },
                            menuActions = { program ->
                                // No Open: OK on the card already opens it.
                                listOf(
                                    MenuAction(R.string.menu_move_row, R.drawable.ic_menu_move_row) { viewModel.startRowMove(row.key) },
                                    MenuAction(R.string.menu_hide_row, R.drawable.ic_menu_hide) {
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
                            cardScale = cardScale,
                            restAlpha = cardAlpha,
                            onStartMove = { viewModel.startRowMove(row.key) },
                            onSettings = { settingsStack = listOf(SettingsRoute.Main, SettingsRoute.Rows) },
                            onHideProgram = if (row.key == ChannelRepository.WATCH_NEXT_KEY) viewModel::hideProgram else null,
                            rowFocus = rowFocus.getOrPut(row.key) { RowFocus() },
                            // Continuous, as in the apps: past a row's end is the next row's first card,
                            // before its start the previous row's last one. The apps are one more "row".
                            onBefore = { if (index > 0) jumpToRow(index - 1, last = true) else if (!suggestionsFirst) jumpToAppsEnd() },
                            onAfter = {
                                if (index < state.rows.lastIndex) jumpToRow(index + 1)
                                else if (suggestionsFirst && appsShown) { if (state.apps.isEmpty()) jumpTo(0) { addFocus } else jumpToApp(0) }
                            },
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

        val anyMove = state.movingPackage != null || state.movingRow != null || topBarMoving != null || topBarAppMoving || folderMove != null
        // The move hint takes the same place.
        if (!anyMove) MoreBelow(gridState, rowKeeper, firstRow = state.rows.firstOrNull()?.takeIf { !state.settings.suggestionsFirst && state.settings.appNames != AppNames.NEVER }?.let { "row:${it.key}" }, rowScales, firstRowRoom(state.settings),
            if (state.settings.rowTitles) homeLineGrowth(state.settings.textScale / 100f) else -TitleLine, Modifier.align(Alignment.BottomCenter))
        if (anyMove) {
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
                state = fullState,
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
 * The focused app's name under its tile, centered on it ([align] 0.5; 0 from its start, 1 to its end): at most [FOCUS_LABEL_MAX_TILES] tiles
 * wide, and no further past it than the screen's margin, so the first and last columns show it whole.
 */
private fun Modifier.focusLabelBounds(scale: Float, align: Float) = layout { measurable, constraints ->
    val tile = constraints.maxWidth
    val max = maxOf((tile * FOCUS_LABEL_MAX_TILES).toInt(), (FocusLabelMin * scale).roundToPx())
        .coerceAtMost(tile + 2 * (SafeHorizontal - 8.dp).roundToPx())
    val p = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = max))
    layout(tile, p.height) {
        p.placeRelative(((tile - p.width) * if (p.width > tile || align < 1f) align else 0f).toInt(), 0)
    }
}

private const val FOCUS_LABEL_MAX_TILES = 1.9f

/** A name may always be this wide: small apps would cut even short ones. */
private val FocusLabelMin = 120.dp

/** A plain holder: written on focus changes, never read while drawing. */
private class HeldRow {
    var key: String? = null
    var at = 0
}

/** The app whose uninstall was opened: its grid index (its folder's, inside one) and its neighbor there. */
private data class Uninstalling(val packageName: String, val index: Int, val neighbor: String? = null)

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
    imageColumns: Int,
    /** See [RowKeeper.settled]. */
    settled: () -> Boolean,
    /** From the tile to its name. */
    nameDrop: Dp,
    /** The name looks like the title of a suggestion (see [titledLine]). */
    titled: Boolean = false,
    lastInLine: Boolean = false,
    modifier: Modifier,
    onLaunch: () -> Unit,
    onOpenMenu: () -> Unit,
    onCloseMenu: () -> Unit,
    menuActions: () -> List<MenuAction>,
    onMove: (Int) -> Unit,
    onDrop: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val bringIntoView = remember { BringIntoViewRequester() }
    // Plain holder (not state): written on every layout pass while scrolling, read only when the menu opens.
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(moving, index) {
        if (moving) {
            runCatching { focus.requestFocus() }
            bringIntoView.bringIntoView()
        }
    }

    // See-through apps: the content draws the card's color itself, only where its image needs it.
    val restAlpha = LocalTileAlpha.current
    val cardColor = androidx.tv.material3.MaterialTheme.colorScheme.surfaceVariant
    val container = if (restAlpha < 1f && !app.isFolder) Color.Transparent else cardColor
    val card: @Composable (Modifier, @Composable BoxScope.() -> Unit) -> Unit = { m, content ->
        if (round) RoundTileCard(onClick = { if (!moving) onLaunch() }, onLongClick = { if (!moving) onOpenMenu() }, lifted = moving, modifier = m, containerColor = container, restAlpha = restAlpha,
            shape = if (square) RoundedCornerShape(22) else CircleShape, content = content)
        else TileCard(onClick = { if (!moving) onLaunch() }, onLongClick = { if (!moving) onOpenMenu() }, lifted = moving, modifier = m, containerColor = container, restAlpha = restAlpha, content = content)
    }
    val content: @Composable () -> Unit = {
        if (app.isFolder) FolderContent(app, round, square, imageColumns)
        else (if (restAlpha < 1f) cardColor else Color.Transparent).let { back ->
            if (round) RoundAppContent(app, square, imageColumns, back) else AppTileContent(app, back)
        }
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
                        Key.DirectionLeft -> { if (down) onMove(if (rtl) 1 else -1); true }
                        Key.DirectionRight -> { if (down) onMove(if (rtl) -1 else 1); true }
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
            style = homeTextStyle(13),
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            // Always shown: each name keeps to its own column (cut with …) so neighbors never overlap.
            // On focus: up to two tiles wide (cut with …).
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (names == AppNames.ALWAYS) Modifier.fillMaxWidth().wrapContentHeight(unbounded = true)
                    else Modifier.focusLabelBounds(LocalHomeTextScale.current,
                        // Round and square icons keep it centered; the last app has no room past it.
                        if (!titled || round) 0.5f else if (lastInLine) 1f else 0f))
                // Its top stays where it is at every size.
                .offset(y = (if (round) 22.dp else 24.dp) + nameDrop + homeLineGrowth(LocalHomeTextScale.current))
                .zIndex(1f)
                .graphicsLayer { alpha = if (focused || names == AppNames.ALWAYS) 1f else 0f }
                // At alpha 0 it is still drawn (into its layer): too much for the first frame after coming back to
                // the home screen, so unseen names wait. Later only the alpha changes: a focus move draws no text.
                .drawWithContent { if (settled() || focused || names == AppNames.ALWAYS) drawContent() }
                .homeNameLine(13),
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

/** Drawn (and clipped) this far past its place on each side, so zoomed tiles and their names are not cut. */
private fun Modifier.bleed(side: Dp, over: Dp): Modifier = layout { measurable, constraints ->
    val x = side.roundToPx()
    val y = over.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * x, maxWidth = constraints.maxWidth + 2 * x, minHeight = 0))
    layout(constraints.maxWidth, placeable.height - 2 * y) { placeable.place(-x, -y) }
}

/** The apps in [SectionLight]. */
private const val APPS_SECTION = "apps"
/** One line, names on focus: they look like the titles under the suggestions. */
private fun titledLine(settings: app.fugueti.launcher.tv.data.LauncherSettings) = settings.appsOneLine && settings.appNames == AppNames.FOCUS

/** Above the first row's title, on top of the gap: for the name of an app over it. */
private fun firstRowRoom(settings: app.fugueti.launcher.tv.data.LauncherSettings): Dp =
    LabelRoom * (settings.appRowSpacing / 100f) + if (titledLine(settings)) LineNameRoom else 0.dp

/** Room for the zoom of the largest app and its name. */
private val LineBleed = 44.dp

/** Makes an item [extra] taller, or shorter: then the next one moves up into its empty bottom. */
private fun Modifier.extraBelow(extra: Dp): Modifier = if (extra == 0.dp) this else layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height + extra.roundToPx()).coerceAtLeast(0)) { placeable.place(0, 0) }
}

/**
 * For a titled block (a row, "Apps"): unseen while less than [need] of it fits above the screen's
 * bottom edge, so no title is ever cut there or left alone without its cards, on any screen size.
 * It fades in as it scrolls up. Layout and focus are unchanged: ▼ still goes into it.
 */
@Composable
private fun Modifier.wholeAtBottom(gridState: androidx.compose.foundation.lazy.grid.LazyGridState, keeper: RowKeeper, key: String, need: Dp): Modifier {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { need.roundToPx() }
    // Off screen (kept composed there) it stays as it was, and comes back with no flash at the edge.
    val fits by rememberScrollFlag(gridState, keeper, key, px) {
        gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let { keeper.bottom - it.offset.y >= px }
    }
    val shown = androidx.compose.animation.core.animateFloatAsState(if (fits) 1f else 0f, androidx.compose.animation.core.tween(150), label = "atBottom")
    return graphicsLayer {
        alpha = shown.value
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
    }
        // Unseen, it need not be in the first frame after coming back to the home screen.
        .drawWithContent { if (fits || keeper.settled) drawContent() }
}

/**
 * The top's counterpart: a text in item [key] goes away whole once the line under the top bar ([cut],
 * in the grid) passes [slack] into the item, instead of being sliced while it scrolls under it.
 */
@Composable
private fun Modifier.wholeAtTop(gridState: androidx.compose.foundation.lazy.grid.LazyGridState, key: String, slack: Dp, cut: () -> Float, fadeMs: Int = 150): Modifier {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = with(density) { slack.toPx() }
    // The cut gives way to a title just under it ([TitleGive]), but not past the grid's own edge, where
    // only the air above the letters is left.
    val give = with(density) { TitleGive.toPx() }
    val air = with(density) { 4.dp.toPx() }
    val whole by rememberScrollFlag(gridState, key, px) {
        val info = gridState.layoutInfo
        val top = info.visibleItemsInfo.firstOrNull { it.key == key }?.offset?.y ?: return@rememberScrollFlag true
        // At the top of the grid nothing scrolls under the bar (a tall clock can hang below the grid's edge).
        (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) || run {
            val line = cut()
            val room = if (key == "featured") px else px - give + line.coerceIn(air, give)
            top + room >= maxOf(line, 0f) - info.beforeContentPadding
        }
    }
    val shown = androidx.compose.animation.core.animateFloatAsState(if (whole) 1f else 0f, androidx.compose.animation.core.tween(fadeMs), label = "atTop")
    return graphicsLayer {
        alpha = shown.value
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
    }
}

/**
 * Where the scrolled grid stops under the top bar: at [cut], or lower when that would leave a sliver
 * of a line of apps or cards (more than half of it gone): then the whole line goes, names included.
 */
private fun cleanCut(info: androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo, cut: Float, density: androidx.compose.ui.unit.Density, rowScales: Map<String, Float>, titleGrowth: Dp): Float {
    val at = cut - info.beforeContentPadding
    val line = info.visibleItemsInfo.lastOrNull { it.offset.y < at } ?: return cut
    val key = line.key as? String
    if (key == "featured") return cut
    if (key == "header" || key?.startsWith("row:") == true) with(density) {
        val into = at - line.offset.y
        if (into <= (TitleGive + LabelRoom).toPx()) return cut - minOf(into, TitleGive.toPx())
    }
    if (key == "header") return cut
    val half = if (key?.startsWith("row:") == true) with(density) { (halfCards(rowScales[key] ?: 1f) + titleGrowth).toPx() } else line.size.height / 2f
    if (at - line.offset.y <= half) return cut
    val next = info.visibleItemsInfo.firstOrNull { it.offset.y > line.offset.y }?.offset?.y ?: return cut
    // Room for the zoom of a focused tile in the next line.
    return maxOf(cut, next + info.beforeContentPadding - with(density) { 8.dp.toPx() })
}

/** How far the cut moves up for a title just under it, instead of slicing it (the bar has air below). */
private val TitleGive = 10.dp
/** A row's title at 100%, with the space under it. */
private val TitleLine = 30.dp
/** From a row's top to the middle of its cards. */
private fun halfCards(scale: Float) = 38.dp + CardHeight * scale / 2
/** How far the spotlight can move up before its text goes: past the nudge of focusing the apps. */
private val HeroSlack = 16.dp
private val HeroTop = 6.dp
/** How far the clock can hang below the bar and still leave air above the spotlight's logo. */
private val HeroClockRoom = 12.dp
private val HeroBottom = 10.dp
/** From the spotlight's text (or its open actions) to the next title. */
private val HeroAir = 22.dp
/** What one line of apps takes from it. */
private val LineHeroCut = 5.dp

/**
 * A quiet ▼ at the bottom edge while the screen ends in empty space with more under it (a row that
 * [wholeAtBottom] keeps unseen; [firstRow] is the one with [firstRoom] above its title). With tiles or cards showing there, they already tell.
 */
@Composable
private fun MoreBelow(gridState: androidx.compose.foundation.lazy.grid.LazyGridState, keeper: RowKeeper, firstRow: String?, rowScales: Map<String, Float>, firstRoom: Dp, titleGrowth: Dp, modifier: Modifier = Modifier) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val show by rememberScrollFlag(gridState, density, firstRow, rowScales, firstRoom, titleGrowth) {
        val info = gridState.layoutInfo
        val end = keeper.bottom
        val seen = info.visibleItemsInfo.filter { item ->
            val need = (item.key as? String).let { if (it == "header") AppsNeed else if (it?.startsWith("row:") == true) rowNeed(rowScales[it] ?: 1f) + titleGrowth + (if (it == firstRow) firstRoom else 0.dp) else 0.dp }
            end - item.offset.y >= with(density) { need.roundToPx() }
        }
        val last = seen.lastOrNull() ?: return@rememberScrollFlag false
        val bottom = seen.maxOf { it.offset.y + it.size.height }
        last.index < info.totalItemsCount - 1 && end - bottom >= with(density) { MoreRoom.roundToPx() }
    }
    val alpha = androidx.compose.animation.core.animateFloatAsState(if (show) 0.55f else 0f, androidx.compose.animation.core.tween(200), label = "moreBelow")
    Icon(
        painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = Color.White,
        modifier = modifier.padding(bottom = 8.dp).size(20.dp).graphicsLayer {
            rotationZ = 90f
            this.alpha = alpha.value
            // No off-screen buffer for it: a costly thing to have in the first frame after coming back.
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        },
    )
}

/** Empty space the ▼ needs, clear of the focused app's name. */
private val MoreRoom = 36.dp

/** A row's title and about a third of its cards. */
private fun rowNeed(scale: Float) = 38.dp + 40.dp * scale
/** "Apps" and a good part of the first tiles. */
private val AppsNeed = 100.dp

/** [columns] cells [tile] wide, from the start; the last one reaches the end, so full-width items get the whole line. */
private data class TileCells(val columns: Int, val tile: Dp) : GridCells {
    override fun androidx.compose.ui.unit.Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val w = minOf(tile.roundToPx(), (availableSize - spacing * (columns - 1)) / columns)
        return List(columns) { if (it < columns - 1) w else availableSize - (columns - 1) * (w + spacing) }
    }
}

private fun LazyGridScope.fullWidth(key: String, contentType: String = key, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { content() }

/**
 * The wallpaper, or the spotlight's art in its place, plus the rotation: rotates like Google TV's,
 * but only after 10 s without a key press (never while the user navigates). Paused when scrolled off screen,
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
    /** Focus went below the first suggestion row. */
    pastFirstRow: androidx.compose.runtime.MutableState<Boolean>,
) {
    // Off screen from the moment its text goes ([wholeAtTop]): the art turns faint with it, and
    // leaves on the row after the first one. Focusing the apps nudges the grid less than that, and must not stop the rotation.
    val heroSlack = with(androidx.compose.ui.platform.LocalDensity.current) { HeroSlack.toPx() }
    val heroOffScreen by rememberScrollFlag(gridState, heroSlack) { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > heroSlack }
    // By focus, not scroll: with several lines of apps the first row already sits past the spotlight.
    val heroGone by rememberScrollFlag(gridState, settings.suggestionsFirst) {
        if (settings.suggestionsFirst) gridState.firstVisibleItemIndex > 0 else heroOffScreen && pastFirstRow.value
    }
    LaunchedEffect(heroOffScreen) { if (!heroOffScreen) pastFirstRow.value = false }
    // A plugin's art (title, synopsis, logos baked in) darkens as soon as the rows move up into it.
    val pluginCovered by rememberScrollFlag(gridState) { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > PLUGIN_DIM_SCROLL_PX }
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
                while (true) {
                    delay(10_000)
                    index.intValue = (index.intValue + 1) % featured.size
                }
            }
        }
    }
    val current = featured.getOrNull(index.intValue % featured.size.coerceAtLeast(1))
    val screenWidth = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.widthPixels
    // Black fade under the art: a blue one washed the thumbnails out; black keeps them deep.
    val fadeColor = Color.Black
    // The shown art and the next one stay decoded (shading baked in), so a rotation only swaps
    // bitmaps: the next is prepared during the 10 s before its turn, not while it fades in.
    // Two at a time, not all three: 8 MB each at 1080p, 3.7 at 720p.
    val textRight = settings.featuredRight != (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl)
    val artCache = remember { mutableMapOf<String, androidx.compose.ui.graphics.ImageBitmap>() }
    val nextBackground = if (featured.size > 1) featured[(index.intValue + 1) % featured.size].background else null
    val art by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, current?.background, nextBackground, textRight) {
        suspend fun decoded(file: java.io.File) =
            artCache[file.path + textRight] ?: loadFeaturedArt(file, fadeColor, screenWidth, textRight)?.also { artCache[file.path + textRight] = it }
        value = current?.background?.let { decoded(it) }
        nextBackground?.let { decoded(it) }
        artCache.keys.retainAll(setOfNotNull(current?.background, nextBackground).map { it.path + textRight }.toSet())
    }
    // On the first row down the art stays, faint; further down it fades to the wallpaper (posters on
    // a plain background).
    Wallpaper(settings, customFile, featuredArt = if (current != null && !heroGone) art else null, featuredFaint = heroOffScreen, dimPlugin = pluginCovered)
}

/**
 * No scroll for an item already fully on screen; otherwise [fallback] (the TV pivot). A tile (up to
 * [tileMax] tall; a whole row brings its own title line) also needs [nameRoom] for the name under it.
 */
@OptIn(ExperimentalFoundationApi::class)
private class KeepVisibleSpec(private val fallback: BringIntoViewSpec, private val nameRoom: Float, private val tileMax: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (offset >= 0f && offset + size + (if (size <= tileMax) nameRoom else 0f) <= containerSize) 0f else fallback.calculateScrollDistance(offset, size, containerSize)
}

/** Under a focused tile: its zoom and its name. */
private val NameRoom = 31.dp
private val TileMax = 130.dp

/** Empty space where a plugin wallpaper's title art shows (Sofadrop's "Centre left" text fits above the apps). */
private val PluginGap = 270.dp

/** Rows moved up this far (px) over a plugin's art: it darkens. Focusing the first apps nudges the grid less. */
private const val PLUGIN_DIM_SCROLL_PX = 48
