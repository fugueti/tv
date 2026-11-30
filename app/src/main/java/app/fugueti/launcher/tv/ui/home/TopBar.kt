package app.fugueti.launcher.tv.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.res.stringArrayResource
import app.fugueti.launcher.tv.data.WindUnit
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
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.ui.components.Clock

/** Search on the left; Inputs, Sleep, Fugueti and Settings, clock and weather on the right. */
@Composable
fun TopBar(
    weather: Weather?,
    onSearch: () -> Unit,
    onInputs: () -> Unit,
    onSleep: () -> Unit,
    onSettings: () -> Unit,
    onLauncherSettings: () -> Unit,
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

        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            HomeIcon(R.drawable.ic_inputs, R.string.home_inputs, onInputs)
            HomeIcon(R.drawable.ic_sleep, R.string.home_sleep, onSleep)
            HomeIcon(R.drawable.ic_fugueti, R.string.home_fugueti, onLauncherSettings)
            HomeIcon(R.drawable.ic_settings, R.string.home_settings, onSettings)
        }
        Spacer(Modifier.width(20.dp))
        // Fixed width: the weather pages differ in width and must not push the icons around.
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(200.dp)) {
            Clock()
            if (weather != null) WeatherLine(weather)
        }
    }
}

/** Round icon; its label shows below only while focused (so it does not push the clock). */
@Composable
private fun HomeIcon(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(60.dp).padding(top = 10.dp)) {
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
        Box(Modifier.height(22.dp).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
            // The label may be wider than the icon ("Configurações"): do not clip, overflow centered.
            if (focused) Text(
                stringResource(label),
                fontSize = 12.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.wrapContentWidth(unbounded = true),
            )
        }
    }
}

/**
 * Weather below the clock, alternating every 10 s (like the old widget): temperature with icon,
 * and details (pressure, humidity, wind, low–high, description).
 */
@Composable
private fun WeatherLine(weather: Weather) {
    val pages = 2
    var page by remember { mutableIntStateOf(0) }
    LaunchedEffect(pages) {
        while (true) {
            delay(10_000)
            page = (page + 1) % pages
        }
    }
    val unit = if (weather.imperial) "°F" else "°C"
    Crossfade(targetState = page % pages, animationSpec = tween(500), label = "weather", modifier = Modifier.height(64.dp)) { p ->
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center, modifier = Modifier.height(64.dp)) {
            when (p) {
                0 -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${weather.temperature}$unit", fontSize = 30.sp, fontWeight = FontWeight.Light, color = Color.White)
                    Image(painterResource(weather.icon), contentDescription = stringResource(weather.description), modifier = Modifier.size(40.dp))
                }
                else -> {
                    val compass = stringArrayResource(R.array.compass)
                    val wind = stringResource(
                        when (weather.windUnit) {
                            WindUnit.KMH -> R.string.weather_wind_kmh
                            WindUnit.MS -> R.string.weather_wind_ms
                            WindUnit.MPH -> R.string.weather_wind_mph
                        },
                        weather.windSpeed,
                    )
                    DetailText(
                        stringResource(R.string.weather_pressure, weather.pressure) + "  " +
                            stringResource(R.string.weather_humidity, weather.humidity),
                    )
                    DetailText(
                        stringResource(R.string.weather_wind, compass[compassIndex(weather.windDirection)], wind) +
                            "  ${weather.minTemperature}–${weather.maxTemperature} $unit",
                    )
                    DetailText(stringResource(weather.description))
                }
            }
        }
    }
}

@Composable
private fun DetailText(text: String) {
    Text(text, fontSize = 13.sp, color = Color.White, maxLines = 1)
}
