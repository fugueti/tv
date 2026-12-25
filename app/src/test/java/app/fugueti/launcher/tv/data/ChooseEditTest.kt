package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChooseEditTest {
    private fun app(name: String, at: Long) = InstalledApp(name, "", name, isLeanback = true, firstInstallTime = at)

    private val folder = AppFolder("f", "Games", listOf("c", "h", "d"))
    private val settings = LauncherSettings(order = listOf("b", folder.key, "a"), folders = listOf(folder), hidden = setOf("h", "z", "y"))
    private val edit = ChooseEdit.of(listOf("a", "b", "c", "d", "h", "z", "y").mapIndexed { i, n -> app(n, i.toLong()) }, settings)

    @Test
    fun listsTheGridThenTheHidden() {
        assertEquals(ChooseEdit(listOf("b", folder.key, "a"), mapOf(folder.key to listOf("c", "h", "d")), listOf("y", "z")), edit)
    }

    @Test
    fun movesAmongNeighbors() {
        assertEquals(listOf("b", "a", folder.key), edit.moved("a", -1, true).grid)
        assertEquals(listOf(folder.key, "b", "a"), edit.moved(folder.key, -1, true).grid)
        assertEquals(listOf("h", "c", "d"), edit.moved("c", 1, true).folders[folder.key])
        // The ends, and out of a folder.
        assertSame(edit, edit.moved("b", -1, true))
        assertSame(edit, edit.moved("a", 1, true))
        assertSame(edit, edit.moved("d", 1, true))
    }

    @Test
    fun aHiddenAppGoesUpOnlyOnceTurnedOn() {
        assertSame(edit, edit.moved("z", -1, false))
        assertSame(edit, edit.moved("z", 1, true))
        val up = edit.moved("z", -1, true)
        assertEquals(listOf("b", folder.key, "a", "z"), up.grid)
        assertEquals(listOf("y"), up.hidden)
    }

    @Test
    fun rowsInTheirOrderThenTheRemovedOnes() {
        val rows = listOf("x", "y", "z").map { TvRow(it, it, null, emptyList()) }
        val list = ChooseEdit.ofRows(rows, LauncherSettings(rowOrder = listOf("z", "x"), removedRows = setOf("y")))
        assertEquals(ChooseEdit(listOf("z", "x"), emptyMap(), listOf("y")), list)
        assertEquals(listOf("z", "x", "y"), list.moved("y", -1, true).grid)
    }
}
