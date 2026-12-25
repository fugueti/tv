package app.fugueti.launcher.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.ui.theme.FuguetiFont

// What every settings page is made of. A page does not style its own rows, notes or fields.

/** Where the text of rows, titles and notes starts. */
internal val MenuInset = 16.dp

/** Previews, fields, keys and tiles. */
internal val MenuShape = RoundedCornerShape(8.dp)
internal val MenuCard = Color.White.copy(alpha = 0.07f)
internal const val MenuTileScale = 1.08f

/** What the keys do on the focused row, for the line under the page's title; null = the page's own. */
internal val LocalRowHint = staticCompositionLocalOf<MutableState<Int?>?> { null }

/** The one row of the settings. [dense]: for the long lists (apps, rows, shortcuts). It does not grow with the focus: the list would cut it. */
@Composable
internal fun MenuRow(
    onClick: () -> Unit,
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dense: Boolean = false,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val scale = ListItemDefaults.scale(focusedScale = 1f)
    if (!dense) ListItem(
        selected = false, onClick = onClick, headlineContent = headlineContent, modifier = modifier, enabled = enabled, scale = scale,
        supportingContent = supportingContent, leadingContent = leadingContent?.let { c -> { c() } }, trailingContent = trailingContent,
    ) else DenseListItem(
        selected = false, onClick = onClick, headlineContent = { Box(Modifier.padding(start = if (leadingContent == null) DenseInset else 0.dp)) { headlineContent() } },
        modifier = modifier, enabled = enabled, scale = scale, supportingContent = supportingContent,
        // The dense row's own margin is smaller: the same as the other rows'.
        leadingContent = leadingContent?.let { c -> { Box(Modifier.padding(start = DenseInset)) { c() } } },
        trailingContent = trailingContent?.let { c -> { Box(Modifier.padding(end = DenseInset)) { c() } } },
    )
}

private val DenseInset = 4.dp

/** Every text that is not a row: hints, explanations, section names. */
@Composable
internal fun MenuNote(text: String, modifier: Modifier = Modifier) =
    Text(text, fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f), modifier = modifier.padding(horizontal = MenuInset))

internal val MenuFieldStyle = TextStyle(fontFamily = FuguetiFont, color = Color.White, fontSize = 18.sp)

/** Box of every text field. */
internal fun Modifier.menuField() = fillMaxWidth().clip(MenuShape).background(Color.White.copy(alpha = 0.12f)).padding(MenuInset)

/** ▼ goes on to the Save button: a text field keeps the arrows to itself. */
@Composable
internal fun Modifier.leaveDown(): Modifier {
    val focus = LocalFocusManager.current
    return onPreviewKeyEvent { e ->
        if (e.key != Key.DirectionDown) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown) focus.moveFocus(FocusDirection.Down)
        true
    }
}
