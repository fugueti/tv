package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperImageTest {
    @Test
    fun cropsToTheScreenShape() {
        assertEquals(Crop(0, 0, 3840, 2160), coverCrop(3840, 2160, 1920, 1080))
        assertEquals(Crop(0, 1156, 3000, 1687), coverCrop(3000, 4000, 1920, 1080))
        assertEquals(Crop(9111, 0, 1777, 1000), coverCrop(20000, 1000, 1920, 1080))
    }

    @Test
    fun neverDecodesAboveTheLimit() {
        assertEquals(2, coverSample(3840, 2160, 1920, 1080, 16_000_000))
        assertEquals(1, coverSample(1280, 720, 1920, 1080, 16_000_000))
        for ((w, h) in listOf(3000 to 4000, 20000 to 800, 1000 to 30000, 8000 to 6000)) {
            val s = coverSample(w, h, 1920, 1080, 8_000_000)
            assertTrue("$w x $h / $s", w.toLong() * h / (s * s) <= 8_000_000)
        }
    }
}
