package app.fugueti.launcher.tv.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.fugueti.launcher.tv.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class Weather(
    val temperature: Int,
    val imperial: Boolean,
    @DrawableRes val icon: Int,
    @StringRes val description: Int,
    val place: String,
    val minTemperature: Int = temperature,
    val maxTemperature: Int = temperature,
    /** % */
    val humidity: Int = 0,
    /** hPa (sea level) */
    val pressure: Int = 0,
    /** in [windUnit] */
    val windSpeed: Double = 0.0,
    val windUnit: WindUnit = WindUnit.KMH,
    /** degrees the wind blows from (0 = north) */
    val windDirection: Int = 0,
)

/**
 * Current weather from Open-Meteo (no API key; attribution required).
 * Location: the city or "lat, lon" entered by the user; otherwise an IP-based estimate (ipwho.is).
 */
class WeatherRepository {

    suspend fun fetch(city: String, imperial: Boolean, windUnit: WindUnit): Weather? = withContext(Dispatchers.IO) {
        val place = resolvePlace(city) ?: return@withContext null
        val units = (if (imperial) "&temperature_unit=fahrenheit" else "") + "&wind_speed_unit=${windUnit.apiValue}"
        val json = JSONObject(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m" +
                    "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto$units",
            ),
        )
        val current = json.getJSONObject("current")
        val daily = json.optJSONObject("daily")
        val code = current.optInt("weather_code")
        val temperature = current.optDouble("temperature_2m").roundToInt()
        Weather(
            temperature = temperature,
            imperial = imperial,
            icon = iconFor(code),
            description = descriptionFor(code),
            place = place.name,
            minTemperature = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt() ?: temperature,
            maxTemperature = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt() ?: temperature,
            humidity = current.optDouble("relative_humidity_2m", 0.0).roundToInt(),
            pressure = current.optDouble("pressure_msl", 0.0).roundToInt(),
            windSpeed = current.optDouble("wind_speed_10m", 0.0),
            windUnit = windUnit,
            windDirection = current.optDouble("wind_direction_10m", 0.0).roundToInt(),
        )
    }

    private data class Place(val lat: Double, val lon: Double, val name: String)

    private fun resolvePlace(city: String): Place? {
        val manual = city.trim()
        if (manual.isNotEmpty()) {
            parseCoordinates(manual)?.let { (lat, lon) -> return Place(lat, lon, manual) }
            geocode(manual)?.let { return it }
        }
        return ipPlace()
    }

    private fun geocode(name: String): Place? {
        val q = URLEncoder.encode(name, "UTF-8")
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        val json = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=$lang"))
        val hit = json.optJSONArray("results")?.optJSONObject(0) ?: return null
        return Place(hit.getDouble("latitude"), hit.getDouble("longitude"), hit.optString("name", name))
    }

    private fun ipPlace(): Place? {
        val json = JSONObject(get("https://ipwho.is/"))
        if (!json.optBoolean("success", true)) return null
        val lat = json.optDouble("latitude", Double.NaN)
        val lon = json.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return null
        return Place(lat, lon, json.optString("city"))
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", "FuguetiLauncherTV")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

internal fun parseCoordinates(text: String): Pair<Double, Double>? {
    val parts = text.split(",").map { it.trim() }
    if (parts.size != 2) return null
    val lat = parts[0].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
    val lon = parts[1].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
    return lat to lon
}

@DrawableRes
internal fun iconFor(code: Int): Int = when (code) {
    0 -> R.drawable.weather_clear
    1, 2 -> R.drawable.weather_partly
    3 -> R.drawable.weather_cloudy
    45, 48 -> R.drawable.weather_fog
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.weather_rain
    71, 73, 75, 77, 85, 86 -> R.drawable.weather_snow
    95, 96, 99 -> R.drawable.weather_storm
    else -> R.drawable.weather_cloudy
}

/** Compass point index 0..7 (N, NE, E, SE, S, SW, W, NW) for a direction in degrees. */
internal fun compassIndex(degrees: Int): Int = (((degrees % 360) + 360) % 360 + 22) / 45 % 8

@StringRes
internal fun descriptionFor(code: Int): Int = when (code) {
    0 -> R.string.weather_clear
    1, 2 -> R.string.weather_partly_cloudy
    3 -> R.string.weather_overcast
    45, 48 -> R.string.weather_fog
    51, 53, 55, 56, 57 -> R.string.weather_drizzle
    61, 63, 65, 66, 67, 80, 81, 82 -> R.string.weather_rain
    71, 73, 75, 77, 85, 86 -> R.string.weather_snow
    95, 96, 99 -> R.string.weather_storm
    else -> R.string.weather_overcast
}
