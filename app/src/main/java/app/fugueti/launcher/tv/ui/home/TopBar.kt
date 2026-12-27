package app.fugueti.launcher.tv.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.res.stringArrayResource
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.ClockLayout
import app.fugueti.launcher.tv.data.ClockStyle
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import app.fugueti.launcher.tv.data.compassIndex
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.Border
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.tv.material3.LocalTextStyle
import app.fugueti.launcher.tv.ui.theme.FuguetiFont
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.data.TopBarItem
import androidx.compose.ui.draw.clip
import app.fugueti.launcher.tv.ui.components.RoundAppContent
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.TopBarPill
import app.fugueti.launcher.tv.ui.components.fontWeight
import app.fugueti.launcher.tv.ui.components.Clock
import app.fugueti.launcher.tv.ui.components.ClockColor

/** Profile, shortcuts (Inputs, Timer, Fugueti, Settings), search and ▶ on the left, in the user's order; clock and weather on the right. */
@Composable
fun TopBar(
    profileAccount: String?,
    onProfile: () -> Unit,
    /** Long press on the profile: pick another account. */
    onChooseAccount: () -> Unit,
    weather: Weather?,
    clockLayout: ClockLayout,
    clockStyle: ClockStyle,
    onSearch: () -> Unit,
    onInputs: () -> Unit,
    onSleep: () -> Unit,
    onScreensaver: () -> Unit,
    onSystemPage: (TopBarItem) -> Unit,
    onSettings: () -> Unit,
    onLauncherSettings: () -> Unit,
    /** Opens the plugin wallpaper's title (Projectivy-style ▶); null hides the button. */
    onOpenWallpaper: (() -> Unit)? = null,
    /** The plugin app's name, shown in the ▶'s label. */
    openWallpaperFrom: String? = null,
    /** Order of the pills and shortcuts, and what is hidden. */
    layout: TopBarLayout = TopBarLayout(),
    /** Shows a "1" badge on the Fugueti icon (an update is available). */
    updateBadge: Boolean = false,
    /** How far the clock and weather hang below the bar (can be negative). */
    onOverflow: (Dp) -> Unit = {},
    /** Long-press Move/Hide: saves the bar's new order or hidden set. */
    onLayoutChange: (TopBarLayout) -> Unit = {},
    /** The entry being moved with ◀ ▶ (long-press Move), or null. */
    moving: TopBarItem? = null,
    onMoving: (TopBarItem?) -> Unit = {},
    /** Changes on HOME: the long-press menu closes. */
    closeMenus: androidx.compose.runtime.IntState? = null,
    /** The grid has scrolled: the weather hanging below the bar fades out so tiles never pass over it. */
    scrolled: () -> Boolean = { false },
    /** Apps pinned to the bar ([TopBarLayout.apps], resolved), drawn at the end of the shortcuts pill. */
    apps: List<InstalledApp> = emptyList(),
    onLaunchApp: (InstalledApp) -> Unit = {},
    /** A pinned app is being moved (◀ ▶): the home screen shows the hint. */
    onAppMoving: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Only the icon row sets the bar's height: the clock and weather hang below it into the
    // free space beside the "Apps" title, so the grid does not move down.
    val density = LocalDensity.current
    val clockLeft = layout.clockLeft
    val clock: @Composable () -> Unit = {
        // Read while drawing only: scrolling must not recompose the bar.
        val isScrolled by remember(scrolled) { androidx.compose.runtime.derivedStateOf(scrolled) }
        val weatherAlpha = animateFloatAsState(if (isScrolled) 0f else 1f, label = "weatherAlpha")
        Box(Modifier.height(LabelClearance).wrapContentHeight(Alignment.Top, unbounded = true)) {
            ClockWeather(
                clockLayout, clockStyle, weather,
                weatherAlpha = { weatherAlpha.value },
                alignStart = clockLeft,
                modifier = Modifier.onSizeChanged { onOverflow(with(density) { it.height.toDp() } - LabelClearance) },
            )
        }
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Clock side (Fugueti > Top bar > Look): mirrored, the pills keep their order but sit on the right.
        if (clockLeft) { clock(); Spacer(Modifier.width(24.dp)) }
        // Profile, shortcuts and search; all centered on the 72 dp icon row (the focus
        // labels of the shortcuts hang below it).
        // Not BoxWithConstraints: the clock's width changes with its digits, and every minute the whole
        // bar was composed again. Read through the scale below, which nearly always stays the same.
        val barRoom = remember { mutableStateOf(Dp.Infinity) }
        Box(Modifier.weight(1f).layout { measurable, constraints ->
            barRoom.value = constraints.maxWidth.toDp()
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
            horizontalArrangement = if (clockLeft) Arrangement.End else Arrangement.Start) {
          // Size (Fugueti > Top bar > Look) scales every dp and sp of the pills; color and opacity tint their background.
          // Long-press menu (Move, Hide) and move mode for every entry of the bar.
          var menuFor by remember { mutableStateOf<TopBarItem?>(null) }
          var moveStart by remember { mutableStateOf<TopBarLayout?>(null) }
          // Steps chain on the last layout sent, not on the saved one: quick presses arrive before
          // the store reads back, and each would otherwise start from the same place.
          val pending = remember { arrayOfNulls<TopBarLayout>(1) }
          if (moving == null) pending[0] = null
          val bounds = remember { mutableMapOf<TopBarItem, Rect>() }
          val focusers = remember { mutableMapOf<TopBarItem, FocusRequester>() }
          fun focuser(item: TopBarItem) = focusers.getOrPut(item) { FocusRequester() }
          val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
          // Pinned apps that are installed (an uninstalled one is skipped, its place kept).
          val appShown: (String) -> Boolean = { pkg -> apps.any { it.packageName == pkg } }
          val onScreen: (TopBarItem) -> Boolean = { layout.isShown(it) && (it != TopBarItem.OPEN_TITLE || onOpenWallpaper != null) }
          /** Long-press menu of [item]; empty for Fugueti alone in the bar (it cannot hide or move): no menu then. */
          fun itemActions(item: TopBarItem): List<MenuAction> {
            val siblings = if (item in TopBarPill.SHORTCUTS.items) layout.shortcuts.count(onScreen) + apps.size
                else layout.pills.count { it == TopBarPill.SHORTCUTS || onScreen(it.items.single()) }
            return buildList {
                if (item == TopBarItem.PROFILE) add(MenuAction(R.string.profile_choose, R.drawable.ic_person, onChooseAccount))
                if (siblings > 1) add(MenuAction(R.string.menu_move, R.drawable.ic_menu_move) { moveStart = layout; onMoving(item) })
                if (item.canHide) add(MenuAction(R.string.menu_hide, R.drawable.ic_menu_hide) {
                    onLayoutChange(layout.withShown(item, false))
                    // Fugueti always stays: focus goes there instead of jumping to the grid.
                    runCatching { focuser(TopBarItem.FUGUETI).requestFocus() }
                })
            }
          }
          // OK held 500 ms opens the menu, also where the key does not repeat (emulator, some
          // remotes), like the app tiles. Returns whether the event is consumed, null = not ours.
          val scope = rememberCoroutineScope()
          val hold = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
          val held = remember { BooleanArray(1) }
          fun holdForMenu(e: androidx.compose.ui.input.key.KeyEvent, item: TopBarItem): Boolean? {
              if (e.key != Key.DirectionCenter && e.key != Key.Enter && e.key != Key.NumPadEnter) return null
              if (menuFor == null && itemActions(item).isEmpty()) return null
              val native = e.nativeKeyEvent
              return when (native.action) {
                  android.view.KeyEvent.ACTION_DOWN -> if (menuFor != null) null else if (native.repeatCount == 0) {
                      held[0] = false
                      hold[0]?.cancel()
                      hold[0] = scope.launch { kotlinx.coroutines.delay(500); held[0] = true; menuFor = item }
                      null
                  } else {
                      // Remotes that repeat: the first repeat is the long press (the menu opens once).
                      if (!held[0]) { hold[0]?.cancel(); held[0] = true; menuFor = item }
                      true
                  }
                  android.view.KeyEvent.ACTION_UP -> { hold[0]?.cancel(); if (held[0]) { held[0] = false; true } else null }
                  else -> null
              }
          }
          fun editable(item: TopBarItem) = Modifier
              .focusRequester(focuser(item))
              .onGloballyPositioned { bounds[item] = it.boundsInWindow() }
              .onPreviewKeyEvent { e ->
                  if (moving == null) holdForMenu(e, item)?.let { return@onPreviewKeyEvent it }
                  if (moving != item) return@onPreviewKeyEvent false
                  val down = e.type == KeyEventType.KeyDown
                  when (e.key) {
                      Key.DirectionLeft, Key.DirectionRight -> {
                          val step = if ((e.key == Key.DirectionRight) != rtl) 1 else -1
                          if (down) (pending[0] ?: layout).moveBy(item, step, onScreen, appShown).let { pending[0] = it; onLayoutChange(it) }
                          true
                      }
                      Key.DirectionUp, Key.DirectionDown -> true
                      Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> { if (!down) onMoving(null); true }
                      Key.Back -> {
                          if (!down) { moveStart?.let(onLayoutChange); onMoving(null) }
                          true
                      }
                      else -> false
                  }
              }
          val openMenu: (TopBarItem) -> Unit = { if (moving == null && itemActions(it).isNotEmpty()) menuFor = it }
          // Pinned apps: their own menu (Move, Remove from top bar).
          var appMenuFor by remember { mutableStateOf<InstalledApp?>(null) }
          val appBounds = remember { mutableMapOf<String, Rect>() }
          val appFocus = remember { mutableMapOf<String, FocusRequester>() }
          // Move mode for a pinned app: ◀ ▶ anywhere among the shortcuts, OK saves, Back restores.
          var appMoving by remember { mutableStateOf<String?>(null) }
          var appMoveStart by remember { mutableStateOf<TopBarLayout?>(null) }
          val appPending = remember { arrayOfNulls<TopBarLayout>(1) }
          fun endAppMove(restore: Boolean) {
              if (restore) appMoveStart?.let(onLayoutChange)
              appMoving = null; appMoveStart = null; appPending[0] = null
              onAppMoving(false)
          }
          // Collected, not a key: as a parameter each HOME press recomposed the home screen and this bar.
          val onHome by androidx.compose.runtime.rememberUpdatedState {
              appMenuFor = null
              menuFor = null
              if (appMoving != null) endAppMove(restore = true)
          }
          LaunchedEffect(closeMenus) { closeMenus?.let { count -> androidx.compose.runtime.snapshotFlow { count.intValue }.collect { onHome() } } }
          LaunchedEffect(appMoving, layout.entries) { appMoving?.let { runCatching { appFocus[it]?.requestFocus() } } }
          fun appMoveKeys(pkg: String) = Modifier.onPreviewKeyEvent { e ->
              if (appMoving != pkg) return@onPreviewKeyEvent false
              val down = e.type == KeyEventType.KeyDown
              when (e.key) {
                  Key.DirectionLeft, Key.DirectionRight -> {
                      if (down) {
                          val step = if ((e.key == Key.DirectionRight) != rtl) 1 else -1
                          // Anywhere in the shortcuts pill, past shortcuts and other apps alike.
                          val next = (appPending[0] ?: layout).moveApp(pkg, step, appShown)
                          appPending[0] = next
                          onLayoutChange(next)
                      }
                      true
                  }
                  Key.DirectionUp, Key.DirectionDown -> true
                  Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> { if (!down) endAppMove(restore = false); true }
                  Key.Back -> { if (!down) endAppMove(restore = true); true }
                  else -> false
              }
          }
          appMenuFor?.let { app ->
              AppMenu(
                  actions = buildList {
                      add(MenuAction(R.string.menu_move, R.drawable.ic_menu_move) {
                          appMoveStart = layout
                          appMoving = app.packageName
                          onAppMoving(true)
                      })
                      add(MenuAction(R.string.menu_remove_top_bar, R.drawable.ic_menu_remove) {
                          onLayoutChange(layout.withApp(app.packageName, false))
                          runCatching { focuser(TopBarItem.FUGUETI).requestFocus() }
                      })
                  },
                  title = app.label,
                  anchor = appBounds[app.packageName] ?: Rect.Zero,
                  anchorShape = RoundedCornerShape(PillHeight / 2),
                  onDismiss = {
                      appMenuFor = null
                      runCatching { appFocus[app.packageName]?.requestFocus() }
                  },
              ) {
                  Box(Modifier.fillMaxSize().background(FuguetiLight), contentAlignment = Alignment.Center) {
                      Box(Modifier.size(IconSize).clip(CircleShape)) { RoundAppContent(app) }
                  }
              }
          }
          // The moved entry keeps focus while its composable changes place.
          LaunchedEffect(moving, layout) { moving?.let { runCatching { focuser(it).requestFocus() } } }
          menuFor?.let { item ->
              AppMenu(
                  actions = itemActions(item),
                  title = stringResource(topBarItemName(item)),
                  anchor = bounds[item] ?: Rect.Zero,
                  anchorShape = RoundedCornerShape(PillHeight / 2),
                  onDismiss = {
                      menuFor = null
                      runCatching { focuser(item).requestFocus() }
                  },
              ) {
                  Box(Modifier.fillMaxSize().background(FuguetiLight), contentAlignment = Alignment.Center) {
                      Icon(painterResource(topBarItemIcon(item)), contentDescription = null, tint = FuguetiInk, modifier = Modifier.size(IconSize))
                  }
              }
          }
          // Pills in the user's order (Fugueti > Top bar); hidden items and empty pills are skipped.
            val pills = layout.pills.filter { pill ->
                when (pill) {
                    TopBarPill.SHORTCUTS -> true // Fugueti always stays
                    TopBarPill.OPEN_TITLE -> onOpenWallpaper != null && layout.isShown(TopBarItem.OPEN_TITLE)
                    else -> layout.isShown(pill.items.single())
                }
            }
            fun shortcutText(item: TopBarItem) = if (item == TopBarItem.FUGUETI && updateBadge) R.string.update_short else shortcutLabel(item)
            // A wide clock and many shortcuts: the whole bar gets smaller, or Search would be squeezed out.
            val needed = pills.map { pill ->
                when (pill) {
                    TopBarPill.SHORTCUTS -> pillWidth(layout.shownShortcuts.map { stringResource(shortcutText(it)) } + apps.map { it.label }).let { it + zoomMargin(it) * 2 }
                    // Circles at rest; Search shows its name only where there is room.
                    else -> PillHeight
                }
            }.fold(PillGap * (pills.size - 1)) { sum, w -> sum + w }
            val fit by remember(needed, layout.scale) { androidx.compose.runtime.derivedStateOf { (barRoom.value / (needed * layout.scale)).coerceIn(0.5f, 1f) } }
            val scale = layout.scale * fit
          PillStyle(layout, scale) {
            pills.forEachIndexed { i, pill -> key(pill) {
                if (i > 0) Spacer(Modifier.width(PillGap))
                // Search gets what the other pills leave, wherever it is: it is the one that can shrink.
                val room = if (pill == TopBarPill.SEARCH) Modifier.weight(1f, fill = false) else Modifier
                Box(room.padding(top = (IconRowHeight / scale - PillHeight) / 2)) {
                    when (pill) {
                        TopBarPill.PROFILE -> ProfileButton(profileAccount, onProfile, { openMenu(TopBarItem.PROFILE) }, editable(TopBarItem.PROFILE))
                        TopBarPill.SEARCH -> SearchPill(onSearch, { openMenu(TopBarItem.SEARCH) }, editable(TopBarItem.SEARCH))
                        TopBarPill.OPEN_TITLE -> OpenTitleButton(openWallpaperFrom, onOpenWallpaper ?: {}, { openMenu(TopBarItem.OPEN_TITLE) }, editable(TopBarItem.OPEN_TITLE))
                        TopBarPill.SHORTCUTS -> {
                            val shortcuts = layout.shownShortcuts
                            ShortcutPill(shortcuts.map(::shortcutText),
                                extra = apps.map { it.label }, zoomRoom = true) {
                                // Shortcuts and pinned apps in the user's order.
                                layout.entries.forEach { entry -> key(entry) {
                                    val pinned = if (entry.startsWith(TopBarLayout.APP)) apps.firstOrNull { it.packageName == entry.removePrefix(TopBarLayout.APP) } else null
                                    if (pinned != null) {
                                        AppShortcut(pinned, onClick = { if (appMoving == null) onLaunchApp(pinned) },
                                            onLongClick = { if (moving == null && appMoving == null) appMenuFor = pinned },
                                            modifier = appMoveKeys(pinned.packageName).focusRequester(appFocus.requesterOf(pinned.packageName))
                                                .onGloballyPositioned { appBounds[pinned.packageName] = it.boundsInWindow() })
                                    }
                                    val item = shortcuts.firstOrNull { it.name == entry }
                                    if (item != null) {
                                    val m = editable(item)
                                    val long = { openMenu(item) }
                                    when (item) {
                                        TopBarItem.INPUTS -> HomeIcon(R.drawable.ic_inputs, R.string.home_inputs, onClick = onInputs, onLongClick = long, modifier = m)
                                        TopBarItem.SLEEP -> HomeIcon(R.drawable.ic_sleep, R.string.home_sleep, onClick = onSleep, onLongClick = long, modifier = m)
                                        TopBarItem.SCREENSAVER -> HomeIcon(R.drawable.ic_screensaver, R.string.home_screensaver, onClick = onScreensaver, onLongClick = long, modifier = m)
                                        TopBarItem.WIFI -> HomeIcon(R.drawable.ic_wifi, R.string.home_wifi, onClick = { onSystemPage(item) }, onLongClick = long, modifier = m)
                                        TopBarItem.BLUETOOTH -> HomeIcon(R.drawable.ic_bluetooth, R.string.home_bluetooth, onClick = { onSystemPage(item) }, onLongClick = long, modifier = m)
                                        TopBarItem.SOUND -> HomeIcon(R.drawable.ic_sound, R.string.home_sound, onClick = { onSystemPage(item) }, onLongClick = long, modifier = m)
                                        TopBarItem.DISPLAY -> HomeIcon(R.drawable.ic_display, R.string.home_display, onClick = { onSystemPage(item) }, onLongClick = long, modifier = m)
                                        TopBarItem.ALL_APPS -> HomeIcon(R.drawable.ic_all_apps, R.string.home_all_apps, onClick = { onSystemPage(item) }, onLongClick = long, modifier = m)
                                        TopBarItem.FUGUETI -> HomeIcon(R.drawable.ic_fugueti, R.string.home_fugueti, onClick = onLauncherSettings, onLongClick = long, modifier = m, badge = updateBadge,
                                            focusedLabel = if (updateBadge) R.string.update_short else null)
                                        TopBarItem.SETTINGS -> HomeIcon(R.drawable.ic_settings, R.string.home_settings, onClick = onSettings, onLongClick = long, modifier = m)
                                        else -> Unit
                                    }
                                    }
                                } }

                            }
                        }
                    }
                }
            } }
          }
        }
        }

        if (!clockLeft) { Spacer(Modifier.width(24.dp)); clock() }
    }
}

/**
 * Like Google TV: the linked Google account's initial in the accent color, or a person icon until
 * one is picked. Android does not give other apps the account photo, so the initial stands in.
 */
@Composable
private fun ProfileButton(account: String?, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val linked = account != null
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(PillHeight),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = FocusScale),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CircleShape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (linked) MaterialTheme.colorScheme.primary else LocalPillColor.current,
            contentColor = if (linked) MaterialTheme.colorScheme.onPrimary else IdleContent,
            focusedContainerColor = if (linked) MaterialTheme.colorScheme.primary else Color.White,
            focusedContentColor = if (linked) MaterialTheme.colorScheme.onPrimary else FuguetiInk,
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (account != null) {
                Text(
                    account.trim().take(1).uppercase(),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                Icon(painterResource(R.drawable.ic_person), contentDescription = stringResource(R.string.profile_choose), modifier = Modifier.size(IconSize))
            }
        }
    }
}

/**
 * Translucent pill with "Search"; focused it turns light and shows the full hint (Google TV style).
 * Text that does not fit is never cut: the hint gives way to "Search", and that to the icon alone.
 */
@Composable
private fun SearchPill(onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()
    // As the label is drawn (theme letter spacing included).
    val style = LocalTextStyle.current.merge(TextStyle(fontFamily = FuguetiFont, fontSize = LabelSize, fontWeight = FontWeight.Normal))
    val short = stringResource(R.string.search_short)
    val hint = stringResource(R.string.search_hint)
    BoxWithConstraints {
        val room = constraints.maxWidth
        val density = LocalDensity.current
        val label = remember(focused, room, short, hint, style, density) {
            val around = with(density) { (SearchStart + IconSize + SearchGap + SearchEnd).roundToPx() }
            (if (focused) listOf(hint, short) else listOf(short)).firstOrNull { around + measurer.measure(it, style, maxLines = 1).size.width <= room }
        }
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.height(PillHeight).onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(PillHeight / 2)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = FocusScale),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = LocalPillColor.current,
                contentColor = IdleContent,
                focusedContainerColor = FuguetiLight,
                focusedContentColor = FuguetiInk,
            ),
        ) {
            // The icon alone makes a circle, like the profile.
            val icon = (PillHeight - IconSize) / 2
            Row(
                Modifier.padding(start = if (label == null) icon else SearchStart, end = if (label == null) icon else SearchEnd)
                    .fillMaxHeight().animateContentSize(tween(180)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SearchGap),
            ) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = if (label == null) short else null, modifier = Modifier.size(IconSize))
                // Normal (400): about the stroke of the outline icons in the shortcut pill.
                if (label != null) Text(label, style = style, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun zoomMargin(width: Dp): Dp = (width * ((FocusScale - 1f) / 2f) - 8.dp).coerceAtLeast(0.dp)

/** Width of a [ShortcutPill] with these [names]. */
@Composable
private fun pillWidth(names: List<String>, itemPadding: Dp = ItemPadding): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Same style the label is drawn with (theme letter spacing included), plus a little slack.
    val style = LocalTextStyle.current.merge(TextStyle(fontFamily = FuguetiFont, fontSize = LabelSize))
    val longest = remember(names, style, density) {
        with(density) { names.maxOf { measurer.measure(it, style).size.width }.toDp() } + 4.dp
    }
    return (itemPadding * 2 + IconSize) * names.size + ItemLabelGap + longest
}

private val SearchStart = 14.dp
private val SearchGap = 10.dp
private val SearchEnd = 18.dp

/**
 * The four shortcuts in one translucent pill. Like the profile and search, the whole pill grows
 * while one of them has focus; the focused shortcut fills the pill's height as a light pill with
 * its name next to the icon.
 */
@Composable
internal fun ShortcutPill(
    @StringRes labels: List<Int>,
    itemPadding: Dp = ItemPadding,
    /** Names of more entries built at run time (pinned apps). */
    extra: List<String> = emptyList(),
    /** Keep room on both sides for the focus zoom (the long top-bar pill, beside other pills). */
    zoomRoom: Boolean = false,
    content: @Composable () -> Unit,
) {
    var hasFocus by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (hasFocus) FocusScale else 1f, label = "shortcutPill")
    // Fixed width: room for every icon plus the longest name in this language, so moving between
    // shortcuts only slides the icons inside; the pill itself never changes size.
    val width = pillWidth(labels.map { stringResource(it) } + extra, itemPadding)
    // The zoom grows each side by width × (FocusScale − 1) / 2: a long pill (pinned apps, every
    // shortcut on) outgrew the 16 dp between pills and covered the profile and Search. Room for
    // what goes past ~8 dp is kept on both sides.
    val margin = if (zoomRoom) zoomMargin(width) else 0.dp
    Row(
        Modifier
            .padding(horizontal = margin)
            .onFocusChanged { hasFocus = it.hasFocus }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .width(width)
            .height(PillHeight)
            .background(LocalPillColor.current, RoundedCornerShape(PillHeight / 2)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (hasFocus) EdgeFlushEvenly else Arrangement.SpaceEvenly,
    ) { content() }
}

/**
 * Space evenly, except that a focused shortcut on either end (the widest child while the pill has
 * focus) touches the pill's edge, so its light fill reaches the end of the pill with no rim left.
 */
private val EdgeFlushEvenly = object : Arrangement.Horizontal {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
        val n = sizes.size
        if (n == 0) return
        val widest = sizes.max()
        val flushStart = n > 1 && sizes[0] == widest && sizes.count { it == widest } == 1
        val flushEnd = n > 1 && sizes[n - 1] == widest && sizes.count { it == widest } == 1
        // In RTL the first child sits at the right edge.
        val rtl = layoutDirection == LayoutDirection.Rtl
        val (left, right) = if (rtl) flushEnd to flushStart else flushStart to flushEnd
        val order = if (rtl) (n - 1 downTo 0) else (0 until n)
        val gaps = (n + 1) - (if (left) 1 else 0) - (if (right) 1 else 0)
        val gap = (totalSize - sizes.sum()).coerceAtLeast(0).toFloat() / gaps
        var x = if (left) 0f else gap
        for (i in order) {
            outPositions[i] = Math.round(x)
            x += sizes[i] + gap
        }
    }
}

/**
 * A pinned app in the shortcuts pill: its own icon, round and as big as the glyphs, at full color
 * (a white silhouette would turn most app icons into blobs); focused, it gets the same light pill
 * and name as the shortcuts.
 */
@Composable
private fun AppShortcut(app: InstalledApp, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.height(PillHeight).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(PillHeight / 2)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = IdleContent,
            focusedContainerColor = FuguetiLight,
            focusedContentColor = FuguetiInk,
        ),
    ) {
        Row(
            Modifier.fillMaxHeight().padding(horizontal = ItemPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItemLabelGap),
        ) {
            // The same size as the shortcuts' glyphs.
            Box(Modifier.size(IconSize).clip(CircleShape)) { RoundAppContent(app) }
            if (focused) Text(app.label, fontSize = LabelSize, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun HomeIcon(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    badge: Boolean = false,
    @StringRes focusedLabel: Int? = null,
    modifier: Modifier = Modifier,
    itemPadding: Dp = ItemPadding,
    /** Shows the name without focus too (no fill): the spotlight's Resume while the pill is idle. */
    restLabel: Boolean = false,
    /** Replaces [label] when the text is built at run time (e.g. with a plugin's name). */
    labelText: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.height(PillHeight).onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(PillHeight / 2)),
            // The pill around it grows instead.
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = IdleContent,
                focusedContainerColor = FuguetiLight,
                focusedContentColor = FuguetiInk,
            ),
        ) {
            Row(
                Modifier.fillMaxHeight().padding(horizontal = itemPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ItemLabelGap),
            ) {
                val name = labelText ?: stringResource(label)
                Icon(painterResource(icon), contentDescription = name, modifier = Modifier.size(IconSize))
                if (focused || restLabel) Text(if (focused && focusedLabel != null) stringResource(focusedLabel) else name, fontSize = LabelSize, maxLines = 1, softWrap = false)
            }
        }
        // Notification badge, like Android's app-icon dots: a red "1" on the top-right corner.
        if (badge) Box(
            Modifier
                .align(Alignment.TopEnd)
                .zIndex(1f)
                .offset(x = 2.dp, y = (-4).dp)
                .size(16.dp)
                .background(Color(0xFFE53935), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("1", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@StringRes
internal fun topBarItemName(item: TopBarItem): Int = when (item) {
    TopBarItem.PROFILE -> R.string.topbar_profile
    TopBarItem.SEARCH -> R.string.search_short
    TopBarItem.OPEN_TITLE -> R.string.home_open_wallpaper
    else -> shortcutLabel(item)
}

@DrawableRes
internal fun topBarItemIcon(item: TopBarItem): Int = when (item) {
    TopBarItem.PROFILE -> R.drawable.ic_person
    TopBarItem.SEARCH -> R.drawable.ic_search
    TopBarItem.OPEN_TITLE -> R.drawable.ic_open_title
    TopBarItem.INPUTS -> R.drawable.ic_inputs
    TopBarItem.SLEEP -> R.drawable.ic_sleep
    TopBarItem.SCREENSAVER -> R.drawable.ic_screensaver
    TopBarItem.WIFI -> R.drawable.ic_wifi
    TopBarItem.BLUETOOTH -> R.drawable.ic_bluetooth
    TopBarItem.SOUND -> R.drawable.ic_sound
    TopBarItem.DISPLAY -> R.drawable.ic_display
    TopBarItem.ALL_APPS -> R.drawable.ic_all_apps
    TopBarItem.FUGUETI -> R.drawable.ic_fugueti
    TopBarItem.SETTINGS -> R.drawable.ic_settings
}

@StringRes
private fun shortcutLabel(item: TopBarItem): Int = when (item) {
    TopBarItem.INPUTS -> R.string.home_inputs
    TopBarItem.SLEEP -> R.string.home_sleep
    TopBarItem.SCREENSAVER -> R.string.home_screensaver
    TopBarItem.WIFI -> R.string.home_wifi
    TopBarItem.BLUETOOTH -> R.string.home_bluetooth
    TopBarItem.SOUND -> R.string.home_sound
    TopBarItem.DISPLAY -> R.string.home_display
    TopBarItem.ALL_APPS -> R.string.home_all_apps
    TopBarItem.SETTINGS -> R.string.home_settings
    else -> R.string.home_fugueti
}

/** Opens the plugin wallpaper's title: icon only at rest (a circle like the profile button), grows with its name on focus. */
@Composable
private fun OpenTitleButton(plugin: String?, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) FocusScale else 1f, label = "openTitle")
    Box(
        Modifier
            .onFocusChanged { focused = it.hasFocus }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .background(LocalPillColor.current, RoundedCornerShape(PillHeight / 2))
            .animateContentSize(),
    ) {
        HomeIcon(
            R.drawable.ic_open_title, R.string.home_open_wallpaper, onClick, onLongClick = onLongClick, modifier = modifier, itemPadding = (PillHeight - IconSize) / 2,
            labelText = plugin?.let { stringResource(R.string.home_open_plugin_title, it) },
        )
    }
}

/** Height of the icon row: the pills, the clock and the "beside" weather are centered on it. */
private val IconRowHeight = 56.dp
private val PillHeight = 40.dp
private val PillGap = 16.dp
private val IconSize = 22.dp
private val ItemPadding = 12.dp
private val ItemLabelGap = 8.dp
private val LabelSize = 15.sp
/** Profile, search and the shortcut pill grow by the same amount on focus. */
private const val FocusScale = 1.06f
// Google TV look: borderless frosted grey, the wallpaper showing through.
/** Size, color and opacity from Fugueti > Top bar > Look, for the top bar and the Spotlight's pill. */
@Composable
internal fun PillStyle(layout: TopBarLayout, scale: Float = layout.scale, content: @Composable () -> Unit) {
    val outer = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(outer.density * scale, outer.fontScale),
        LocalPillColor provides Color(layout.tint.rgb).copy(alpha = layout.alpha),
        content = content,
    )
}

internal val LocalPillColor = staticCompositionLocalOf { Color(0xFFB4BCC4).copy(alpha = 0.10f) }
/** Icons and text at rest: soft white, like Google TV; pure white only on focus. */
private val IdleContent = Color.White.copy(alpha = 0.82f)

/** Bottom of a focused icon's label: weather wider than the clock starts below it, never over it. */
private val LabelClearance = 64.dp

/**
 * Clock and weather in the [layout] chosen in Fugueti → Clock & Weather (also drawn as the preview
 * there). Weather under the clock is right-aligned to it and may overflow to the left, so it never
 * moves the icons or the clock.
 */
@Composable
fun ClockWeather(
    layout: ClockLayout,
    clockStyle: ClockStyle,
    weather: Weather?,
    modifier: Modifier = Modifier,
    weatherAlpha: () -> Float = { 1f },
    /** Clock on the left of the bar: everything aligns to its start edge and overflows to the right. */
    alignStart: Boolean = false,
) {
    val h = if (alignStart) Alignment.Start else Alignment.End
    val box = if (alignStart) Alignment.CenterStart else Alignment.CenterEnd
    if (layout == ClockLayout.BESIDE || layout == ClockLayout.BLOCK) {
        // Full block: the same row as "Beside the clock", with the details under the clock.
        Column(modifier, horizontalAlignment = h) {
            Row(
                Modifier.heightIn(min = IconRowHeight),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Weather stays centered on the icon row even when the date below makes the clock taller.
                val temp: @Composable () -> Unit = {
                    if (weather != null) Box(Modifier.height(IconRowHeight), contentAlignment = Alignment.Center) {
                        TemperatureWithIcon(weather, clockStyle, iconFirst = alignStart)
                    }
                }
                // The clock sits on the outer edge, the weather toward the pills.
                if (!alignStart) temp()
                Box(Modifier.heightIn(min = IconRowHeight), contentAlignment = box) { Clock(clockStyle, belowAlpha = weatherAlpha) }
                if (alignStart) temp()
            }
            if (layout == ClockLayout.BLOCK && weather != null) Column(
                Modifier.graphicsLayer { alpha = weatherAlpha() }.padding(top = 4.dp).width(0.dp).wrapContentWidth(h, unbounded = true),
                horizontalAlignment = h,
            ) {
                DetailText(stringResource(weather.description) + " · ${weather.minTemperature}–${weather.maxTemperature}°")
                DetailText(stringResource(R.string.weather_humidity, weather.humidity) + " · " + windText(weather))
            }
        }
        return
    }
    Column(modifier, horizontalAlignment = h) {
        Box(Modifier.heightIn(min = IconRowHeight), contentAlignment = box) { Clock(clockStyle, belowAlpha = weatherAlpha) }
        Spacer(Modifier.height(LabelClearance - IconRowHeight))
        if (weather != null) Box(Modifier.graphicsLayer { alpha = weatherAlpha() }.width(0.dp).wrapContentWidth(h, unbounded = true)) {
            when (layout) {
                ClockLayout.LINE -> Text(
                    "${weather.temperature}${unit(weather)} · ${stringResource(weather.description)} · " +
                        "${weather.minTemperature}–${weather.maxTemperature}°",
                    fontSize = 18.sp, fontWeight = FontWeight.Light, color = ClockColor, maxLines = 1,
                )
                ClockLayout.MINIMAL -> TemperatureWithIcon(weather, clockStyle, iconFirst = alignStart)
                ClockLayout.BESIDE, ClockLayout.BLOCK -> Unit
            }
        }
    }
}

private fun unit(weather: Weather) = if (weather.imperial) "°F" else "°C"

@Composable
private fun TemperatureWithIcon(weather: Weather, style: ClockStyle, iconFirst: Boolean = false) {
    // Same weight as the clock (Clock style); fixed size, matching the Small clock.
    val size = 22.sp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Clock on the left: the icon follows the clock, the temperature last (HH:MM ☁ 20°C).
        val icon: @Composable () -> Unit = { Image(painterResource(weather.icon), contentDescription = stringResource(weather.description), modifier = Modifier.size(30.dp)) }
        if (iconFirst) icon()
        Text("${weather.temperature}${unit(weather)}", fontSize = size, fontWeight = style.weight.fontWeight(), color = ClockColor)
        if (!iconFirst) icon()
    }
}

@Composable
private fun windText(weather: Weather): String {
    val compass = stringArrayResource(R.array.compass)
    val wind = stringResource(
        when (weather.windUnit) {
            WindUnit.KMH -> R.string.weather_wind_kmh
            WindUnit.MS -> R.string.weather_wind_ms
            WindUnit.MPH -> R.string.weather_wind_mph
        },
        weather.windSpeed,
    )
    return stringResource(R.string.weather_wind, compass[compassIndex(weather.windDirection)], wind)
}

@Composable
private fun DetailText(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Light, color = ClockColor, maxLines = 1)
}
