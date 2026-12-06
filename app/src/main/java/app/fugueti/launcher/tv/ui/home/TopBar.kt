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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.data.TopBarItem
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
    /** The grid has scrolled: the weather hanging below the bar fades out so tiles never pass over it. */
    scrolled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Profile, shortcuts and search on the left; all centered on the 72 dp icon row (the focus
        // labels of the shortcuts hang below it).
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
          // Size (Fugueti > Top bar > Look) scales every dp and sp of the pills; color and opacity tint their background.
          PillStyle(layout) {
            // Pills in the user's order (Fugueti > Top bar); hidden items and empty pills are skipped.
            val pills = layout.pills.filter { pill ->
                when (pill) {
                    TopBarPill.SHORTCUTS -> true // Fugueti always stays
                    TopBarPill.OPEN_TITLE -> onOpenWallpaper != null && layout.isShown(TopBarItem.OPEN_TITLE)
                    else -> layout.isShown(pill.items.single())
                }
            }
            pills.forEachIndexed { i, pill ->
                if (i > 0) Spacer(Modifier.width(16.dp))
                Box(Modifier.padding(top = (IconRowHeight / layout.scale - PillHeight) / 2)) {
                    when (pill) {
                        TopBarPill.PROFILE -> ProfileButton(profileAccount, onProfile, onChooseAccount)
                        TopBarPill.SEARCH -> SearchPill(onSearch)
                        TopBarPill.OPEN_TITLE -> OpenTitleButton(openWallpaperFrom, onOpenWallpaper ?: {})
                        TopBarPill.SHORTCUTS -> {
                            val shortcuts = layout.shownShortcuts
                            ShortcutPill(shortcuts.map { if (it == TopBarItem.FUGUETI && updateBadge) R.string.update_short else shortcutLabel(it) }) {
                                shortcuts.forEach { item ->
                                    when (item) {
                                        TopBarItem.INPUTS -> HomeIcon(R.drawable.ic_inputs, R.string.home_inputs, onInputs)
                                        TopBarItem.SLEEP -> HomeIcon(R.drawable.ic_sleep, R.string.home_sleep, onSleep)
                                        TopBarItem.FUGUETI -> HomeIcon(R.drawable.ic_fugueti, R.string.home_fugueti, onLauncherSettings, badge = updateBadge,
                                            focusedLabel = if (updateBadge) R.string.update_short else null)
                                        TopBarItem.SETTINGS -> HomeIcon(R.drawable.ic_settings, R.string.home_settings, onSettings)
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
          }
        }

        Spacer(Modifier.width(24.dp))
        // Only the icon row sets the bar's height: the clock and weather hang below it into the
        // free space right of the "Apps" title, so the grid does not move down.
        val density = LocalDensity.current
        Box(Modifier.height(LabelClearance).wrapContentHeight(Alignment.Top, unbounded = true)) {
            ClockWeather(
                clockLayout, clockStyle, weather,
                weatherAlpha = animateFloatAsState(if (scrolled) 0f else 1f, label = "weatherAlpha").value,
                modifier = Modifier.onSizeChanged { onOverflow(with(density) { it.height.toDp() } - LabelClearance) },
            )
        }
    }
}

/**
 * Like Google TV: the linked Google account's initial in the accent color, or a person icon until
 * one is picked. Android does not give other apps the account photo, so the initial stands in.
 */
@Composable
private fun ProfileButton(account: String?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val linked = account != null
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.size(PillHeight),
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

/** Translucent pill with "Search"; focused it turns light and shows the full hint (Google TV style). */
@Composable
private fun SearchPill(onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier.height(PillHeight).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(PillHeight / 2)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = FocusScale),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LocalPillColor.current,
            contentColor = IdleContent,
            focusedContainerColor = FuguetiLight,
            focusedContentColor = FuguetiInk,
        ),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 18.dp).fillMaxHeight().animateContentSize(tween(180)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(IconSize))
            Text(
                stringResource(if (focused) R.string.search_hint else R.string.search_short),
                fontSize = 15.sp,
                // Normal (400): about the stroke of the outline icons in the shortcut pill.
                fontWeight = FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

/**
 * The four shortcuts in one translucent pill. Like the profile and search, the whole pill grows
 * while one of them has focus; the focused shortcut fills the pill's height as a light pill with
 * its name next to the icon.
 */
@Composable
internal fun ShortcutPill(@StringRes labels: List<Int>, itemPadding: Dp = ItemPadding, content: @Composable () -> Unit) {
    var hasFocus by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (hasFocus) FocusScale else 1f, label = "shortcutPill")
    // Fixed width: room for every icon plus the longest name in this language, so moving between
    // shortcuts only slides the icons inside; the pill itself never changes size.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val names = labels.map { stringResource(it) }
    // Same style the label is drawn with (theme letter spacing included), plus a little slack.
    val style = LocalTextStyle.current.merge(TextStyle(fontFamily = FuguetiFont, fontSize = LabelSize))
    val longest = remember(names, style) {
        with(density) { names.maxOf { measurer.measure(it, style).size.width }.toDp() } + 4.dp
    }
    val idle = itemPadding * 2 + IconSize
    val width = idle * labels.size + ItemLabelGap + longest
    Row(
        Modifier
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

@Composable
internal fun HomeIcon(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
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
private fun shortcutLabel(item: TopBarItem): Int = when (item) {
    TopBarItem.INPUTS -> R.string.home_inputs
    TopBarItem.SLEEP -> R.string.home_sleep
    TopBarItem.SETTINGS -> R.string.home_settings
    else -> R.string.home_fugueti
}

/** Opens the plugin wallpaper's title: icon only at rest (a circle like the profile button), grows with its name on focus. */
@Composable
private fun OpenTitleButton(plugin: String?, onClick: () -> Unit) {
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
            R.drawable.ic_open_title, R.string.home_open_wallpaper, onClick, itemPadding = (PillHeight - IconSize) / 2,
            labelText = plugin?.let { stringResource(R.string.home_open_plugin_title, it) },
        )
    }
}

/** Height of the icon row: the pills, the clock and the "beside" weather are centered on it. */
private val IconRowHeight = 56.dp
private val PillHeight = 40.dp
private val IconSize = 22.dp
private val ItemPadding = 12.dp
private val ItemLabelGap = 8.dp
private val LabelSize = 15.sp
/** Profile, search and the shortcut pill grow by the same amount on focus. */
private const val FocusScale = 1.06f
// Google TV look: borderless frosted grey, the wallpaper showing through.
/** Size, color and opacity from Fugueti > Top bar > Look, for the top bar and the Spotlight's pill. */
@Composable
internal fun PillStyle(layout: TopBarLayout, content: @Composable () -> Unit) {
    val outer = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(outer.density * layout.scale, outer.fontScale),
        LocalPillColor provides Color(layout.tint.rgb).copy(alpha = layout.alpha),
        content = content,
    )
}

private val LocalPillColor = staticCompositionLocalOf { Color(0xFFB4BCC4).copy(alpha = 0.10f) }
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
    weatherAlpha: Float = 1f,
) {
    if (layout == ClockLayout.BESIDE || layout == ClockLayout.BLOCK) {
        // Full block: the same row as "Beside the clock", with the details under the clock.
        Column(modifier, horizontalAlignment = Alignment.End) {
            Row(
                Modifier.heightIn(min = IconRowHeight),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Weather stays centered on the icon row even when the date below makes the clock taller.
                if (weather != null) Box(Modifier.height(IconRowHeight), contentAlignment = Alignment.Center) {
                    TemperatureWithIcon(weather, clockStyle)
                }
                Box(Modifier.heightIn(min = IconRowHeight), contentAlignment = Alignment.CenterEnd) { Clock(clockStyle) }
            }
            if (layout == ClockLayout.BLOCK && weather != null) Column(
                Modifier.alpha(weatherAlpha).padding(top = 4.dp).width(0.dp).wrapContentWidth(Alignment.End, unbounded = true),
                horizontalAlignment = Alignment.End,
            ) {
                DetailText(stringResource(weather.description) + " · ${weather.minTemperature}–${weather.maxTemperature}°")
                DetailText(stringResource(R.string.weather_humidity, weather.humidity) + " · " + windText(weather))
            }
        }
        return
    }
    Column(modifier, horizontalAlignment = Alignment.End) {
        Box(Modifier.heightIn(min = IconRowHeight), contentAlignment = Alignment.CenterEnd) { Clock(clockStyle) }
        Spacer(Modifier.height(LabelClearance - IconRowHeight))
        if (weather != null) Box(Modifier.alpha(weatherAlpha).width(0.dp).wrapContentWidth(Alignment.End, unbounded = true)) {
            when (layout) {
                ClockLayout.LINE -> Text(
                    "${weather.temperature}${unit(weather)} · ${stringResource(weather.description)} · " +
                        "${weather.minTemperature}–${weather.maxTemperature}°",
                    fontSize = 18.sp, fontWeight = FontWeight.Light, color = ClockColor, maxLines = 1,
                )
                ClockLayout.MINIMAL -> TemperatureWithIcon(weather, clockStyle)
                ClockLayout.BESIDE, ClockLayout.BLOCK -> Unit
            }
        }
    }
}

private fun unit(weather: Weather) = if (weather.imperial) "°F" else "°C"

@Composable
private fun TemperatureWithIcon(weather: Weather, style: ClockStyle) {
    // Same weight as the clock (Clock style); fixed size, matching the Small clock.
    val size = 22.sp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${weather.temperature}${unit(weather)}", fontSize = size, fontWeight = style.weight.fontWeight(), color = ClockColor)
        Image(painterResource(weather.icon), contentDescription = stringResource(weather.description), modifier = Modifier.size(30.dp))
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
