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
    fun promoRowsHiddenUntilEnabled() {
        val promo = row("ch:com.sony.dtv.sonyselect:Featured", "com.sony.dtv.sonyselect")
        assertEquals(listOf("watch_next", "ch:a", "ch:b"), arrangeRows(rows + promo, LauncherSettings()).map { it.key })
        val enabled = LauncherSettings(enabledPromoRows = setOf(promo.key))
        assertEquals(4, arrangeRows(rows + promo, enabled).size)
    }

    @Test
    fun aspectRatioCodes() {
        assertEquals(16f / 9f, aspectRatio(0), 0.001f)
        assertEquals(2f / 3f, aspectRatio(4), 0.001f)
    }
}
