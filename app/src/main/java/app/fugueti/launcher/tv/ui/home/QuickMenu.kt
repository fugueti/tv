package app.fugueti.launcher.tv.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

internal class QuickAction(@DrawableRes val icon: Int, @StringRes val label: Int, val onClick: () -> Unit)

/** What [count] buttons take, with the space up to the first card. */
internal fun quickMenuWidth(count: Int) = ButtonSize * count + ButtonGap * (count - 1) + 20.dp

/**
 * The small round buttons left of the apps or of a row (◀ held on its first item). It opens on the last one,
 * next to the items; the focused one shows its name. ▶ past the last one, or Back, closes it.
 */
@Composable
internal fun QuickMenu(
    actions: List<QuickAction>,
    onClose: () -> Unit,
    /** ▲ or ▼ left the buttons: the focus is already where it should be. */
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val endKey = if (rtl) Key.DirectionLeft else Key.DirectionRight
    val startKey = if (rtl) Key.DirectionRight else Key.DirectionLeft
    val focus = remember(actions.size) { List(actions.size) { FocusRequester() } }
    LaunchedEffect(Unit) { focus.last().tryFocus() }
    var hasFocus by remember { mutableStateOf(false) }
    Row(
        // Its own group: onFocusChanged then sees all the buttons, so going between them is not leaving.
        modifier.onFocusChanged { f -> if (hasFocus && !f.hasFocus) onLeave(); hasFocus = f.hasFocus }.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGap),
    ) {
        actions.forEachIndexed { i, action ->
            var focused by remember { mutableStateOf(false) }
            val label = stringResource(action.label)
            Box(Modifier.size(ButtonSize)) {
                Surface(
                    onClick = action.onClick,
                    modifier = Modifier.fillMaxSize().focusRequester(focus[i])
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent { e ->
                            // Moved by hand: focus search skips the buttons. Not the repeats of the ◀ still held that opened them.
                            val pressed = e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0
                            when (e.key) {
                                endKey -> { if (pressed) { if (i == actions.lastIndex) onClose() else focus[i + 1].tryFocus() }; true }
                                startKey -> { if (pressed && i > 0) focus[i - 1].tryFocus(); true }
                                Key.Back -> { if (e.type == KeyEventType.KeyUp) onClose(); true }
                                else -> false
                            }
                        },
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.15f), contentColor = Color.White,
                        focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                    ),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(painterResource(action.icon), contentDescription = label, modifier = Modifier.size(16.dp))
                    }
                }
                // Wider than its button, and never in the way of the layout.
                if (focused) Text(
                    label, fontSize = 12.sp, color = Color.White, maxLines = 1, softWrap = false,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = ButtonSize + 5.dp).wrapContentSize(unbounded = true),
                )
            }
        }
    }
}

internal val ButtonSize = 32.dp
private val ButtonGap = 10.dp
