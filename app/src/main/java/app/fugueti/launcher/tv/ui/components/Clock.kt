package app.fugueti.launcher.tv.ui.components

import android.text.format.DateFormat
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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

/** The clock in the [style] chosen in Fugueti → Clock & Weather → Clock layout. */
@Composable
fun Clock(style: ClockStyle, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val step = if (style.seconds) 1_000L else 60_000L
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(step) {
        while (true) {
            now = System.currentTimeMillis()
            delay(step - now % step)
        }
    }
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
    val hours = remember(hourPattern, locale) { SimpleDateFormat(hourPattern, locale) }.format(date)
    val minutes = remember(locale) { SimpleDateFormat("mm", locale) }.format(date)
    val seconds = remember(locale) { SimpleDateFormat("ss", locale) }.format(date)
    val amPm = if (is24) null else remember(locale) { SimpleDateFormat("a", locale) }.format(date)
    val dateText = if (style.date == ClockDate.NONE) null else remember(locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }.format(date)

    val fontSize = style.size.fontSize()
    val weight = style.weight.fontWeight()
    // Tight line height: the clock is centered on the icon row, the font's default leading is too tall.
    val textStyle = TextStyle(fontFamily = FuguetiFont, fontSize = fontSize, fontWeight = weight, color = Color.White, lineHeight = fontSize * 1.05f)
    // Date and AM/PM scale with the time, but never below the weather detail text (13 sp).
    val small = TextStyle(fontFamily = FuguetiFont, fontSize = maxOf(fontSize.value * 0.3f, 13f).sp, fontWeight = FontWeight.Light, color = Color.White)

    val time: @Composable () -> Unit = {
        Text(hours + sep + minutes + if (style.seconds) "$sep$seconds" else "", style = textStyle)
    }
    val timeWithAmPm: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
        ClockDate.BELOW -> Column(modifier, horizontalAlignment = Alignment.End) {
            timeWithAmPm()
            Text(dateText!!, style = small)
        }
        ClockDate.NONE -> Column(modifier, horizontalAlignment = Alignment.End) { timeWithAmPm() }
    }
}

/** Clock size in sp; the weather temperature follows it too. */
fun ClockSize.fontSize() = when (this) {
    ClockSize.SMALL -> 30.sp
    ClockSize.MEDIUM -> 54.sp
    ClockSize.LARGE -> 68.sp
}

fun ClockWeight.fontWeight() = when (this) {
    ClockWeight.THIN -> FontWeight.Thin
    ClockWeight.LIGHT -> FontWeight.Light
    ClockWeight.REGULAR -> FontWeight.Normal
    ClockWeight.BOLD -> FontWeight.Bold
}
