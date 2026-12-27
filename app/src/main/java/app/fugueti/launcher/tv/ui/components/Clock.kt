package app.fugueti.launcher.tv.ui.components

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.TimeZone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.data.ClockDate
import app.fugueti.launcher.tv.data.ClockFormat
import app.fugueti.launcher.tv.data.ClockSeparator
import app.fugueti.launcher.tv.data.ClockSize
import app.fugueti.launcher.tv.data.ClockStyle
import app.fugueti.launcher.tv.data.ClockWeight
import app.fugueti.launcher.tv.ui.theme.FuguetiFont
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The clock in the [style] chosen in Fugueti → Clock & Weather → Clock. */
@Composable
fun Clock(
    style: ClockStyle,
    modifier: Modifier = Modifier,
    /** The date under the clock hangs below the bar: it fades out (like the weather) when the grid scrolls under it. */
    belowAlpha: () -> Float = { 1f },
) {
    val context = LocalContext.current
    // Minutes only: a seconds option redrew the top bar every second (removed for slow TVs).
    val (now, zone) = rememberWallClock(60_000L)
    val is24 = when (style.format) {
        ClockFormat.SYSTEM -> DateFormat.is24HourFormat(context)
        ClockFormat.H24 -> true
        ClockFormat.H12 -> false
    }
    val locale: Locale = LocalConfiguration.current.locales[0]
    val sep = when (style.separator) {
        ClockSeparator.COLON -> ":"
        ClockSeparator.SPACE -> " "
        ClockSeparator.DOT -> "·"
    }
    val hourPattern = if (is24) "HH" else "h"
    val date = Date(now)
    // Formatters capture the time zone when created: rebuilt when it changes.
    val hours = remember(hourPattern, locale, zone) { SimpleDateFormat(hourPattern, locale) }.format(date)
    val minutes = remember(locale, zone) { SimpleDateFormat("mm", locale) }.format(date)
    val amPm = if (is24) null else remember(locale, zone) { SimpleDateFormat("a", locale) }.format(date)
    val dateText = if (style.date == ClockDate.NONE) null else remember(locale, zone) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }.format(date)

    val fontSize = style.size.fontSize()
    val weight = style.weight.fontWeight()
    // Tight line height: the clock is centered on the icon row, the font's default leading is too tall.
    val textStyle = TextStyle(fontFamily = FuguetiFont, fontSize = fontSize, fontWeight = weight, color = ClockColor, lineHeight = fontSize * 1.05f)
    // Date and AM/PM scale with the time, but never below the weather detail text (13 sp).
    val small = TextStyle(fontFamily = FuguetiFont, fontSize = maxOf(fontSize.value * 0.3f, 13f).sp, fontWeight = FontWeight.Light, color = ClockColor)

    // Measured, not by size: the date stays only when time + date fit in the bar's height.
    val density = LocalDensity.current
    var columnHeight by remember(style) { mutableIntStateOf(0) }
    val dateBelowFits = style.date == ClockDate.BELOW && columnHeight > 0 &&
        with(density) { columnHeight.toDp() } <= ClockFitHeight
    val time: @Composable () -> Unit = {
        Text(hours + sep + minutes, style = textStyle)
    }
    val timeWithAmPm: @Composable () -> Unit = {
        val bottom = LocalClockBottom.current.takeUnless { dateBelowFits }
        Row(
            Modifier.onGloballyPositioned { bottom?.floatValue = it.boundsInWindow().bottom },
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            time()
            if (amPm != null) Text(amPm, style = small)
        }
    }
    when (style.date) {
        ClockDate.LEFT -> Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(dateText!!, style = small)
            timeWithAmPm()
        }
        ClockDate.RIGHT -> Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            timeWithAmPm()
            Text(dateText!!, style = small)
        }
        ClockDate.BELOW -> Column(
            modifier.onSizeChanged { columnHeight = it.height }, horizontalAlignment = Alignment.End,
        ) {
            timeWithAmPm()
            // Fits in the bar: it stays (scrolled tiles stop under it). Otherwise it hangs over the
            // grid and fades out with the weather.
            val bottom = LocalClockBottom.current
            Text(
                dateText!!, style = small,
                modifier = if (dateBelowFits) Modifier.onGloballyPositioned { bottom?.floatValue = it.boundsInWindow().bottom }
                else Modifier.graphicsLayer { alpha = belowAlpha() },
            )
        }
        ClockDate.NONE -> Column(modifier, horizontalAlignment = Alignment.End) { timeWithAmPm() }
    }
}

/** Time + date taller than this hang below the top bar's icon row. */
private val ClockFitHeight = 72.dp

/** Where the home screen wants the bottom of the clock's digits (window px), to stop scrolled tiles above it. */
val LocalClockBottom = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableFloatState?> { null }

/**
 * Current time (ms) and time zone id, updated on every [step] boundary.
 *
 * `delay` counts uptime, which stops while the TV is in standby (TCL/Realtek TVs suspend to RAM and
 * keep the launcher alive): on wake-up the clock would show the time it went to sleep until the
 * pending delay ran out. So the time is also re-read, and the loop restarted, whenever the screen
 * comes back (Activity started, SCREEN_ON) or the system clock or time zone changes.
 */
@Composable
private fun rememberWallClock(step: Long): Pair<Long, String> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var zone by remember { mutableStateOf(TimeZone.getDefault().id) }
    var wakeups by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) TimeZone.setDefault(null)
                zone = TimeZone.getDefault().id
                wakeups++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        // System broadcasts: they reach a non-exported receiver.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(step, wakeups, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(step - now % step)
            }
        }
    }
    return now to zone
}

/** Clock, date and weather share one color: soft white, like Google TV's clock. */
val ClockColor = Color.White.copy(alpha = 0.9f)

/** Clock size in sp; the weather temperature follows it too. */
fun ClockSize.fontSize() = when (this) {
    ClockSize.SMALL -> 22.sp
    ClockSize.MEDIUM -> 54.sp
    ClockSize.LARGE -> 68.sp
}

fun ClockWeight.fontWeight() = when (this) {
    ClockWeight.THIN -> FontWeight.Thin
    ClockWeight.LIGHT -> FontWeight.Light
    ClockWeight.REGULAR -> FontWeight.Normal
    ClockWeight.BOLD -> FontWeight.Bold
}
