package app.fugueti.launcher.tv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.R
import app.fugueti.launcher.tv.data.WallpaperBase
import app.fugueti.launcher.tv.data.WallpaperColors
import app.fugueti.launcher.tv.data.PromoChannelPackages
import app.fugueti.launcher.tv.data.WindUnit
import app.fugueti.launcher.tv.data.isRowVisible
import app.fugueti.launcher.tv.data.isVisible
import app.fugueti.launcher.tv.system.SystemActions
import app.fugueti.launcher.tv.system.qrBitmap
import app.fugueti.launcher.tv.ui.components.rememberAppImage
import app.fugueti.launcher.tv.ui.home.HomeUiState
import app.fugueti.launcher.tv.ui.home.HomeViewModel

sealed interface SettingsRoute {
    data object Main : SettingsRoute
    data object Apps : SettingsRoute
    data object Wallpaper : SettingsRoute
    data object Colors : SettingsRoute
    data object Rows : SettingsRoute
    data object Weather : SettingsRoute
    data object City : SettingsRoute
    data object Wind : SettingsRoute
    data object About : SettingsRoute
    data object Donate : SettingsRoute
    data class Qr(val title: String, val text: String, @StringRes val hint: Int) : SettingsRoute
}

private data class Donation(val title: String, val address: String, val color: Long)

private val Donations = listOf(
    Donation("BITCOIN (BTC)", "bc1q6mxhcxm8wtgfrph8cs5a7vxewas4sztg00ryz4", 0xFFF08A24),
    Donation("LIGHTNING (BTC)", "fugueti@cake.cash", 0xFF9B5CF6),
    Donation("EVM (ETH/USDC/USDT • POLYGON/BASE/ARB)", "0x34260B953eC6e56e62121Aa3913db3ED89C69A2E", 0xFF7C83F0),
    Donation("SOLANA (SOL/USDC/USDT)", "EQSZYBNCdQ8jK3x78KeYCRQkrDN6dtMauJHpk9am8QES", 0xFF2FC58C),
    Donation("PIX (BRL)", "pix@fugueti.app", 0xFF2F9E74),
)

private val PanelWidth = 400.dp

private const val GITHUB_URL = "https://github.com/fugueti/tv"
private const val SUPPORT_URL = "https://github.com/fugueti/tv/issues"
private const val DEVELOPER_URL = "https://github.com/victorwalter"

/**
 * Side panel over the home screen (like the Android TV options menu).
 * Focus stays trapped in the panel; Back goes up one level and closes it from the first level.
 */
@Composable
fun SettingsPanel(
    route: SettingsRoute,
    state: HomeUiState,
    viewModel: HomeViewModel,
    system: SystemActions,
    onNavigate: (SettingsRoute) -> Unit,
    onBack: () -> Unit,
    onPickWallpaper: () -> Unit,
    onRequestChannels: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val firstFocus = remember(route) { FocusRequester() }
    var donationPreview by remember { mutableStateOf(Donations.first()) }

    // In Donate the QR fills the free area: an opaque backdrop keeps the home screen from competing with it.
    val backdrop = if (route == SettingsRoute.Donate) Color(0xFF0B0F14) else Color.Black.copy(alpha = 0.35f)
    Box(Modifier.fillMaxSize().background(backdrop)) {
        // In Donate, the focused item's QR shows large in the free area left of the panel.
        if (route == SettingsRoute.Donate) {
            DonationPreview(
                donation = donationPreview,
                modifier = Modifier.fillMaxHeight().fillMaxWidth().padding(end = PanelWidth),
            )
        }
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(PanelWidth)
                .background(Color(0xF0121820))
                .padding(top = 40.dp, start = 24.dp, end = 24.dp)
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } },
        ) {
            Text(text = title(route), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(16.dp))
            key(route) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().focusRequester(firstFocus),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (route) {
                        SettingsRoute.Main -> mainItems(onNavigate)
                        SettingsRoute.Apps -> appsItems(state, viewModel)
                        SettingsRoute.Wallpaper -> wallpaperItems(state, viewModel, onNavigate, onPickWallpaper)
                        SettingsRoute.Colors -> colorItems(state, viewModel)
                        SettingsRoute.Rows -> rowsItems(state, viewModel, onRequestChannels)
                        SettingsRoute.Weather -> weatherItems(state, viewModel, onNavigate)
                        SettingsRoute.Wind -> windItems(state, viewModel)
                        SettingsRoute.City -> item { CityEditor(state.settings.weatherCity, viewModel::setWeatherCity, onBack) }
                        SettingsRoute.About -> aboutItems(system, onNavigate)
                        SettingsRoute.Donate -> donateItems(onNavigate) { donationPreview = it }
                        is SettingsRoute.Qr -> item { QrView(route) }
                    }
                }
            }
        }
    }
    LaunchedEffect(route) { runCatching { firstFocus.requestFocus() } }
}

@Composable
private fun title(route: SettingsRoute): String = when (route) {
    SettingsRoute.Main -> stringResource(R.string.launcher_settings_title)
    SettingsRoute.Apps -> stringResource(R.string.settings_apps)
    SettingsRoute.Wallpaper -> stringResource(R.string.settings_wallpaper)
    SettingsRoute.Colors -> stringResource(R.string.wallpaper_solid)
    SettingsRoute.Rows -> stringResource(R.string.settings_rows)
    SettingsRoute.Weather -> stringResource(R.string.settings_weather)
    SettingsRoute.City -> stringResource(R.string.weather_city)
    SettingsRoute.Wind -> stringResource(R.string.weather_wind_unit)
    SettingsRoute.About -> stringResource(R.string.settings_about)
    SettingsRoute.Donate -> stringResource(R.string.about_donate)
    is SettingsRoute.Qr -> route.title
}

// --- Telas ---------------------------------------------------------------------------------------

private fun LazyListScope.mainItems(onNavigate: (SettingsRoute) -> Unit) {
    item { SettingRow(R.string.settings_apps, stringResource(R.string.settings_apps_desc), chevron = true) { onNavigate(SettingsRoute.Apps) } }
    item { SettingRow(R.string.settings_rows, stringResource(R.string.settings_rows_desc), chevron = true) { onNavigate(SettingsRoute.Rows) } }
    item { SettingRow(R.string.settings_wallpaper, chevron = true) { onNavigate(SettingsRoute.Wallpaper) } }
    item { SettingRow(R.string.settings_weather, chevron = true) { onNavigate(SettingsRoute.Weather) } }
    item { SettingRow(R.string.settings_about, chevron = true) { onNavigate(SettingsRoute.About) } }
}

private fun LazyListScope.appsItems(state: HomeUiState, viewModel: HomeViewModel) {
    val sorted = state.allApps.sortedBy { it.label.lowercase() }
    items(sorted, key = { it.packageName }) { app ->
        val visible = state.settings.isVisible(app)
        val image = rememberAppImage(app)
        ListItem(
            selected = false,
            onClick = { viewModel.setVisible(app, !visible) },
            headlineContent = { Text(app.label, maxLines = 1) },
            supportingContent = {
                Text(stringResource(if (visible) R.string.settings_apps_visible else R.string.settings_apps_hidden))
            },
            leadingContent = {
                Box(Modifier.width(64.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))) {
                    image?.let {
                        Image(it.bitmap, contentDescription = null, contentScale = if (it.isBanner) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
            },
            trailingContent = { Switch(checked = visible, onCheckedChange = null) },
        )
    }
}

private fun LazyListScope.rowsItems(state: HomeUiState, viewModel: HomeViewModel, onRequestChannels: () -> Unit) {
    if (!state.channelsPermission) {
        item { SettingRow(R.string.rows_permission_title, stringResource(R.string.rows_permission_desc), onClick = onRequestChannels) }
        return
    }
    if (state.allRows.isEmpty()) {
        item { Text(stringResource(R.string.settings_rows_empty), color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(16.dp)) }
    }
    items(state.allRows, key = { it.key }) { row ->
        val shown = state.settings.isRowVisible(row)
        val promo = row.packageName in PromoChannelPackages
        ListItem(
            selected = false,
            onClick = { viewModel.setRowVisible(row, !shown) },
            headlineContent = { Text(row.title, maxLines = 1) },
            supportingContent = {
                Text(
                    when {
                        shown -> stringResource(R.string.row_shown)
                        promo -> stringResource(R.string.row_promo_hidden)
                        else -> stringResource(R.string.row_removed)
                    },
                )
            },
            trailingContent = { Switch(checked = shown, onCheckedChange = null) },
        )
    }
}

private fun LazyListScope.wallpaperItems(
    state: HomeUiState,
    viewModel: HomeViewModel,
    onNavigate: (SettingsRoute) -> Unit,
    onPickWallpaper: () -> Unit,
) {
    val s = state.settings
    item {
        SettingRow(R.string.wallpaper_picture, stringResource(R.string.wallpaper_picture_desc), checked = s.wallpaperBase == WallpaperBase.PICTURE) {
            viewModel.setWallpaperBase(WallpaperBase.PICTURE)
        }
    }
    item {
        val colorName = WallpaperColors.firstOrNull { it.argb == s.wallpaperColor }?.let { stringResource(it.name) }
        SettingRow(
            R.string.wallpaper_solid,
            if (s.wallpaperBase == WallpaperBase.SOLID && colorName != null) colorName else stringResource(R.string.wallpaper_solid_desc),
            checked = s.wallpaperBase == WallpaperBase.SOLID,
            chevron = true,
        ) { onNavigate(SettingsRoute.Colors) }
    }
    item {
        SettingRow(R.string.wallpaper_custom, stringResource(R.string.wallpaper_custom_desc), checked = s.wallpaperBase == WallpaperBase.CUSTOM) {
            onPickWallpaper()
        }
    }
    item {
        ListItem(
            selected = false,
            onClick = { viewModel.setWallpaperDynamic(!s.wallpaperDynamic) },
            headlineContent = { Text(stringResource(R.string.wallpaper_dynamic)) },
            supportingContent = { Text(stringResource(R.string.wallpaper_dynamic_desc)) },
            trailingContent = { Switch(checked = s.wallpaperDynamic, onCheckedChange = null) },
        )
    }
}

private fun LazyListScope.colorItems(state: HomeUiState, viewModel: HomeViewModel) {
    items(WallpaperColors, key = { it.argb }) { color ->
        val selected = state.settings.wallpaperBase == WallpaperBase.SOLID && state.settings.wallpaperColor == color.argb
        ListItem(
            selected = false,
            onClick = { viewModel.setWallpaperColor(color.argb) },
            headlineContent = { Text(stringResource(color.name)) },
            leadingContent = {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(color.argb)).border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape))
            },
            trailingContent = { if (selected) CheckIcon() },
        )
    }
}

private fun LazyListScope.weatherItems(state: HomeUiState, viewModel: HomeViewModel, onNavigate: (SettingsRoute) -> Unit) {
    val s = state.settings
    item {
        ListItem(
            selected = false,
            onClick = { viewModel.setWeatherEnabled(!s.weatherEnabled) },
            headlineContent = { Text(stringResource(R.string.weather_show)) },
            trailingContent = { Switch(checked = s.weatherEnabled, onCheckedChange = null) },
        )
    }
    item {
        ListItem(
            selected = false,
            onClick = { viewModel.setWeatherImperial(!s.weatherImperial) },
            headlineContent = { Text(stringResource(R.string.weather_imperial)) },
            supportingContent = { Text(stringResource(R.string.weather_imperial_desc)) },
            trailingContent = { Switch(checked = s.weatherImperial, onCheckedChange = null) },
        )
    }
    item {
        SettingRow(R.string.weather_wind_unit, stringResource(windLabel(s.weatherWindUnit)), chevron = true) {
            onNavigate(SettingsRoute.Wind)
        }
    }
    item {
        SettingRow(R.string.weather_city, s.weatherCity.ifBlank { stringResource(R.string.weather_city_auto) }, chevron = true) {
            onNavigate(SettingsRoute.City)
        }
    }
    item {
        Text(
            stringResource(R.string.weather_attribution),
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(16.dp),
        )
    }
}

private fun windLabel(unit: WindUnit): Int = when (unit) {
    WindUnit.KMH -> R.string.wind_unit_kmh
    WindUnit.MS -> R.string.wind_unit_ms
    WindUnit.MPH -> R.string.wind_unit_mph
}

private fun LazyListScope.windItems(state: HomeUiState, viewModel: HomeViewModel) {
    items(WindUnit.entries, key = { it.name }) { unit ->
        SettingRow(windLabel(unit), checked = state.settings.weatherWindUnit == unit) { viewModel.setWindUnit(unit) }
    }
}

@Composable
private fun CityEditor(initial: String, onSave: (String) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 20.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                onSave(text)
                onDone()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.12f))
                .padding(16.dp),
        )
        Text(stringResource(R.string.weather_city_hint), fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
    }
}

private fun LazyListScope.aboutItems(system: SystemActions, onNavigate: (SettingsRoute) -> Unit) {
    item {
        val context = LocalContext.current
        val version = remember(context) {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.fugueti_rocket), contentDescription = null, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(20.dp)))
            Spacer(Modifier.height(12.dp))
            Text("Fugueti", fontSize = 26.sp, color = Color.White)
            Text(stringResource(R.string.about_version, version), fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
        }
    }
    fun link(title: String, url: String) {
        if (!system.openUrl(url)) onNavigate(SettingsRoute.Qr(title, url, R.string.about_scan_link))
    }
    item {
        val title = stringResource(R.string.about_support)
        SettingRow(R.string.about_support, "github.com/fugueti/tv/issues") { link(title, SUPPORT_URL) }
    }
    item {
        val title = stringResource(R.string.about_github)
        SettingRow(R.string.about_github, "github.com/fugueti/tv") { link(title, GITHUB_URL) }
    }
    item {
        val title = stringResource(R.string.about_developer)
        SettingRow(R.string.about_developer, stringResource(R.string.about_developer_role)) { link(title, DEVELOPER_URL) }
    }
    item { SettingRow(R.string.about_donate, chevron = true) { onNavigate(SettingsRoute.Donate) } }
}

private fun LazyListScope.donateItems(onNavigate: (SettingsRoute) -> Unit, onFocus: (Donation) -> Unit) {
    item {
        Text(
            stringResource(R.string.donate_pick),
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
    }
    items(Donations, key = { it.address }) { donation ->
        ListItem(
            selected = false,
            onClick = { onNavigate(SettingsRoute.Qr(donation.title, donation.address, R.string.about_donate_hint)) },
            modifier = Modifier.onFocusChanged { if (it.isFocused) onFocus(donation) },
            headlineContent = { Text(donation.title, maxLines = 2) },
            supportingContent = { Text(shortAddress(donation.address), maxLines = 1) },
            leadingContent = { Box(Modifier.size(14.dp).clip(CircleShape).background(Color(donation.color))) },
            trailingContent = { Icon(painterResource(R.drawable.ic_qr), contentDescription = null) },
        )
    }
}

@Composable
private fun DonationPreview(donation: Donation, modifier: Modifier) {
    val qr = remember(donation.address) { qrBitmap(donation.address) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(qr, contentDescription = donation.address, modifier = Modifier.size(280.dp).clip(RoundedCornerShape(12.dp)))
            Text(donation.title, fontSize = 18.sp, color = Color(donation.color))
            Text(donation.address, fontSize = 14.sp, color = Color.White)
            Text(stringResource(R.string.about_donate_hint), fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun QrView(route: SettingsRoute.Qr) {
    val qr = remember(route.text) { qrBitmap(route.text) }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(qr, contentDescription = route.text, modifier = Modifier.size(240.dp).clip(RoundedCornerShape(8.dp)))
        Text(route.text, fontSize = 14.sp, color = Color.White)
        Text(stringResource(route.hint), fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
    }
}

// --- Itens ---------------------------------------------------------------------------------------

@Composable
private fun SettingRow(
    @StringRes title: Int,
    summary: String? = null,
    checked: Boolean = false,
    chevron: Boolean = false,
    onClick: () -> Unit,
) {
    ListItem(
        selected = false,
        onClick = onClick,
        headlineContent = { Text(stringResource(title)) },
        supportingContent = summary?.let { { Text(it, maxLines = 2) } },
        trailingContent = {
            when {
                checked -> CheckIcon()
                chevron -> Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
            }
        },
    )
}

@Composable
private fun CheckIcon() {
    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
}

private fun shortAddress(address: String): String =
    if (address.length > 34) "${address.take(16)}…${address.takeLast(14)}" else address
