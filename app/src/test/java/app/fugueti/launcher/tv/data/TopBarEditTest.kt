package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopBarEditTest {
    private val bar = TopBarLayout(
        entries = listOf("WIFI", "INPUTS", "app:a", "FUGUETI", "app:gone", "SETTINGS"),
        hidden = setOf(TopBarItem.WIFI, TopBarItem.PROFILE),
    )

    @Test
    fun listsShownFirstAndLeavesOutUninstalledApps() {
        assertEquals(listOf("INPUTS", "app:a", "FUGUETI", "SETTINGS", "WIFI"), bar.editOrder { it == "a" })
    }

    @Test
    fun hidesUnpinsAndKeepsWhatIsNotListed() {
        val order = listOf("WIFI", "app:a", "INPUTS", "FUGUETI", "SETTINGS")
        val after = bar.edited(order, setOf("WIFI", "FUGUETI", "SETTINGS"))
        assertEquals(listOf("WIFI", "INPUTS", "FUGUETI", "SETTINGS", "app:gone"), after.entries)
        assertEquals(setOf(TopBarItem.PROFILE, TopBarItem.INPUTS), after.hidden)
    }

    @Test
    fun fuguetiIsNeverHidden() {
        val after = bar.edited(listOf("FUGUETI"), emptySet())
        assertTrue(after.isShown(TopBarItem.FUGUETI))
        assertFalse(TopBarItem.FUGUETI in after.hidden)
    }
}
