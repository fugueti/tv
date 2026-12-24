package app.fugueti.launcher.tv.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.fugueti.launcher.tv.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.util.Log
import java.io.File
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
    /** in [windUnit] */
    val windSpeed: Double = 0.0,
    val windUnit: WindUnit = WindUnit.KMH,
    /** degrees the wind blows from (0 = north) */
    val windDirection: Int = 0,
)

/** What the home screen shows; [placeNotFound]: the city typed in the settings does not exist. */
data class WeatherReading(val weather: Weather? = null, val placeNotFound: Boolean = false)

/**
 * Current weather from Open-Meteo (no API key; attribution required).
 * Location: the city or "lat, lon" entered by the user, or an IP-based estimate (ipwho.is) when
 * that is empty. An unknown city shows no weather: the IP's would pass for the weather there.
 */
class WeatherRepository(private val file: File) {

    private data class Cached(val key: Triple<String, Boolean, WindUnit>, val at: Long, val reading: WeatherReading)

    /** Last reading, process-wide: a recreated home Activity reuses it instead of fetching again. */
    @Volatile private var last: Cached? = null

    private companion object {
        const val STALE_MS = 3 * 60 * 60 * 1000L
        const val PLACE_MS = 6 * 60 * 60 * 1000L
    }

    /**
     * The last reading for these settings while it still says something (up to 3 h), from disk when
     * the process is new: low-RAM TVs close Fugueti while another app is open.
     */
    fun saved(city: String, imperial: Boolean, windUnit: WindUnit): WeatherReading? {
        val key = Triple(city, imperial, windUnit)
        if (last == null) last = runCatching { load() }.getOrNull()
        return last?.takeIf { it.key == key && System.currentTimeMillis() - it.at in 0 until STALE_MS }?.reading
    }

    private fun load(): Cached? {
        if (!file.isFile) return null
        val o = JSONObject(file.readText())
        val imperial = o.getBoolean("imperial")
        val wind = WindUnit.valueOf(o.getString("wind"))
        // The service's own answer, not the icon and text ids: those change with every version.
        return Cached(Triple(o.getString("city"), imperial, wind), o.getLong("at"), WeatherReading(readWeather(o.getJSONObject("answer"), o.getString("place"), imperial, wind)))
    }

    private fun save(city: String, imperial: Boolean, windUnit: WindUnit, place: String, answer: JSONObject) {
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONObject().put("city", city).put("imperial", imperial).put("wind", windUnit.name)
                .put("at", System.currentTimeMillis()).put("place", place).put("answer", answer).toString())
            check(tmp.renameTo(file)) { "cannot write ${file.name}" }
        }.onFailure { Log.w("WeatherRepository", "weather not saved", it) }
    }

    /**
     * The weather for these settings, from memory when it is younger than [maxAgeMs]; returns it
     * with how long until the next refresh is due (sooner after a failure).
     */
    suspend fun current(city: String, imperial: Boolean, windUnit: WindUnit, maxAgeMs: Long, retryMs: Long): Pair<WeatherReading, Long> {
        val key = Triple(city, imperial, windUnit)
        val now = System.currentTimeMillis()
        last?.takeIf { it.key == key && now - it.at in 0 until maxAgeMs }?.let { return it.reading to (maxAgeMs - (now - it.at)) }
        val fresh = runCatching { fetch(city, imperial, windUnit) }.getOrNull()
        if (fresh != null) last = Cached(key, now, fresh)
        // Wi-Fi often is not up yet right after the TV wakes: keep the last reading (up to 3 h old)
        // on screen instead of blanking the weather until the retry.
        val shown = fresh ?: last?.takeIf { it.key == key && now - it.at in 0 until STALE_MS }?.reading
        return (shown ?: WeatherReading()) to (if (fresh == null) retryMs else maxAgeMs)
    }

    suspend fun fetch(city: String, imperial: Boolean, windUnit: WindUnit): WeatherReading? = withContext(Dispatchers.IO) {
        val place = resolvePlace(city) ?: return@withContext if (city.isBlank()) null else WeatherReading(placeNotFound = true)
        val units = (if (imperial) "&temperature_unit=fahrenheit" else "") + "&wind_speed_unit=${windUnit.apiValue}"
        val json = JSONObject(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code,is_day,wind_speed_10m,wind_direction_10m" +
                    "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto$units",
            ),
        )
        val weather = readWeather(json, place.name, imperial, windUnit)
        save(city, imperial, windUnit, place.name, json)
        WeatherReading(weather)
    }

    private fun readWeather(json: JSONObject, place: String, imperial: Boolean, windUnit: WindUnit): Weather {
        val current = json.getJSONObject("current")
        val daily = json.optJSONObject("daily")
        val code = current.optInt("weather_code")
        val temperature = current.optDouble("temperature_2m").roundToInt()
        return Weather(
            temperature = temperature,
            imperial = imperial,
            icon = iconFor(code, isDay = current.optInt("is_day", 1) == 1),
            description = descriptionFor(code),
            place = place,
            minTemperature = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt() ?: temperature,
            maxTemperature = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt() ?: temperature,
            humidity = current.optDouble("relative_humidity_2m", 0.0).roundToInt(),
            windSpeed = current.optDouble("wind_speed_10m", 0.0),
            windUnit = windUnit,
            windDirection = current.optDouble("wind_direction_10m", 0.0).roundToInt(),
        )
    }

    private data class Place(val lat: Double, val lon: Double, val name: String)

    private class FoundPlace(val city: String, val at: Long, val place: Place)

    /** A TV does not move between two readings: the place is looked up again only after [PLACE_MS]. */
    @Volatile private var lastPlace: FoundPlace? = null

    private fun resolvePlace(city: String): Place? {
        val manual = city.trim()
        parseCoordinates(manual)?.let { (lat, lon) -> return Place(lat, lon, manual) }
        val now = System.currentTimeMillis()
        lastPlace?.takeIf { it.city == manual && now - it.at in 0 until PLACE_MS }?.let { return it.place }
        val place = if (manual.isEmpty()) ipPlace() else geocodeQueries(manual).firstNotNullOfOrNull(::geocode)
        if (place != null) lastPlace = FoundPlace(manual, now, place)
        return place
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

/** The service knows "São Paulo, SP" but not "São Paulo - SP" or "São Paulo/SP". */
internal fun geocodeQueries(city: String): List<String> =
    listOf(city, city.replace(Regex("""\s+[-–]\s+|\s*/\s*"""), ", ")).distinct()

internal fun parseCoordinates(text: String): Pair<Double, Double>? {
    val parts = text.split(",").map { it.trim() }
    if (parts.size != 2) return null
    val lat = parts[0].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
    val lon = parts[1].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
    return lat to lon
}

@DrawableRes
/** At night (Open-Meteo `is_day` = 0) clear and partly cloudy show the moon instead of the sun. */
internal fun iconFor(code: Int, isDay: Boolean = true): Int = when (code) {
    0 -> if (isDay) R.drawable.weather_clear else R.drawable.weather_clear_night
    1, 2 -> if (isDay) R.drawable.weather_partly else R.drawable.weather_partly_night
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
