package app.fugueti.launcher.tv.ui.settings

import app.fugueti.launcher.tv.data.customIconFile
import androidx.tv.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import android.content.ComponentName
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.IconChoice
import app.fugueti.launcher.tv.system.IconPacks
import app.fugueti.launcher.tv.ui.components.LocalAppImageLoader
import app.fugueti.launcher.tv.ui.home.HomeUiState
import app.fugueti.launcher.tv.ui.home.HomeViewModel
import app.fugueti.launcher.tv.ui.theme.FuguetiFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Long press → Change image: icons of an installed pack for one app. The pack's own match and
 * names like the app's come first; the search filters the whole pack by name.
 */
@Composable
fun AppIconPicker(packageName: String, state: HomeUiState, viewModel: HomeViewModel, firstFocus: FocusRequester, onPickImage: (String) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val loader = LocalAppImageLoader.current
    val app = state.allApps.firstOrNull { it.packageName == packageName }
    if (loader == null || app == null) {
        // Nothing to pick for (the app went away): close instead of an empty, unfocusable panel.
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val component = ComponentName(app.packageName, app.activityName)
    // PackageManager queries off the main thread: the panel opens at once, the pack row fills in.
    val packs by produceState(emptyList<IconPacks.Pack>()) { value = withContext(Dispatchers.IO) { IconPacks.installed(context) } }
    val current = state.settings.appIcons[packageName]?.let(IconChoice::parse)
    // -1 until the user cycles: the pack the app (or the home) uses.
    var chosenIndex by remember { mutableStateOf(-1) }
    val packIndex = if (chosenIndex >= 0) chosenIndex else {
        val start = current?.pack ?: state.settings.iconPack
        packs.indexOfFirst { it.packageName == start }.coerceAtLeast(0)
    }
    // Packs only browsed here are not kept in memory once the picker closes.
    DisposableEffect(Unit) { onDispose { loader.trimPacks() } }
    var query by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var editing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(false) }
    val searchButton = remember { FocusRequester() }
    // First tile of the results, for Down from the search field.
    val gridFirst = remember { FocusRequester() }
    var toGrid by remember { mutableStateOf(false) }
    val pack = packs.getOrNull(packIndex)
    val loaded by produceState<IconPacks.Loaded?>(null, pack) {
        value = pack?.let { withContext(Dispatchers.IO) { loader.loadedPack(it.packageName) } }
    }
    // Filtered off the main thread: big packs have ~10k names.
    val names by produceState(emptyList<String>(), loaded, query) {
        val l = loaded ?: run { value = emptyList(); return@produceState }
        value = withContext(Dispatchers.Default) {
            val q = normalize(query)
            if (q.isNotEmpty()) l.all.filter { q in normalize(it) }
            else {
                val label = normalize(app.label)
                val suggested = listOfNotNull(l.match(component, app.label)) + l.all.filter { label.length >= 3 && label in normalize(it) }
                (suggested + l.all).distinct()
            }
        }
    }

    // Its own focus group: the panel's "never leave" rule must apply to the whole picker, not to the grid.
    Column(Modifier.fillMaxSize().focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(app.label, fontSize = 15.sp, color = Color.White.copy(alpha = 0.7f))
        SettingRow(R.string.icon_pack, pack?.label ?: stringResource(R.string.icon_pack_none), enabled = packs.size > 1,
            modifier = Modifier.focusRequester(firstFocus)) {
            chosenIndex = (packIndex + 1) % packs.size
        }
        if (pack == null) {
            Text(stringResource(R.string.icon_pack_get), fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
        }
        // A button until OK: moving through it with the D-pad must not open the keyboard.
        if (!editing) Box(Modifier.fillMaxWidth().focusRequester(searchButton)) { Surface(
            onClick = { editing = true },
            modifier = Modifier.fillMaxWidth(),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.12f), focusedContainerColor = Color.White.copy(alpha = 0.9f)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            Text(
                text = "\u2315  " + query.ifEmpty { stringResource(R.string.icon_search) },
                fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = androidx.tv.material3.LocalContentColor.current.copy(alpha = if (query.isEmpty()) 0.6f else 1f),
                modifier = Modifier.padding(14.dp),
            )
        } } else {
            val field = remember { FocusRequester() }
            val done = { keyboard?.hide(); editing = false }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = FuguetiFont, color = Color.White, fontSize = 18.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { done() }),
                modifier = Modifier.onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && (it.key == Key.DirectionDown || it.key == Key.DirectionUp || it.key == Key.Back)) {
                        // Down goes on to the results; Up and Back return to the search button.
                        toGrid = it.key == Key.DirectionDown
                        done(); true
                    } else false
                }.focusRequester(field).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.2f)).padding(14.dp),
            )
            androidx.compose.runtime.LaunchedEffect(Unit) { field.requestFocus(); keyboard?.show() }
        }
        // Back from typing: focus returns to the search button.
        androidx.compose.runtime.LaunchedEffect(editing) {
            if (!editing && typed) {
                val target = if (toGrid) gridFirst else searchButton
                toGrid = false
                withFrameNanos { }
                if (runCatching { target.requestFocus() }.getOrDefault(false) != true) runCatching { searchButton.requestFocus() }
            }
            typed = typed || editing
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // With a global pack: back to following it (no choice of its own for this app).
            if (state.settings.iconPack != null) item(key = "follow") {
                IconTile(null, stringResource(R.string.icon_follow_pack), selected = current == null, original = true, focus = gridFirst) {
                    viewModel.setAppIcon(packageName, null)
                    onDone()
                }
            }
            item(key = "original") {
                IconTile(null, stringResource(R.string.icon_original), selected = current?.original == true || (current == null && state.settings.iconPack == null), original = true,
                    focus = if (state.settings.iconPack == null) gridFirst else null) {
                    // Without a global pack, "original" is simply no choice.
                    viewModel.setAppIcon(packageName, if (state.settings.iconPack == null) null else IconChoice.ORIGINAL)
                    onDone()
                }
            }
            item(key = "image") {
                // The picture already chosen shows on its tile; otherwise the tile invites to pick one.
                val picked by produceState<ImageBitmap?>(null, current) {
                    value = if (current?.image != true) null else withContext(Dispatchers.IO) {
                        runCatching { android.graphics.BitmapFactory.decodeFile(customIconFile(context, packageName).path)?.asImageBitmap() }.getOrNull()
                    }
                }
                IconTile(picked, stringResource(R.string.icon_choose_image), selected = current?.image == true, original = picked == null, choose = true) {
                    onPickImage(packageName)
                    onDone()
                }
            }
            val l = loaded
            if (l != null) {
                itemsIndexed(names, key = { i, it -> "pack:$i:$it" }) { index, name ->
                    val bitmap by produceState<ImageBitmap?>(null, l, name) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { l.drawable(name)?.toBitmap(128, 128, Bitmap.Config.ARGB_8888)?.asImageBitmap() }.getOrNull()
                        }
                    }
                    IconTile(bitmap, name.replace('_', ' '), selected = current?.pack == l.packageName && current.name == name) {
                        viewModel.setAppIcon(packageName, IconChoice(l.packageName, name).encode())
                        onDone()
                    }
                }
                if (names.isEmpty()) item(span = { GridItemSpan(4) }) {
                    Text(stringResource(R.string.icon_none_found), fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
private fun IconTile(bitmap: ImageBitmap?, label: String, selected: Boolean, original: Boolean = false, choose: Boolean = false, focus: FocusRequester? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = (if (focus != null) Modifier.focusRequester(focus) else Modifier).fillMaxWidth().aspectRatio(1f),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF22303D), focusedContainerColor = Color(0xFF2E4153)),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(if (selected) 2.dp else 1.dp, Color.White.copy(alpha = if (selected) 0.9f else 0.12f))),
                focusedBorder = Border(BorderStroke(3.dp, Color.White)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
        ) {
            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                if (bitmap != null) Image(bitmap, contentDescription = label, modifier = Modifier.fillMaxSize())
                else if (choose) Icon(painterResource(R.drawable.ic_menu_image), contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                else if (original) Text("↺", fontSize = 26.sp, color = Color.White)
            }
        }
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

private fun normalize(s: String) = IconPacks.normalize(s)
