package app.fugueti.launcher.tv.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RowKeeperTest {
    @Test fun keepsRowsOnEachSide() = assertEquals(3..18, keptAround(first = 10, last = 11, count = 24))

    @Test fun staysWithinTheRows() {
        assertEquals(0..7, keptAround(first = -9, last = 0, count = 12))
        assertEquals(2..11, keptAround(first = 9, last = 10, count = 12))
        assertEquals(0..0, keptAround(first = -3, last = 0, count = 1))
    }

    @Test fun keepsRowsRightNextToTheScreen() {
        assertEquals(0..6, keptAround(first = -5, last = -1, count = 12))
        assertEquals(5..11, keptAround(first = 12, last = 20, count = 12))
    }

    @Test fun keepsTheAppsRightAboveOnlyWithEveryRowInBetween() {
        assertEquals(-24..7, keptAround(first = -9, last = 0, count = 12, before = 24))
        assertEquals(-24..11, keptAround(first = 7, last = 8, count = 12, before = 24))
        assertEquals(1..11, keptAround(first = 8, last = 9, count = 12, before = 24))
        assertTrue(keptAround(first = -30, last = -2, count = 8, before = 24).isEmpty())
    }

    @Test fun keepsWholeLinesOfApps() {
        assertEquals(0, appsToKeep(0, 8))
        assertEquals(12, appsToKeep(12, 8))
        assertEquals(24, appsToKeep(24, 8))
        // Four lines, the last with 3: the first line is left out whole.
        assertEquals(19, appsToKeep(27, 8))
        assertEquals(24, appsToKeep(32, 8))
    }

    @Test fun keepsNoneWithAppsInBetween() {
        assertTrue(keptAround(first = -9, last = -2, count = 8).isEmpty())
        assertTrue(keptAround(first = 9, last = 20, count = 8).isEmpty())
        assertTrue(keptAround(first = 0, last = 3, count = 0).isEmpty())
    }
}
