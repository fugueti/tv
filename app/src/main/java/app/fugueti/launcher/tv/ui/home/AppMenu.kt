package app.fugueti.launcher.tv.ui.home

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R

data class MenuAction(@StringRes val label: Int, val onClick: () -> Unit)

/**
 * White menu attached to the card (Sony TV style) with the home screen visible behind it.
 * Must be called inside the card's layout, which acts as the anchor.
 */
@Composable
fun AppMenu(actions: List<MenuAction>, onDismiss: () -> Unit) {
    val gap = with(LocalDensity.current) { 16.dp.roundToPx() }
    val firstItem = remember { FocusRequester() }
    // A long press ends with an OK key-up that would reach the freshly opened menu and trigger
    // the first item; clicks right after opening are ignored.
    val openedAt = remember { SystemClock.uptimeMillis() }

    Popup(
        popupPositionProvider = remember(gap) { BesideAnchor(gap) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier
                .width(240.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .padding(vertical = 8.dp),
        ) {
            actions.forEachIndexed { index, action ->
                Surface(
                    onClick = {
                        if (SystemClock.uptimeMillis() - openedAt > 400) {
                            onDismiss()
                            action.onClick()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(firstItem) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(0.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Color(0xFF202124),
                        focusedContainerColor = Color(0xFFE3E5E8),
                        focusedContentColor = Color.Black,
                    ),
                ) {
                    Text(
                        text = stringResource(action.label),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { firstItem.requestFocus() } }
}

/** To the right of the card if it fits, otherwise to the left. Aligned with the card's top. */
private class BesideAnchor(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val right = anchorBounds.right + gap
        val x = if (right + popupContentSize.width <= windowSize.width) right
        else (anchorBounds.left - gap - popupContentSize.width).coerceAtLeast(0)
        val y = anchorBounds.top.coerceAtMost(windowSize.height - popupContentSize.height).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}
