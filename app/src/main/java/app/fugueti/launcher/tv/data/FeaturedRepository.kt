package app.fugueti.launcher.tv.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/**
 * One highlight at the top of the home screen (like Google TV's), always something the user is
 * already watching: taken from Continue watching, never an ad. [background] and [logo] are files
 * in app storage.
 */
data class Featured(
    val key: String,
    val title: String,
    /** "2022– · ★ 7.9 · Crime · S3 E6"; may be empty. */
    val info: String,
    val description: String,
    val background: File?,
    val logo: File?,
    val program: TvProgram,
)

/**
 * Picks up to [COUNTS] max items from Continue watching once a day and caches their art locally:
 * - Stremio links carry the IMDb id → exact art and details from Cinemeta (Stremio's public
 *   metadata service, no key);
 * - other apps → Cinemeta searched by title; without a match, the app's own poster.
 * YouTube videos never get here ([pick] leaves them out).
 * Images are stored at the screen width, so drawing them costs the same as a wallpaper.
 */
class FeaturedRepository(context: Context) {
    private val dir = File(context.filesDir, "featured").apply { mkdirs() }
    private val index = File(dir, "featured.json")
    private val screenWidth = context.resources.displayMetrics.widthPixels
    private val lock = Mutex()

    /** Cached highlights when they are from today and still in Continue watching; refreshed otherwise. */
    suspend fun featured(watchNext: List<TvProgram>): List<Featured> = lock.withLock {
        withContext(Dispatchers.IO) {
            val candidates = watchNext.take(COUNTS.max())
            if (candidates.isEmpty()) return@withContext emptyList()
            val cached = read()
            val keys = candidates.map(::keyOf)
            val fresh = cached?.takeIf { it.first == LocalDate.now().toString() }?.second
            if (fresh != null && fresh.isNotEmpty() && fresh.map { it.key }.toSet() == keys.toSet()) return@withContext fresh
            val built = candidates.mapNotNull { p -> runCatching { build(p) }.onFailure { Log.w(TAG, "featured ${p.title}", it) }.getOrNull() }
            write(built)
            // Files of items no longer featured.
            val keep = built.flatMap { listOfNotNull(it.background?.name, it.logo?.name) }.toSet() + index.name
            dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            built
        }
    }

    private fun build(p: TvProgram): Featured {
        val key = keyOf(p)
        val stremio = p.intentUri?.let { STREMIO.find(it) }
        val meta: JSONObject? = when {
            stremio != null -> cinemeta(stremio.groupValues[1], stremio.groupValues[2])
            else -> search(cleanTitle(p.title))
        }
        val backgroundUrl = when {
            meta?.optString("background").orEmpty().isNotBlank() -> meta!!.optString("background")
            else -> p.imageUri
        }
        val background = backgroundUrl?.let { download(it, File(dir, "$key.jpg"), screenWidth, jpeg = true) }
        val logo = meta?.optString("logo")?.takeIf { it.isNotBlank() }?.let { download(it, File(dir, "${key}_logo.png"), LOGO_W, jpeg = false) }
        val episode = stremio?.groupValues?.getOrNull(3)?.let { EPISODE.find(Uri.decode(it)) }
            ?.let { "S${it.groupValues[1]} E${it.groupValues[2]}" }
        val info = listOfNotNull(
            meta?.optString("releaseInfo")?.takeIf { it.isNotBlank() },
            meta?.optString("imdbRating")?.takeIf { it.isNotBlank() }?.let { "★ $it" },
            meta?.optJSONArray("genres")?.optString(0)?.takeIf { it.isNotBlank() },
            episode,
        ).joinToString(" · ")
        return Featured(
            key = key,
            title = meta?.optString("name")?.takeIf { it.isNotBlank() } ?: p.title,
            info = info,
            description = meta?.optString("description").orEmpty(),
            background = background,
            logo = logo,
            program = p,
        )
    }


    private fun cinemeta(type: String, id: String): JSONObject? =
        runCatching { JSONObject(get("$CINEMETA/meta/$type/$id.json")).optJSONObject("meta") }.getOrNull()

    /** First series or movie whose name matches the title (case-insensitive). */
    private fun search(title: String): JSONObject? {
        if (title.length < 2) return null
        val q = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        for (type in listOf("series", "movie")) {
            val metas = runCatching { JSONObject(get("$CINEMETA/catalog/$type/top/search=$q.json")).optJSONArray("metas") }.getOrNull() ?: continue
            for (i in 0 until minOf(metas.length(), 5)) {
                val m = metas.optJSONObject(i) ?: continue
                if (m.optString("name").equals(title, ignoreCase = true)) return cinemeta(type, m.optString("id")) ?: m
            }
        }
        return null
    }

    /** Downloads and stores the image scaled down to [maxWidth]; null when it fails. */
    private fun download(url: String, target: File, maxWidth: Int, jpeg: Boolean): File? {
        if (target.exists()) return target
        val bytes = runCatching { getBytes(url) }.getOrNull() ?: return null
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val bitmap = if (full.width > maxWidth) {
            Bitmap.createScaledBitmap(full, maxWidth, (full.height.toLong() * maxWidth / full.width).toInt(), true).also { full.recycle() }
        } else full
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { bitmap.compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 88, it) }
        bitmap.recycle()
        return target.takeIf { tmp.renameTo(it) }
    }

    private fun read(): Pair<String, List<Featured>>? = runCatching {
        val json = JSONObject(index.readText())
        val items = json.getJSONArray("items")
        json.getString("day") to (0 until items.length()).map { i ->
            val o = items.getJSONObject(i)
            Featured(
                key = o.getString("key"),
                title = o.getString("title"),
                info = o.optString("info"),
                description = o.optString("description"),
                background = o.optString("background").takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.exists() },
                logo = o.optString("logo").takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.exists() },
                program = TvProgram(
                    id = o.optLong("programId"),
                    title = o.optString("programTitle"),
                    imageUri = o.optString("imageUri").takeIf { it.isNotBlank() },
                    aspectRatio = o.optDouble("aspect", 16.0 / 9).toFloat(),
                    intentUri = o.optString("intentUri").takeIf { it.isNotBlank() },
                    packageName = o.optString("packageName"),
                ),
            )
        }
    }.getOrNull()

    private fun write(items: List<Featured>) {
        val array = JSONArray()
        items.forEach { f ->
            array.put(JSONObject().apply {
                put("key", f.key); put("title", f.title); put("info", f.info); put("description", f.description)
                put("background", f.background?.name.orEmpty()); put("logo", f.logo?.name.orEmpty())
                put("programId", f.program.id); put("programTitle", f.program.title); put("imageUri", f.program.imageUri.orEmpty())
                put("aspect", f.program.aspectRatio.toDouble()); put("intentUri", f.program.intentUri.orEmpty()); put("packageName", f.program.packageName)
            })
        }
        runCatching { index.writeText(JSONObject().put("day", LocalDate.now().toString()).put("items", array).toString()) }
    }

    private fun get(url: String): String = String(getBytes(url))

    private fun getBytes(url: String): ByteArray {
        var current = url
        repeat(4) {
            val c = URL(current).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 8_000
                c.readTimeout = 12_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "FuguetiLauncherTV")
                val code = c.responseCode
                // metahub answers 307 to an image CDN on another host (not followed automatically across hosts).
                if (code in 300..399) {
                    current = URL(URL(current), c.getHeaderField("Location") ?: error("redirect")).toString(); return@repeat
                }
                if (code != 200) error("HTTP $code for $current")
                return c.inputStream.use { it.readBytes() }
            } finally {
                c.disconnect()
            }
        }
        error("too many redirects")
    }

    companion object {
        /** Spotlight sizes offered in Suggestions; 3 is the default. */
        val COUNTS = listOf(3, 5, 10)

        /** Cache key of one item: its art files are named after it. */
        fun keyOf(p: TvProgram) = "${p.packageName}:${p.title}".hashCode().toUInt().toString(16)

        /**
         * Up to [max] movies/series for the highlight. YouTube videos stay out. Continue watching
         * comes first, then the apps' rows (e.g. "Stremio: Continue Watching"), taken one per app
         * before any app repeats so the highlight spreads across apps.
         */
        fun pick(rows: List<TvRow>, dismissed: Set<String> = emptySet(), max: Int = COUNTS.first()): List<TvProgram> {
            // App rows only when they are the app's own "continue watching": other rows are often
            // promos (Netflix sign-up, TCL Channel news), and the highlight carries no ads.
            val ordered = rows.filter { it.key == ChannelRepository.WATCH_NEXT_KEY || RESUME.containsMatchIn(it.title) }
                .sortedBy { if (it.key == ChannelRepository.WATCH_NEXT_KEY) 0 else 1 }
                .flatMap { it.programs }
                .filterNot { isYoutube(it) || seriesKey(it) in dismissed }
                .distinctBy { cleanTitle(it.title).lowercase() }
            val byApp = ordered.groupBy { it.packageName }.values.map { it.iterator() }
            val out = mutableListOf<TvProgram>()
            while (out.size < max && byApp.any { it.hasNext() }) {
                for (it in byApp) if (out.size < max && it.hasNext()) out += it.next()
            }
            return out
        }

        /**
         * What Dismiss remembers: the series name alone, so the same show neither returns from
         * another app (Stremio and Paramount+) nor with its next episode.
         */
        fun seriesKey(p: TvProgram) = cleanTitle(p.title).lowercase()

        internal fun isYoutube(p: TvProgram) =
            p.packageName.startsWith("com.google.android.youtube") ||
                p.intentUri?.let { YOUTUBE.containsMatchIn(it) || "youtu.be/" in it } == true

        /** "Tulsa King - Go West, Old Man" → "Tulsa King" (apps append the episode name). */
        internal fun cleanTitle(title: String) = title.substringBefore(" - ").substringBefore(" – ").substringBefore(": ").trim()

        private const val TAG = "Featured"
        private const val LOGO_W = 720
        private const val CINEMETA = "https://v3-cinemeta.strem.io"
        /** stremio:///detail/series/tt16358384/tt16358384%3A3%3A6 */
        private val STREMIO = Regex("""stremio:///detail/(series|movie)/(tt\d+)(?:/([^?]+))?""")
        private val YOUTUBE = Regex("""youtube\.com/watch\?v=([\w-]{6,})""")
        private val RESUME = Regex("""continu|watching|resume|keep watching|assist|seguir|reprendre|weiter|riprendi""", RegexOption.IGNORE_CASE)
        private val EPISODE = Regex(""":(\d+):(\d+)$""")
    }
}
