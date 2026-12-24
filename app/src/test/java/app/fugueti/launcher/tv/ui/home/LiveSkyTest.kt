package app.fugueti.launcher.tv.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSkyTest {
    @Test fun sameSkyThroughTheDayAndTheNight() {
        assertEquals(skyStep(11f), skyStep(14f))
        assertEquals(skyStep(22f), skyStep(2f))
        assertNotEquals(skyStep(12f), skyStep(0f))
    }

    @Test fun changesThroughDawnAndDusk() {
        assertNotEquals(skyStep(5.5f), skyStep(6f))
        assertNotEquals(skyStep(18f), skyStep(18.5f))
    }

    /** One bitmap of the size of the screen per change: it used to be 720 a day. */
    @Test fun fewChangesADay() {
        val steps = (0 until 24 * 120).map { skyStep(it / 120f) }
        assertTrue(steps.zipWithNext().count { (a, b) -> a != b } < 250)
    }
}
