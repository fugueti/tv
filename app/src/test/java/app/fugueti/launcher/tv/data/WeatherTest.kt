package app.fugueti.launcher.tv.data

import app.fugueti.launcher.tv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherTest {
    @Test
    fun parsesCoordinatesAndRejectsCities() {
        assertEquals(-23.55 to -46.63, parseCoordinates("-23.55, -46.63"))
        assertNull(parseCoordinates("São Paulo"))
        assertNull(parseCoordinates("123, 45"))
    }

    @Test
    fun mapsWeatherCodes() {
        assertEquals(R.string.weather_clear, descriptionFor(0))
        assertEquals(R.string.weather_rain, descriptionFor(63))
        assertEquals(R.drawable.weather_storm, iconFor(95))
    }

    @Test
    fun compassPoints() {
        assertEquals(0, compassIndex(0))
        assertEquals(0, compassIndex(350))
        assertEquals(3, compassIndex(135))
        assertEquals(6, compassIndex(270))
    }
}
