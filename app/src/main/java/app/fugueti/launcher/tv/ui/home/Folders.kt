package app.fugueti.launcher.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.ui.components.RoundAppContent
import androidx.tv.material3.MaterialTheme
import app.fugueti.launcher.tv.ui.settings.MenuFieldStyle
import app.fugueti.launcher.tv.ui.settings.leaveDown
import app.fugueti.launcher.tv.ui.settings.menuField
import app.fugueti.launcher.tv.ui.theme.FuguetiCard
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight
import app.fugueti.launcher.tv.ui.theme.FuguetiPanel


/** A folder tile: its first apps' icons, 2×2 on icon tiles, in a line on banners. */
@Composable
fun FolderContent(folder: InstalledApp, round: Boolean, square: Boolean, columns: Int) {
    val apps = folder.folderApps.orEmpty()
    val inner = app.fugueti.launcher.tv.ui.components.LocalTileInner.current
    // The top bar's color and opacity (Fugueti > Top bar > Look), like the menus.
    Box(Modifier.fillMaxSize().background(LocalPillColor.current), contentAlignment = Alignment.Center) {
        if (round) {
            // Inside a circle the 2×2 block must stay within the inscribed square.
            Column(
                Modifier.fillMaxSize().padding((if (square) 12.dp else 18.dp) * inner),
                verticalArrangement = Arrangement.spacedBy(4.dp * inner),
            ) {
                apps.take(4).chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp * inner)) {
                        pair.forEach { MiniIcon(it, square, columns, Modifier.weight(1f)) }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp * inner, vertical = 12.dp * inner), horizontalArrangement = Arrangement.spacedBy(4.dp * inner, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                apps.take(4).forEach { MiniIcon(it, square = true, columns = columns, modifier = Modifier.weight(1f, fill = false)) }
            }
        }
    }
}

@Composable
private fun MiniIcon(app: InstalledApp, square: Boolean, columns: Int, modifier: Modifier) {
    Box(modifier.aspectRatio(1f).clip(if (square) RoundedCornerShape(22) else CircleShape)) {
        RoundAppContent(app, square, columns)
    }
}

/**
 * An open folder, under its grid row: the folder's name and its apps on the grid's own columns,
 * over a light panel that reaches a little past the grid's edges. The first app takes the focus.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun FolderRow(
    folder: InstalledApp,
    columns: Int,
    tile: Dp,
    gap: Dp,
    rowGap: Dp,
    /** A last tile after the apps ("+" to add more), or null. */
    addTile: (@Composable (Modifier) -> Unit)? = null,
    /** Left and Right go on to the previous and next line, like the grid, and stop at the ends. */
    navigate: Boolean = true,
    cell: @Composable (index: Int, app: InstalledApp, modifier: Modifier) -> Unit,
) {
    val cellFocus = remember { mutableListOf<FocusRequester>() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val whole = remember { BringIntoViewRequester() }
    LaunchedEffect(folder.packageName) {
        withFrameNanos { }
        cellFocus.firstOrNull().tryFocus()
        // The whole folder (and its names) on screen, not only the focused tile.
        withFrameNanos { }
        whole.bringIntoView()
    }
    val rowColor = LocalPillColor.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tileWidth = minOf(tile, (maxWidth - gap * (columns - 1)) / columns)
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    val out = 16.dp.toPx()
                    drawRoundRect(rowColor, Offset(-out, 0f), Size(size.width + 2 * out, size.height), CornerRadius(16.dp.toPx()))
                }
                .bringIntoViewRequester(whole)
                .padding(top = 12.dp, bottom = rowGap),
        ) {
            Text(folder.label, style = homeTextStyle(15), color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(bottom = 14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(rowGap)) {
            // null: the "+" tile's cell.
            val cells: List<InstalledApp?> = folder.folderApps.orEmpty() + if (addTile != null) listOf(null) else emptyList()
            cellFocus.growTo(cells.size)
            cells.chunked(columns).forEachIndexed { r, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    line.forEachIndexed { c, app ->
                        val i = r * columns + c
                        val m = Modifier.width(tileWidth).focusRequester(cellFocus[i]).onPreviewKeyEvent { e ->
                            if (!navigate || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val to = when (e.key) {
                                if (rtl) Key.DirectionRight else Key.DirectionLeft -> if (c == 0) i - 1 else return@onPreviewKeyEvent false
                                if (rtl) Key.DirectionLeft else Key.DirectionRight -> if (c == line.lastIndex) i + 1 else return@onPreviewKeyEvent false
                                else -> return@onPreviewKeyEvent false
                            }
                            if (to in cells.indices) cellFocus[to].tryFocus()
                            // Consumed at the ends too: Left here is not the screen's edge.
                            true
                        }
                        if (app != null) cell(i, app, m) else addTile?.invoke(m)
                    }
                }
            }
            }
        }
    }
}

/** Name of a new or renamed folder: the TV keyboard opens on it; OK/Done saves. */
@Composable
fun FolderNameDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    // Empty, with the current name as the hint: typing never has to delete it first; empty keeps it.
    var text by remember { mutableStateOf(TextFieldValue("")) }
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val save = { onSave(text.text); onDismiss() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(460.dp).clip(RoundedCornerShape(16.dp)).background(FuguetiPanel).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.folder_name), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = MenuFieldStyle,
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                decorationBox = { inner ->
                    Box {
                        if (text.text.isEmpty()) Text(initial, fontSize = 18.sp, color = Color.White.copy(alpha = 0.45f))
                        inner()
                    }
                },
                modifier = Modifier
                    .leaveDown()
                    .focusRequester(field)
                    .menuField(),
            )
            Surface(
                onClick = save,
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = FuguetiCard, contentColor = Color.White,
                    focusedContainerColor = FuguetiLight, focusedContentColor = FuguetiInk,
                ),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.folder_save), fontSize = 16.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
            }
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { field.requestFocus() }
        keyboard?.show()
    }
}

private fun MutableList<FocusRequester>.growTo(count: Int) {
    while (size < count) add(FocusRequester())
}
