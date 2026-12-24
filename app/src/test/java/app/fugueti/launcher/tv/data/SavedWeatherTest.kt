package app.fugueti.launcher.tv.data

import app.fugueti.launcher.tv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SavedWeatherTest {
    @get:Rule val temp = TemporaryFolder()

    private fun repository(minutesAgo: Long): WeatherRepository {
        val file = File(temp.root, "weather.json")
        file.writeText("""{"city":"Santos","imperial":false,"wind":"KMH","at":${System.currentTimeMillis() - minutesAgo * 60_000},"place":"Santos",
            "answer":{"current":{"temperature_2m":27.6,"weather_code":63,"is_day":1},"daily":{"temperature_2m_min":[21.2],"temperature_2m_max":[30.8]}}}""")
        return WeatherRepository(file)
    }

    @Test fun aRecentReadingIsShownAtOnce() {
        val weather = repository(minutesAgo = 90).saved("Santos", false, WindUnit.KMH)!!.weather!!
        assertEquals(listOf(28, 21, 31), listOf(weather.temperature, weather.minTemperature, weather.maxTemperature))
        assertEquals(R.string.weather_rain, weather.description)
    }

    @Test fun notAnOldOne_norOfOtherSettings() {
        assertNull(repository(minutesAgo = 200).saved("Santos", false, WindUnit.KMH))
        assertNull(repository(minutesAgo = 5).saved("Recife", false, WindUnit.KMH))
        assertNull(repository(minutesAgo = 5).saved("Santos", true, WindUnit.KMH))
        assertNull(WeatherRepository(File(temp.root, "none.json")).saved("Santos", false, WindUnit.KMH))
    }
}
