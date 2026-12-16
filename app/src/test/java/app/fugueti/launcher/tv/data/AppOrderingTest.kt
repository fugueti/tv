package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppOrderingTest {
    private fun app(pkg: String, installed: Long) = InstalledApp(pkg, "$pkg.Main", pkg.uppercase(), true, firstInstallTime = installed)

    private val a = app("a", 300)
    private val b = app("b", 100)
    private val c = app("c", 200)

    @Test
    fun defaultOrderIsInstallTimeOldestFirst() {
        assertEquals(listOf("b", "c", "a"), arrangeApps(listOf(a, b, c), LauncherSettings()).map { it.packageName })
    }

    @Test
    fun savedOrderFirstThenNewAppsAtTheEnd() {
        val d = app("d", 50)
        val result = arrangeApps(listOf(a, b, c, d), LauncherSettings(order = listOf("a", "c", "gone")))
        assertEquals(listOf("a", "c", "d", "b"), result.map { it.packageName })
    }

    @Test
    fun hiddenAppsAreLeftOut() {
        assertEquals(listOf("b", "a"), arrangeApps(listOf(a, b, c), LauncherSettings(hidden = setOf("c"))).map { it.packageName })
    }

    @Test
    fun nonTvAppsHiddenUntilShown() {
        val gallery = InstalledApp("gallery", "g.Main", "Gallery", isLeanback = false, firstInstallTime = 1)
        assertEquals(listOf("b"), arrangeApps(listOf(b, gallery), LauncherSettings()).map { it.packageName })
        assertEquals(listOf("gallery", "b"), arrangeApps(listOf(b, gallery), LauncherSettings(shown = setOf("gallery"))).map { it.packageName })
    }

    @Test
    fun moveStopsAtTheEdges() {
        val list = listOf(1, 2, 3, 4)
        assertEquals(listOf(2, 1, 3, 4), moveItem(list, 1, 1))
        assertEquals(list, moveItem(list, 1, -1))
        assertEquals(list, moveItem(list, 2, 6))
        assertEquals(listOf(1, 3, 4, 2), moveItem(list, 2, 2))
    }

    @Test
    fun listEncodingRoundTrip() {
        assertEquals(listOf("x", "y"), decodeList(encodeList(listOf("x", "y"))))
        assertEquals(emptyList<String>(), decodeList(null))
    }

    @Test
    fun folderTakesItsAppsOutOfTheGridAndKeepsItsPlace() {
        val f = AppFolder("x", "Streaming", listOf("c", "a"))
        val result = arrangeApps(listOf(a, b, c), LauncherSettings(order = listOf("folder:x", "b"), folders = listOf(f)))
        assertEquals(listOf("folder:x", "b"), result.map { it.packageName })
        assertEquals(listOf("c", "a"), result[0].folderApps!!.map { it.packageName })
    }

    @Test
    fun folderWithNoVisibleAppIsNotDrawn() {
        val f = AppFolder("x", "Empty", listOf("c"))
        val result = arrangeApps(listOf(a, b, c), LauncherSettings(hidden = setOf("c"), folders = listOf(f)))
        assertEquals(listOf("b", "a"), result.map { it.packageName })
    }
}
