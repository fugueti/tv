package app.fugueti.launcher.tv.data

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGridTest {
    private val width = 960f - 2 * 48

    /** Name, columns and tile width before the size was a percentage. */
    @Test
    fun oldSizesLookTheSame() {
        fun check(size: String?, style: AppStyle, columns: Int, tile: Float) {
            val grid = appGrid(style, legacyAppScale(size, style), width)
            assertEquals("$size $style", columns, grid.columns)
            assertEquals("$size $style", tile, grid.tile, 0.8f)
        }
        check("SMALL", AppStyle.BANNER, 10, 75.6f)
        check("MEDIUM", AppStyle.BANNER, 8, 97.5f)
        check(null, AppStyle.BANNER, 8, 97.5f)
        check("LARGE", AppStyle.BANNER, 6, 124f)
        for (style in listOf(AppStyle.ROUND, AppStyle.SQUARE)) {
            check("SMALL", style, 11, 62.2f)
            check("MEDIUM", style, 9, 80f)
            check(null, style, 9, 80f)
            check("LARGE", style, 7, 108f)
        }
    }

    @Test
    fun everyStyleIsAsTallAndFits() {
        for (percent in APP_PERCENTS) {
            val icon = appGrid(AppStyle.ROUND, percent, width)
            val banner = appGrid(AppStyle.BANNER, percent, width)
            assertEquals("$percent%", icon.tile, banner.tile * 9 / 16, 1f)
            for (g in listOf(icon, banner)) assertTrue("$percent%", g.columns * g.tile + (g.columns - 1) * g.gap <= width + 0.01f)
        }
    }

    @Test
    fun savedSizeWinsOverTheOldOne() {
        val style = stringPreferencesKey("app_style") to "ROUND"
        val size = stringPreferencesKey("app_size") to "LARGE"
        assertEquals(100, readSettings(preferencesOf()).appScale)
        assertEquals(146, readSettings(preferencesOf(style)).appScale)
        assertEquals(197, readSettings(preferencesOf(style, size)).appScale)
        assertEquals(80, readSettings(preferencesOf(style, size, intPreferencesKey("app_scale") to 80)).appScale)
    }
}
