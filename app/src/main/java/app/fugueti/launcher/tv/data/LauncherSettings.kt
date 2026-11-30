package app.fugueti.launcher.tv.data

import androidx.annotation.StringRes
import app.fugueti.launcher.tv.R

enum class WallpaperBase { PICTURE, SOLID, CUSTOM }

/** Wind speed unit (the value sent to Open-Meteo as `wind_speed_unit`). */
enum class WindUnit(val apiValue: String) { KMH("kmh"), MS("ms"), MPH("mph") }

/**
 * Packages whose channels are advertising/promotion (sponsored apps, manufacturer storefronts).
 * Hidden by default even when the system marks them browsable; the user can turn them on.
 */
val PromoChannelPackages = setOf(
    "com.google.android.tvrecommendations", // Google "Apps Spotlight" / "Sponsored"
    "com.google.android.leanbacklauncher.partnercustomizer",
    "com.google.android.videos", // Google Play Movies: buy/rent storefronts
    "com.sony.dtv.sonyselect", // Sony Select: Featured
    "com.tcl.partnercustomizer", // TCL "Selected": sponsored apps
)

data class WallpaperColor(@StringRes val name: Int, val argb: Int)

/** Solid color palette (the first one, Night, is the default). */
val WallpaperColors = listOf(
    WallpaperColor(R.string.color_night, 0xFF10283A.toInt()),
    WallpaperColor(R.string.color_black, 0xFF000000.toInt()),
    WallpaperColor(R.string.color_charcoal, 0xFF2A2A2A.toInt()),
    WallpaperColor(R.string.color_pine, 0xFF1B3A2A.toInt()),
    WallpaperColor(R.string.color_wine, 0xFF5C2433.toInt()),
    WallpaperColor(R.string.color_ocean, 0xFF0C4A6E.toInt()),
    WallpaperColor(R.string.color_blue, 0xFF2563EB.toInt()),
    WallpaperColor(R.string.color_sand, 0xFFC4B59A.toInt()),
)

/**
 * Like the stock TV launcher: apps made for TV (LEANBACK_LAUNCHER) are shown by default; regular
 * apps (LAUNCHER only) stay hidden until the user enables them in Apps.
 */
fun LauncherSettings.isRowVisible(row: TvRow): Boolean =
    if (row.packageName in PromoChannelPackages) row.key in enabledPromoRows else row.key !in removedRows

fun LauncherSettings.isVisible(app: InstalledApp): Boolean =
    if (app.isLeanback) app.packageName !in hidden else app.packageName in shown

data class LauncherSettings(
    /** TV apps the user hid from the home screen. */
    val hidden: Set<String> = emptySet(),
    /** Regular apps (no TV banner, e.g. manufacturer system apps) the user chose to show. */
    val shown: Set<String> = emptySet(),
    /** Saved manual order (packages). Empty = install order. */
    val order: List<String> = emptyList(),
    val wallpaperBase: WallpaperBase = WallpaperBase.PICTURE,
    val wallpaperColor: Int = WallpaperColors.first().argb,
    val wallpaperDynamic: Boolean = false,
    /** Changes with every custom image picked, so the file is reloaded. */
    val customWallpaperVersion: Long = 0L,
    /** Manual order of channel rows (TvRow keys). */
    val rowOrder: List<String> = emptyList(),
    /** Rows the user removed from the home screen. */
    val removedRows: Set<String> = emptySet(),
    /** Promotional rows ([PromoChannelPackages]) the user chose to see anyway. */
    val enabledPromoRows: Set<String> = emptySet(),
    val weatherWindUnit: WindUnit = WindUnit.KMH,
    val weatherEnabled: Boolean = true,
    val weatherImperial: Boolean = false,
    /** City or "lat, lon". Empty = approximate location from the IP address. */
    val weatherCity: String = "",
)
