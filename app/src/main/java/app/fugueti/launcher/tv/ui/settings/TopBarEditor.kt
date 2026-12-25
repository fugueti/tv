package app.fugueti.launcher.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.ChooseEdit
import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.TopBarItem
import app.fugueti.launcher.tv.data.TopBarLayout
import app.fugueti.launcher.tv.data.TopBarPill
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.ui.components.RoundAppContent
import app.fugueti.launcher.tv.ui.home.HomeUiState
import app.fugueti.launcher.tv.ui.home.requesterOf
import app.fugueti.launcher.tv.ui.home.topBarItemIcon
import app.fugueti.launcher.tv.ui.home.topBarItemName
import app.fugueti.launcher.tv.ui.theme.FuguetiInk
import app.fugueti.launcher.tv.ui.theme.FuguetiLight

private fun HomeUiState.appOf(entry: String): InstalledApp? =
    if (!entry.startsWith(TopBarLayout.APP)) null else entry.removePrefix(TopBarLayout.APP).let { pkg -> allApps.firstOrNull { it.packageName == pkg } }

/** Shortcuts and pinned apps: OK shows or hides, ◀ ▶ moves. */
@Composable
internal fun ShortcutsEditor(state: HomeUiState, onChange: (TopBarLayout) -> Unit, onFocus: (String?) -> Unit) {
    val layout = state.settings.topBar
    val start = remember { layout.editOrder { pkg -> state.allApps.any { it.packageName == pkg } } }
    BarList(
        order = start,
        shown = remember { start.filter { layout.isEntryShown(it) }.toSet() },
        hidden = remember { start.count { !layout.isEntryShown(it) } },
        onChange = { order, shown -> onChange(layout.edited(order, shown)) },
        onFocus = onFocus,
        canHide = { it != TopBarItem.FUGUETI.name },
        label = { entry -> state.appOf(entry)?.label ?: stringResource(topBarItemName(TopBarItem.valueOf(entry))) },
        note = { if (it == TopBarItem.FUGUETI.name) stringResource(R.string.topbar_always) else null },
        icon = { entry, size -> EntryIcon(entry, state, size) },
    )
}

/** The bar's pills (profile, shortcuts, search, plugin title), the same way. */
@Composable
internal fun PillsEditor(state: HomeUiState, onChange: (TopBarLayout) -> Unit, onFocus: (String?) -> Unit) {
    val layout = state.settings.topBar
    fun itemOf(key: String) = TopBarPill.valueOf(key).takeIf { it != TopBarPill.SHORTCUTS }?.items?.single()
    BarList(
        order = remember { layout.pills.map { it.name } },
        shown = remember { layout.pills.filter { p -> itemOf(p.name)?.let(layout::isShown) ?: true }.map { it.name }.toSet() },
        onChange = { order, shown ->
            val base = layout.copy(pills = order.map(TopBarPill::valueOf))
            onChange(order.mapNotNull { k -> itemOf(k)?.let { it to (k in shown) } }.fold(base) { l, (item, on) -> l.withShown(item, on) })
        },
        onFocus = onFocus,
        canHide = { itemOf(it) != null },
        label = { stringResource(itemOf(it)?.let(::topBarItemName) ?: R.string.topbar_shortcuts) },
        note = { if (itemOf(it) == TopBarItem.OPEN_TITLE) stringResource(R.string.topbar_plugin_only) else null },
        icon = { k, size -> Icon(painterResource(itemOf(k)?.let(::topBarItemIcon) ?: R.drawable.ic_all_apps), contentDescription = null, modifier = Modifier.size(size)) },
    )
}

/**
 * One list for both screens. Order and switches are its own while it is open, so what is turned off
 * stays where it is (and can be turned back on), and held keys never work on an old order.
 */
@Composable
private fun BarList(
    order: List<String>,
    shown: Set<String>,
    /** How many at the end of [order] go under "Hidden". */
    hidden: Int = 0,
    onChange: (List<String>, Set<String>) -> Unit,
    onFocus: (String?) -> Unit,
    canHide: (String) -> Boolean,
    label: @Composable (String) -> String,
    note: @Composable (String) -> String?,
    icon: @Composable (String, Dp) -> Unit,
) {
    var edit by remember { mutableStateOf(ChooseEdit(order.dropLast(hidden), emptyMap(), order.takeLast(hidden))) }
    val entries = edit.grid + edit.hidden
    var on by remember { mutableStateOf(shown) }
    var moved by remember { mutableStateOf<String?>(null) }
    val focus = remember { mutableMapOf<String, FocusRequester>() }
    val view = remember { order.associateWith { BringIntoViewRequester() } }
    // The moved row keeps the focus and stays on screen.
    LaunchedEffect(entries) {
        val k = moved ?: return@LaunchedEffect
        runCatching { focus[k]?.requestFocus() }
        withFrameNanos { }
        view[k]?.bringIntoView()
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        entries.forEach { k -> key(k) {
            if (k == edit.hidden.firstOrNull()) HiddenTitle()
            val isOn = k in on
            MenuRow(
                dense = true,
                onClick = {
                    if (canHide(k)) {
                        on = if (isOn) on - k else on + k
                        onChange(entries, on)
                    }
                },
                leadingContent = { Box(Modifier.alpha(if (isOn) 1f else 0.5f)) { icon(k, 20.dp) } },
                headlineContent = { Text(label(k), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alpha(if (isOn) 1f else 0.6f)) },
                supportingContent = note(k)?.let { { Text(it, maxLines = 2) } },
                trailingContent = { if (canHide(k)) Switch(checked = isOn, onCheckedChange = null) },
                modifier = Modifier.bringIntoViewRequester(view.getValue(k))
                    .focusRequester(focus.requesterOf(k))
                    .onFocusChanged { if (it.isFocused) onFocus(k) }
                    .onPreviewKeyEvent { e ->
                        val step = when (e.key) {
                            Key.DirectionLeft -> -1
                            Key.DirectionRight -> 1
                            else -> return@onPreviewKeyEvent false
                        }
                        val next = edit.moved(k, step, free = k in on)
                        if (e.type == KeyEventType.KeyDown && next !== edit) {
                            moved = k
                            edit = next
                            onChange(next.grid + next.hidden, on)
                        }
                        true
                    },
            )
        } }
    }
}

@Composable
private fun EntryIcon(entry: String, state: HomeUiState, size: Dp) {
    val app = state.appOf(entry)
    if (app != null) Box(Modifier.size(size).clip(CircleShape)) { RoundAppContent(app) }
    else Icon(painterResource(topBarItemIcon(TopBarItem.valueOf(entry))), contentDescription = null, modifier = Modifier.size(size))
}

/** The bar in small, at the top of its settings: the panel covers the real one when the clock is on the left. */
@Composable
internal fun BarPreview(state: HomeUiState, focused: String?) {
    val layout = state.settings.topBar
    val pills = layout.pills.filter { p ->
        p == TopBarPill.SHORTCUTS || layout.isShown(p.items.single()) &&
            (p != TopBarPill.OPEN_TITLE || state.settings.wallpaperBase == WallpaperBase.PLUGIN)
    }
    val entries = layout.entries.filter { if (it.startsWith(TopBarLayout.APP)) state.appOf(it) != null else layout.isEntryShown(it) }
    // Everything fits the panel: with many shortcuts the icons get smaller.
    val icon = (minOf(26f, (PreviewWidth.value - pills.size * 14f) / (entries.size + pills.size - 1)) - 6f).dp * (0.86f + 0.07f * layout.size)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).height(48.dp).background(MenuCard, MenuShape),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pills.forEach { pill ->
            val lit = focused == pill.name
            Row(
                Modifier.background(if (lit) Lit else Color(layout.tint.rgb).copy(alpha = layout.alpha), CircleShape).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val items = if (pill == TopBarPill.SHORTCUTS) entries else pill.items.map { it.name }
                items.forEach { entry ->
                    val entryLit = lit || focused == entry
                    Box(Modifier.background(if (entryLit) Lit else Color.Transparent, CircleShape).padding(3.dp)) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.tv.material3.LocalContentColor provides if (entryLit) FuguetiInk else Color.White.copy(alpha = 0.85f),
                        ) { EntryIcon(entry, state, icon) }
                    }
                }
            }
        }
    }
}

private val Lit = FuguetiLight
/** The panel less its own margins. */
private val PreviewWidth = 340.dp
