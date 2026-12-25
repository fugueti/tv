package app.fugueti.launcher.tv.data

import androidx.annotation.StringRes
import app.fugueti.launcher.tv.R

/** How the clock and the weather are arranged in the top-right corner. */
enum class ClockLayout {
    /** Only icon and temperature under the clock. */
    MINIMAL,
    /** One fixed line under the clock: temperature, description, low–high. */
    LINE,
    /** Fixed block under the clock: temperature with icon, details next to it. */
    BLOCK,
    /** Icon and temperature beside the clock (left of it). */
    BESIDE,
}

enum class ClockWeight { THIN, LIGHT, REGULAR, BOLD }
enum class ClockSize { SMALL, MEDIUM, LARGE }
/** LEFT was stored as BESIDE before 0.0.3 (read back as LEFT in LauncherPrefs). */
enum class ClockDate { NONE, BELOW, LEFT, RIGHT }
enum class ClockFormat { SYSTEM, H24, H12 }
enum class ClockSeparator { COLON, SPACE, DOT }

/** Clock appearance (Fugueti → Clock & Weather → Clock). */
data class ClockStyle(
    val weight: ClockWeight = ClockWeight.REGULAR,
    val size: ClockSize = ClockSize.SMALL,
    val date: ClockDate = ClockDate.NONE,
    val format: ClockFormat = ClockFormat.SYSTEM,
    val separator: ClockSeparator = ClockSeparator.COLON,
)

/** LIVE: "I See Stars" with the live sky (day/night); PICTURE: the same artwork, still. */
enum class WallpaperBase { LIVE, PICTURE, SOLID, CUSTOM, PLUGIN }

/** How apps show in the grid: the TV banner (16:9) or the round icon (Google TV style). */
enum class AppStyle { BANNER, ROUND, SQUARE }

/** How see-through the apps are over the art or wallpaper; the focused one is always solid. */
enum class AppTransparency(val alpha: Float) { OFF(1f), LIGHT(0.85f), MEDIUM(0.7f), HIGH(0.5f) }

/** When an app's name shows under its tile. */
enum class AppNames { FOCUS, ALWAYS, NEVER }

/** The "+" tile after the last app: always, only when the user presses right on the last app, or never. */
enum class AddTile { SHOWN, ON_RIGHT, HIDDEN }

/** What Left does on the first item of a row (where focus can go no further). */
enum class LeftEdge { MENU, NOTHING, SCREENSAVER, SLEEP, INPUTS, SETTINGS }

/** Right at the end of the apps (the last app, or the "+" tile when it shows). */
enum class RightEdge { NOTHING, LOOP, FIRST_SUGGESTION }

/** Wind speed unit (the value sent to Open-Meteo as `wind_speed_unit`). */
enum class WindUnit(val apiValue: String) { KMH("kmh"), MS("ms"), MPH("mph") }

data class WallpaperColor(@StringRes val name: Int, val argb: Int)

/** Solid color palette: dark tones that sit well behind TV tiles (black is the default). */
val WallpaperColors = listOf(
    WallpaperColor(R.string.color_night, 0xFF10283A.toInt()),
    WallpaperColor(R.string.color_midnight, 0xFF0F1B2D.toInt()),
    WallpaperColor(R.string.color_ocean, 0xFF0C4A6E.toInt()),
    WallpaperColor(R.string.color_indigo, 0xFF1E1B4B.toInt()),
    WallpaperColor(R.string.color_plum, 0xFF3B1F4A.toInt()),
    WallpaperColor(R.string.color_wine, 0xFF5C2433.toInt()),
    WallpaperColor(R.string.color_rust, 0xFF6B2E1A.toInt()),
    WallpaperColor(R.string.color_cocoa, 0xFF3E2A20.toInt()),
    WallpaperColor(R.string.color_olive, 0xFF3A4220.toInt()),
    WallpaperColor(R.string.color_pine, 0xFF1B3A2A.toInt()),
    WallpaperColor(R.string.color_teal, 0xFF134E4A.toInt()),
    WallpaperColor(R.string.color_slate, 0xFF334155.toInt()),
    WallpaperColor(R.string.color_charcoal, 0xFF2A2A2A.toInt()),
    WallpaperColor(R.string.color_black, 0xFF000000.toInt()),
    WallpaperColor(R.string.color_sand, 0xFFC4B59A.toInt()),
)

/** "#RRGGBB" for a color. */
fun hexOf(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

/**
 * Like the stock TV launcher: apps made for TV (LEANBACK_LAUNCHER) are shown by default; regular
 * apps (LAUNCHER only) stay hidden until the user enables them in Apps.
 */
fun LauncherSettings.isRowVisible(row: TvRow): Boolean =
    row.key !in removedRows

fun LauncherSettings.isVisible(app: InstalledApp): Boolean =
    if (app.isLeanback) app.packageName !in hidden else app.packageName in shown

/** What card size and row spacing can be set to. */
val ROW_PERCENTS = 50..150
/** What the app size can be set to: up to the large icons of before the percentages. */
val APP_PERCENTS = 50..200
/** What the text size can be set to: smaller is not read from the couch, larger cuts the names. */
val TEXT_PERCENTS = 80..150

/**
 * One size for the whole row, by what most of its cards are: a row that mixes horizontal and vertical
 * cards keeps them all equally tall.
 */
fun LauncherSettings.cardScale(row: TvRow): Float =
    (if (row.programs.count { it.aspectRatio < 1f } * 2 > row.programs.size) posterSize else cardSize) / 100f

data class LauncherSettings(
    /** TV apps the user hid from the home screen. */
    val hidden: Set<String> = emptySet(),
    /** Regular apps (no TV banner, e.g. manufacturer system apps) the user chose to show. */
    val shown: Set<String> = emptySet(),
    /** Saved manual order (packages). Empty = install order. */
    val order: List<String> = emptyList(),
    /** Solid black by default: the cheapest background for slow TVs. */
    val wallpaperBase: WallpaperBase = WallpaperBase.SOLID,
    val wallpaperColor: Int = 0xFF000000.toInt(),
    /** With [WallpaperBase.PLUGIN]: the chosen plugin service (ComponentName.flattenToString). */
    val wallpaperPlugin: String? = null,
    /** Order of the top bar's pills and shortcuts, and what is hidden there. */
    val topBar: TopBarLayout = TopBarLayout(),
    /** Changes with every custom image picked, so the file is reloaded. */
    val customWallpaperVersion: Long = 0L,
    /** Master switch for channel rows and Continue watching (off: nothing is read from the TvProvider). */
    val rowsEnabled: Boolean = true,
    /** Manual order of channel rows (TvRow keys). */
    val rowOrder: List<String> = emptyList(),
    /** Rows the user removed from the home screen. */
    val removedRows: Set<String> = emptySet(),
    val weatherWindUnit: WindUnit = WindUnit.KMH,
    val weatherEnabled: Boolean = true,
    val weatherImperial: Boolean = false,
    /** City or "lat, lon". Empty = approximate location from the IP address. */
    val weatherCity: String = "",
    val clockLayout: ClockLayout = ClockLayout.BESIDE,
    val clockStyle: ClockStyle = ClockStyle(),
    /** Google account the user picked for the profile button (its name, an e-mail); null = not linked. */
    val profileAccount: String? = null,
    val appStyle: AppStyle = AppStyle.BANNER,
    /** Size of the apps in percent; every style is as tall ([appGrid]). */
    val appScale: Int = 100,
    /** The apps on the home screen (off: only the suggestions). */
    val appsShown: Boolean = true,
    /** The apps in one line that scrolls sideways, instead of a grid. */
    val appsOneLine: Boolean = false,
    /** Space between the lines of apps and under them, in percent ([ROW_PERCENTS]). */
    val appRowSpacing: Int = 100,
    val appTransparency: AppTransparency = AppTransparency.OFF,
    val appNames: AppNames = AppNames.FOCUS,
    /** Icon pack applied to every app (its package); null = the apps' own banners and icons. */
    val iconPack: String? = null,
    /** Icons chosen per app (package → IconChoice.encode()). */
    val appIcons: Map<String, String> = emptyMap(),
    /** Highlight at the top from Continue watching (see FeaturedRepository). */
    val featuredEnabled: Boolean = true,
    /** How many titles the Spotlight rotates through (3, 5 or 10). */
    val featuredCount: Int = 3,
    /** The spotlight's logo and text on the right side of the screen. */
    val featuredRight: Boolean = false,
    /** Suggestion rows above the apps (Google TV order); off = apps first. */
    val suggestionsFirst: Boolean = false,
    /** Channel rows on the home screen; off keeps only the Spotlight. */
    val rowsShown: Boolean = true,
    /** Spotlight items the user cleared (FeaturedRepository.seriesKey or cardKey); they come back after 30 days. */
    val featuredDismissed: Set<String> = emptySet(),
    val addTile: AddTile = AddTile.SHOWN,
    val leftEdge: LeftEdge = LeftEdge.MENU,
    val rightEdge: RightEdge = RightEdge.NOTHING,
    /** Title of the focused suggestion card under its row. */
    val cardTitles: Boolean = true,
    /** How see-through the suggestion cards are without the focus. */
    val cardTransparency: AppTransparency = AppTransparency.OFF,
    /** Size of the suggestion cards (rows of horizontal and of vertical ones) and space between their rows, in percent ([ROW_PERCENTS]). */
    val cardSize: Int = 100,
    val posterSize: Int = 100,
    val rowSpacing: Int = 100,
    /** Size of the names and titles on the home screen, in percent ([TEXT_PERCENTS]). */
    val textScale: Int = 100,
    /** "Apps", "Continue watching" and the other rows' titles. */
    val rowTitles: Boolean = true,
    /** Dims the parts of the home screen without the focus. */
    val dimUnfocused: Boolean = false,
    /** TV inputs (HDMI…) as tiles in the app grid. */
    val inputTiles: Boolean = false,
    /** App folders; their apps leave the grid and show in the folder tile. */
    val folders: List<AppFolder> = emptyList(),
) {
    /** Nothing for "Reset suggestions" to change (same settings as LauncherPrefs.resetSuggestions). */
    val hasDefaultSuggestions: Boolean
        get() = LauncherSettings().let { d ->
            this == copy(
                rowsEnabled = d.rowsEnabled, rowsShown = d.rowsShown, suggestionsFirst = d.suggestionsFirst, cardTitles = d.cardTitles, cardTransparency = d.cardTransparency,
                cardSize = d.cardSize, posterSize = d.posterSize, rowSpacing = d.rowSpacing, featuredEnabled = d.featuredEnabled,
                featuredCount = d.featuredCount, featuredRight = d.featuredRight, featuredDismissed = d.featuredDismissed,
                rowOrder = d.rowOrder, removedRows = d.removedRows,
            )
        }

    /** The same for LauncherPrefs.resetApps. */
    val hasDefaultApps: Boolean
        get() = LauncherSettings().let { d ->
            this == copy(
                appStyle = d.appStyle, appScale = d.appScale, appsShown = d.appsShown, appsOneLine = d.appsOneLine, appRowSpacing = d.appRowSpacing, appTransparency = d.appTransparency, appNames = d.appNames, iconPack = d.iconPack,
                addTile = d.addTile, inputTiles = d.inputTiles, leftEdge = d.leftEdge, rightEdge = d.rightEdge,
            )
        }

    /** The same for LauncherPrefs.resetClock. */
    val hasDefaultClock: Boolean
        get() = LauncherSettings().let { d ->
            this == copy(
                topBar = topBar.copy(clockLeft = d.topBar.clockLeft), clockStyle = d.clockStyle, clockLayout = d.clockLayout,
                weatherEnabled = d.weatherEnabled, weatherImperial = d.weatherImperial, weatherWindUnit = d.weatherWindUnit, weatherCity = d.weatherCity,
            )
        }

    /** The same for LauncherPrefs.resetTopBar; the clock's side belongs to the clock. */
    val hasDefaultTopBar: Boolean
        get() = topBar == TopBarLayout(clockLeft = topBar.clockLeft)
}
