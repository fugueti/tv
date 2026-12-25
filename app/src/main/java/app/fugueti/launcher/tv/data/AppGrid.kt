package app.fugueti.launcher.tv.data

/** Height of every app at 100%, in dp: a banner's when eight of them filled a line. */
private const val TILE_HEIGHT = 97.5f * 9 / 16

/** The app grid at one size, in dp: as many [tile]-wide columns as fit, all as tall in every style. */
data class AppGrid(
    val columns: Int,
    val tile: Float,
    val gap: Float,
    /** A wider gap and a smaller zoom, so the focused banner does not cover its neighbors. */
    val largeBanners: Boolean,
    /** Columns the images are drawn for: a few steps, not one per size, or every step would decode them all again. */
    val imageColumns: Int,
    /** For what is drawn inside a tile: 1 from the size it was made for up, smaller below. */
    val inner: Float,
)

fun appGrid(style: AppStyle, percent: Int, available: Float): AppGrid {
    val banner = style == AppStyle.BANNER
    val large = banner && percent > 115
    val gap = if (!banner) 18f else if (large) 24f else 12f
    val wanted = TILE_HEIGHT * percent / 100 * if (banner) 16f / 9 else 1f
    // A hair short of one more column: that column, with tiles a hair narrower.
    val columns = ((available + gap) / (wanted + gap) + 0.02f).toInt().coerceAtLeast(1)
    val tile = minOf(wanted, (available - gap * (columns - 1)) / columns)
    return AppGrid(
        columns, tile, gap, large,
        imageColumns = if (banner) when { tile <= 76f -> 10; tile <= 98f -> 8; tile <= 125f -> 6; tile <= 160f -> 5; else -> 4 }
            else when { tile <= 45f -> 16; tile <= 63f -> 11; tile <= 81f -> 9; else -> 7 },
        inner = (tile / if (banner) 97.5f else 80f).coerceAtMost(1f),
    )
}

/**
 * The size saved before it was a percentage (Small, Medium, Large; [size] null: never changed), as the
 * percentage that looks the same: icons were taller than banners.
 */
internal fun legacyAppScale(size: String?, style: AppStyle): Int = when (size) {
    "SMALL" -> if (style == AppStyle.BANNER) 77 else 113
    "LARGE" -> if (style == AppStyle.BANNER) 127 else 197
    else -> if (style == AppStyle.BANNER) 100 else 146
}
