package app.fugueti.launcher.tv.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.res.stringArrayResource
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.ClockLayout
import app.fugueti.launcher.tv.data.ClockStyle
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import app.fugueti.launcher.tv.data.compassIndex
import kotlinx.coroutines.delay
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
import androidx.compose.ui.text.font.FontStyle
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
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.ui.components.fontWeight
import app.fugueti.launcher.tv.ui.components.Clock

/** Search on the left; Inputs, Sleep, Fugueti and Settings, clock and weather on the right. */
@Composable
fun TopBar(
    weather: Weather?,
    clockLayout: ClockLayout,
    clockStyle: ClockStyle,
    onSearch: () -> Unit,
    onInputs: () -> Unit,
    onSleep: () -> Unit,
    onSettings: () -> Unit,
    onLauncherSettings: () -> Unit,
    /** Shows a "1" badge on the Fugueti icon (an update is available). */
    updateBadge: Boolean = false,
    /** How far the clock and weather hang below the bar (can be negative). */
    onOverflow: (Dp) -> Unit = {},
    /** The grid has scrolled: the weather hanging below the bar fades out so tiles never pass over it. */
    scrolled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Row(Modifier.weight(1f).height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onSearch,
                modifier = Modifier.size(56.dp),
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.92f),
                    focusedContainerColor = Color.White,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(R.string.search_hint),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center).size(28.dp),
                )
            }
            Spacer(Modifier.width(20.dp))
            Text(
                text = stringResource(R.string.search_hint),
                fontSize = 18.sp,
                fontStyle = FontStyle.Italic,
                color = Color.White.copy(alpha = 0.7f),
            )
        }

        Row {
            HomeIcon(R.drawable.ic_inputs, R.string.home_inputs, onInputs)
            HomeIcon(R.drawable.ic_sleep, R.string.home_sleep, onSleep)
            HomeIcon(R.drawable.ic_fugueti, R.string.home_fugueti, onLauncherSettings, badge = updateBadge,
                focusedLabel = if (updateBadge) R.string.update_available else null)
            HomeIcon(R.drawable.ic_settings, R.string.home_settings, onSettings)
        }
        Spacer(Modifier.width(8.dp))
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

/** Round icon; its label shows below only while focused (so it does not push the clock). */
@Composable
private fun HomeIcon(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit, badge: Boolean = false, @StringRes focusedLabel: Int? = null) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp).padding(top = 10.dp)) {
      Box {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(52.dp).onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = Color(0xFF10283A),
            ),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = stringResource(label),
                modifier = Modifier.align(Alignment.Center).size(28.dp),
            )
        }
        // Notification badge, like Android's app-icon dots: a red "1" on the top-right corner.
        if (badge) Box(
            Modifier
                .align(Alignment.TopEnd)
                // Above the focused (scaled) icon, which would otherwise cover it.
                .zIndex(1f)
                .offset(x = 4.dp, y = (-2).dp)
                .size(18.dp)
                .background(Color(0xFFE53935), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("1", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
        Box(Modifier.height(22.dp).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
            // The label may be wider than the icon ("Configurações"): do not clip, overflow centered.
            if (focused) Text(
                stringResource(focusedLabel ?: label),
                fontSize = 12.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.wrapContentWidth(unbounded = true),
            )
        }
    }
}

/** Height of the icon row: the clock and the "beside" layout are centered on it. */
private val IconRowHeight = 72.dp

/** Bottom of a focused icon's label: weather wider than the clock starts below it, never over it. */
private val LabelClearance = 88.dp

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
    if (layout == ClockLayout.BESIDE) {
        Row(
            modifier.heightIn(min = IconRowHeight),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Weather stays centered on the icon row even when the date below makes the clock taller.
            if (weather != null) Box(Modifier.height(IconRowHeight), contentAlignment = Alignment.Center) {
                TemperatureWithIcon(weather, clockStyle)
            }
            Box(Modifier.heightIn(min = IconRowHeight), contentAlignment = Alignment.CenterEnd) { Clock(clockStyle) }
        }
        return
    }
    Column(modifier, horizontalAlignment = Alignment.End) {
        Box(Modifier.heightIn(min = IconRowHeight), contentAlignment = Alignment.CenterEnd) { Clock(clockStyle) }
        Spacer(Modifier.height(LabelClearance - IconRowHeight))
        if (weather != null) Box(Modifier.alpha(weatherAlpha).width(0.dp).wrapContentWidth(Alignment.End, unbounded = true)) {
            when (layout) {
                ClockLayout.ALTERNATING -> AlternatingWeather(weather, clockStyle)
                ClockLayout.LINE -> Text(
                    "${weather.temperature}${unit(weather)} · ${stringResource(weather.description)} · " +
                        "${weather.minTemperature}–${weather.maxTemperature}°",
                    fontSize = 18.sp, fontWeight = FontWeight.Light, color = Color.White, maxLines = 1,
                )
                ClockLayout.BLOCK -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TemperatureWithIcon(weather, clockStyle)
                    Box(Modifier.width(1.dp).height(40.dp).background(Color.White.copy(alpha = 0.4f)))
                    Column {
                        DetailText(stringResource(weather.description) + " · ${weather.minTemperature}–${weather.maxTemperature}°")
                        DetailText(stringResource(R.string.weather_humidity, weather.humidity) + " · " + windText(weather))
                    }
                }
                ClockLayout.MINIMAL -> TemperatureWithIcon(weather, clockStyle)
                ClockLayout.BESIDE -> Unit
            }
        }
    }
}

private fun unit(weather: Weather) = if (weather.imperial) "°F" else "°C"

@Composable
private fun TemperatureWithIcon(weather: Weather, style: ClockStyle) {
    // Same weight as the clock (Clock style); fixed size, matching the Small clock.
    val size = 30.sp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${weather.temperature}${unit(weather)}", fontSize = size, fontWeight = style.weight.fontWeight(), color = Color.White)
        Image(painterResource(weather.icon), contentDescription = stringResource(weather.description), modifier = Modifier.size(40.dp))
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

/** Alternates every 10 s (like the old widget): temperature with icon, and details. */
@Composable
private fun AlternatingWeather(weather: Weather, clockStyle: ClockStyle) {
    val pages = 2
    var page by remember { mutableIntStateOf(0) }
    LaunchedEffect(pages) {
        while (true) {
            delay(10_000)
            page = (page + 1) % pages
        }
    }
    // Fixed height (both pages) so the grid does not jump.
    val height = 64.dp
    // Pages are right-aligned during the fade too (Crossfade pins them to the left, which made the
    // narrower page jump to the right once the transition ended).
    AnimatedContent(
        targetState = page % pages,
        transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) using SizeTransform(clip = false) },
        contentAlignment = Alignment.TopEnd,
        label = "weather",
        modifier = Modifier.height(height),
    ) { p ->
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Top, modifier = Modifier.height(height)) {
            if (p == 0) {
                TemperatureWithIcon(weather, clockStyle)
            } else {
                DetailText(
                    stringResource(R.string.weather_pressure, weather.pressure) + "  " +
                        stringResource(R.string.weather_humidity, weather.humidity),
                )
                DetailText(windText(weather) + "  ${weather.minTemperature}–${weather.maxTemperature} ${unit(weather)}")
                DetailText(stringResource(weather.description))
            }
        }
    }
}

@Composable
private fun DetailText(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Light, color = Color.White, maxLines = 1)
}
