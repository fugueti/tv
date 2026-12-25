package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RowsTest {
    private fun row(key: String, pkg: String? = null) = TvRow(key, key, pkg, emptyList())
    private val rows = listOf(row("watch_next"), row("ch:a"), row("ch:b"))

    @Test
    fun naturalOrderWhenNothingSaved() {
        assertEquals(listOf("watch_next", "ch:a", "ch:b"), arrangeRows(rows, LauncherSettings()).map { it.key })
    }

    @Test
    fun savedOrderThenNewRowsAndRemovedLeftOut() {
        val result = arrangeRows(rows + row("ch:new"), LauncherSettings(removedRows = setOf("ch:a"), rowOrder = listOf("ch:b", "watch_next")))
        assertEquals(listOf("ch:b", "watch_next", "ch:new"), result.map { it.key })
    }

    @Test
    fun promoRowsShownByDefault() {
        val promo = row("ch:com.sony.dtv.sonyselect:Featured", "com.sony.dtv.sonyselect")
        assertEquals(4, arrangeRows(rows + promo, LauncherSettings()).size)
    }

    @Test
    fun aspectRatioCodes() {
        assertEquals(16f / 9f, aspectRatio(0), 0.001f)
        assertEquals(2f / 3f, aspectRatio(4), 0.001f)
    }

    @Test
    fun cardSizeFollowsWhatMostCardsOfTheRowAre() {
        val settings = LauncherSettings(cardSize = 75, posterSize = 130)
        fun scale(vararg ratios: Float) =
            settings.cardScale(TvRow("r", "r", null, ratios.mapIndexed { i, r -> TvProgram(i.toLong(), "", null, r, null, "") }))
        val wide = 16f / 9f
        val tall = 2f / 3f
        assertEquals(0.75f, scale(wide, wide), 0.001f)
        assertEquals(1.3f, scale(tall, tall), 0.001f)
        assertEquals(1.3f, scale(tall, wide, tall), 0.001f)
        assertEquals(0.75f, scale(tall, wide), 0.001f)
        assertEquals(0.75f, scale(), 0.001f)
    }

    @Test
    fun `only suggestion settings turn on the suggestions reset`() {
        assertEquals(true, LauncherSettings().hasDefaultSuggestions)
        assertEquals(true, LauncherSettings(appScale = 50, weatherEnabled = false).hasDefaultSuggestions)
        assertEquals(false, LauncherSettings(cardSize = 80).hasDefaultSuggestions)
        assertEquals(false, LauncherSettings(cardTransparency = AppTransparency.HIGH).hasDefaultSuggestions)
        assertEquals(false, LauncherSettings(featuredDismissed = setOf("a|1")).hasDefaultSuggestions)
    }

    @Test
    fun `each reset looks only at its own settings`() {
        val clock = LauncherSettings(topBar = TopBarLayout(clockLeft = true), weatherCity = "Lisbon")
        assertEquals(listOf(true, false, true), clock.run { listOf(hasDefaultApps, hasDefaultClock, hasDefaultTopBar) })
        val apps = LauncherSettings(appScale = 113, order = listOf("a"), hidden = setOf("b"))
        assertEquals(listOf(false, true, true), apps.run { listOf(hasDefaultApps, hasDefaultClock, hasDefaultTopBar) })
        assertEquals(true, apps.copy(appScale = 100).hasDefaultApps)
        assertEquals(false, LauncherSettings(appsOneLine = true).hasDefaultApps)
        assertEquals(false, LauncherSettings(appRowSpacing = 80).hasDefaultApps)
        assertEquals(false, LauncherSettings(appsShown = false).hasDefaultApps)
        assertEquals(false, LauncherSettings(topBar = TopBarLayout(size = 0)).hasDefaultTopBar)
    }
}
