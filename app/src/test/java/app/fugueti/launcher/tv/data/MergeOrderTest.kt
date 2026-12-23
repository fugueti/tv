package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MergeOrderTest {
    private fun app(pkg: String, installed: Long) = InstalledApp(pkg, "$pkg.Main", pkg, true, firstInstallTime = installed)

    @Test
    fun hiddenItemsKeepTheirPlace() {
        assertEquals(listOf("c", "H", "a", "b"), mergeOrder(listOf("a", "H", "b", "c"), listOf("c", "a", "b")))
    }

    @Test
    fun newItemsGoLastAndRemovedOnesLeave() {
        assertEquals(listOf("H", "b", "new"), mergeOrder(listOf("a", "H", "b"), listOf("b", "new"), removed = setOf("a")))
        assertEquals(listOf("a", "b"), mergeOrder(emptyList(), listOf("a", "b")))
    }

    @Test
    fun appHiddenBeforeTheFirstMoveComesBackToItsPlace() {
        val apps = listOf(app("a", 1), app("b", 2), app("c", 3), app("d", 4))
        val settings = LauncherSettings(hidden = setOf("b"))
        // The grid shows a c d; d moves to the front.
        val saved = mergeOrder(fullAppOrder(apps, settings), listOf("d", "a", "c"))
        assertEquals(listOf("d", "b", "a", "c"), arrangeApps(apps, LauncherSettings(order = saved)).map { it.packageName })
    }

    @Test
    fun inputsTurnedOffKeepTheirPlace() {
        val settings = LauncherSettings(order = listOf("input:1", "a", "b"))
        assertEquals(listOf("input:1", "b", "a"), mergeOrder(fullAppOrder(listOf(app("a", 1), app("b", 2)), settings), listOf("b", "a")))
    }

    @Test
    fun removedRowsKeepTheirPlace() {
        val rows = listOf("x", "y", "z").map { TvRow(it, it, null, emptyList()) }
        val settings = LauncherSettings(removedRows = setOf("y"))
        assertEquals(listOf("z", "y", "x"), mergeOrder(fullRowOrder(rows, settings), listOf("z", "x")))
    }

    @Test
    fun repeatedRowKeysBecomeUnique() {
        assertEquals(listOf("a", "a#3", "b", "a#2", "a#4"), uniqueKeys(listOf("a", "a", "b", "a#2", "a")))
    }
}
