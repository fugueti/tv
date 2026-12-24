package app.fugueti.launcher.tv.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * Up to [COUNTS] max items from Continue watching, with their art cached locally and looked up
 * again once a day:
 * - Stremio links carry the IMDb id → exact art and details from Cinemeta (Stremio's public
 *   metadata service, no key);
 * - other apps → Cinemeta searched by title; without a match, the app's own poster.
 * YouTube videos never get here ([pick] leaves them out).
 * Images are stored at the screen width, so drawing them costs the same as a wallpaper.
 */
class FeaturedRepository(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val dir = File(context.filesDir, "featured").apply { mkdirs() }
    private val index = File(dir, "featured.json")
    private val screenWidth = context.resources.displayMetrics.widthPixels
    private val lowRam = context.getSystemService(ActivityManager::class.java).isLowRamDevice
    private val lock = Mutex()

    /** There while the spotlight has items; the index alone stays behind when the last one goes. */
    private val shown = File(context.filesDir, "featured_shown")

    /** It had items in the last run: it is about to come back, so the home screen keeps its place. */
    fun hasSaved(): Boolean = shown.exists()

    /**
     * The highlights for [watchNext], in its order: first what is cached (if it covers them all),
     * then with whatever was missing or old looked up. Link and episode always come from
     * [watchNext]. An item whose lookup fails (no network yet, service down) keeps what it had, or
     * shows the app's poster, and is tried again after a while.
     */
    fun featured(watchNext: List<TvProgram>): Flow<List<Featured>> = flow {
        val programs = watchNext.take(COUNTS.max())
        if (programs.isEmpty()) {
            shown.delete()
            emit(emptyList())
            return@flow
        }
        runCatching { shown.createNewFile() }
        var wait = RETRY_MS
        var first = true
        while (true) {
            val saved = lock.withLock { read() }
            val today = LocalDate.now().toString()
            val entries = programs.map { p -> saved[keyOf(p)]?.takeIf { it.source == sourceOf(p) } }
            if (first && entries.all { it != null }) emit(entries.mapIndexed { i, e -> e!!.featured(programs[i]) })
            first = false
            val built = lock.withLock {
                programs.mapIndexed { i, p ->
                    // The list changed or the screen is gone: the next lookup must not wait for this one.
                    currentCoroutineContext().ensureActive()
                    entries[i]?.takeIf { it.isCurrent(p, today) }?.copy(program = p) ?: build(p, entries[i], today)
                }
                    .also { if (it != saved.values.toList()) store(it) }
            }
            emit(built.map { it.featured() })
            if (built.all { it.complete }) break
            delay(wait)
            wait = (wait * 2).coerceAtMost(RETRY_MAX_MS)
        }
    }.flowOn(Dispatchers.IO)

    /** One item as stored in the index. */
    private data class Entry(
        val key: String,
        /** What its details belong to ([sourceOf]). */
        val source: String,
        /** When its details were looked up. */
        val day: String,
        /** False when something could not be fetched: worth another try. */
        val complete: Boolean,
        val title: String,
        /** Year, rating and genre; the episode is added from the program's link. */
        val facts: String,
        val description: String,
        val background: File?,
        /** The app's image when the art is the app's own poster; null when it is from Cinemeta. */
        val posterUri: String?,
        val logo: File?,
        val program: TvProgram,
    ) {
        fun isCurrent(p: TvProgram, today: String) = complete && day == today && (posterUri == null || posterUri == p.imageUri.orEmpty())

        fun featured(p: TvProgram = program) = Featured(
            key = key,
            title = title,
            info = listOfNotNull(facts.takeIf { it.isNotEmpty() }, episodeOf(p)).joinToString(" · "),
            description = description,
            background = background,
            logo = logo,
            program = p,
        )
    }

    /** Looks [p] up; [old] is its entry until now, kept when the lookup cannot be done. */
    private fun build(p: TvProgram, old: Entry?, today: String): Entry {
        var complete = true
        fun <T> attempt(block: () -> T?): T? = runCatching(block).onFailure { Log.w(TAG, "featured ${p.title}", it); complete = false }.getOrNull()

        val key = keyOf(p)
        // Already looked up today and only the app's poster changed (often with the episode).
        if (old != null && old.complete && old.day == today) {
            val poster = p.imageUri?.let { attempt { image(it, key, screenWidth, jpeg = true) } }
            return old.copy(background = poster ?: old.background, posterUri = p.imageUri.orEmpty(), complete = complete, program = p)
        }
        val meta = attempt { STREMIO.find(p.intentUri.orEmpty())?.let { cinemeta(it.groupValues[1], it.groupValues[2]) } ?: search(p.title) }
        // Not looked up, but known from before: only its own poster may need an update.
        if (!complete && old != null && old.posterUri == null && old.background != null) return old.copy(program = p, day = today, complete = false)

        val art = meta?.optString("background")?.takeIf { it.isNotBlank() }?.let { attempt { image(it, key, screenWidth, jpeg = true) } }
            // Could not be downloaded now: the art from before beats the app's poster.
            ?: old?.background?.takeIf { !complete && old.posterUri == null }
        val poster = p.imageUri?.takeIf { art == null && it.isNotBlank() }
        val background = art ?: poster?.let { attempt { image(it, key, screenWidth, jpeg = true) } } ?: old?.background
        val logo = meta?.optString("logo")?.takeIf { it.isNotBlank() }?.let { attempt { image(it, "${key}_logo", LOGO_W, jpeg = false) } }
            ?: old?.logo?.takeIf { !complete }
        return Entry(
            key = key,
            source = sourceOf(p),
            day = today,
            complete = complete,
            title = meta?.optString("name")?.takeIf { it.isNotBlank() } ?: p.title,
            facts = listOfNotNull(
                meta?.optString("releaseInfo")?.takeIf { it.isNotBlank() },
                meta?.optString("imdbRating")?.takeIf { it.isNotBlank() }?.let { "★ $it" },
                meta?.optJSONArray("genres")?.optString(0)?.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            description = meta?.optString("description").orEmpty(),
            background = background,
            posterUri = if (art == null) p.imageUri.orEmpty() else null,
            logo = logo,
            program = p,
        )
    }

    /** Details of one title; null when Cinemeta does not know it. Throws when it cannot be reached. */
    private fun cinemeta(type: String, id: String): JSONObject? =
        getBytes("$CINEMETA/meta/$type/$id.json")?.let { JSONObject(String(it)).optJSONObject("meta") }

    /** First series or movie with this name (case-insensitive): the whole title, then without the episode. */
    private fun search(title: String): JSONObject? {
        for (name in searchTitles(title)) {
            val q = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            for (type in listOf("series", "movie")) {
                val metas = getBytes("$CINEMETA/catalog/$type/top/search=$q.json")?.let { JSONObject(String(it)).optJSONArray("metas") } ?: continue
                for (i in 0 until minOf(metas.length(), 5)) {
                    val m = metas.optJSONObject(i) ?: continue
                    if (m.optString("name").equals(name, ignoreCase = true)) return cinemeta(type, m.optString("id")) ?: m
                }
            }
        }
        return null
    }

    /**
     * Stores the picture at [uri] scaled down to [maxWidth]; the file is named after [name] and the
     * address, so another picture is another file. Null when there is no such picture; throws when it
     * cannot be fetched now.
     */
    private fun image(uri: String, name: String, maxWidth: Int, jpeg: Boolean): File? {
        val target = File(dir, "${name}_${uri.hashCode().toUInt().toString(16)}" + if (jpeg) ".jpg" else ".png")
        if (target.exists()) return target
        val bytes = when (Uri.parse(uri).scheme?.lowercase()) {
            "http", "https" -> getBytes(uri)
            // Apps may hand out their posters through a provider or as a resource.
            "content", "android.resource" ->
                try {
                    resolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() }
                } catch (e: SecurityException) {
                    Log.w(TAG, "no access to $uri", e)
                    null
                }
            else -> null
        } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = widthSample(bounds.outWidth, bounds.outHeight, maxWidth, maxDecodePixels(lowRam)) }
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val bitmap = if (full.width > maxWidth) {
            Bitmap.createScaledBitmap(full, maxWidth, (full.height.toLong() * maxWidth / full.width).toInt().coerceAtLeast(1), true).also { full.recycle() }
        } else full
        val tmp = File(dir, target.name + ".tmp")
        try {
            // compress() reports a full disk by returning false: a cut picture must not be kept.
            val ok = tmp.outputStream().use { bitmap.compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 88, it) }
            check(ok && tmp.renameTo(target)) { "cannot write ${target.name}" }
        } finally {
            bitmap.recycle()
            tmp.delete()
        }
        return target
    }

    /** Stored entries by key. Those from older versions have no source, so they are looked up again. */
    private fun read(): Map<String, Entry> = runCatching {
        val items = JSONObject(index.readText()).getJSONArray("items")
        fun file(name: String) = name.takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.exists() }
        (0 until items.length()).map { i ->
            val o = items.getJSONObject(i)
            val background = file(o.optString("background"))
            val logo = file(o.optString("logo"))
            Entry(
                key = o.getString("key"),
                source = o.optString("source"),
                day = o.optString("day"),
                // A file that went missing is fetched again.
                complete = o.optBoolean("complete") && (background != null || o.optString("background").isBlank()) && (logo != null || o.optString("logo").isBlank()),
                title = o.getString("title"),
                facts = o.optString("facts"),
                description = o.optString("description"),
                background = background,
                posterUri = if (o.has("posterUri")) o.getString("posterUri") else null,
                logo = logo,
                program = TvProgram(
                    id = o.optLong("programId"),
                    title = o.optString("programTitle"),
                    imageUri = o.optString("imageUri").takeIf { it.isNotBlank() },
                    aspectRatio = o.optDouble("aspect", 16.0 / 9).toFloat(),
                    intentUri = o.optString("intentUri").takeIf { it.isNotBlank() },
                    packageName = o.optString("packageName"),
                ),
            )
        }.associateBy { it.key }
    }.getOrDefault(emptyMap())

    private fun store(items: List<Entry>) {
        val array = JSONArray()
        items.forEach { e ->
            array.put(JSONObject().apply {
                put("key", e.key); put("source", e.source); put("day", e.day); put("complete", e.complete)
                put("title", e.title); put("facts", e.facts); put("description", e.description)
                put("background", e.background?.name.orEmpty()); put("logo", e.logo?.name.orEmpty())
                e.posterUri?.let { put("posterUri", it) }
                put("programId", e.program.id); put("programTitle", e.program.title); put("imageUri", e.program.imageUri.orEmpty())
                put("aspect", e.program.aspectRatio.toDouble()); put("intentUri", e.program.intentUri.orEmpty()); put("packageName", e.program.packageName)
            })
        }
        // Aside first: cut by a full disk or a power loss, the index in use stays whole.
        runCatching {
            val tmp = File(dir, index.name + ".tmp")
            tmp.writeText(JSONObject().put("items", array).toString())
            check(tmp.renameTo(index)) { "cannot write ${index.name}" }
        }.onFailure { Log.w(TAG, "index not saved", it) }
        // Files of items no longer featured.
        val keep = items.flatMap { listOfNotNull(it.background?.name, it.logo?.name) }.toSet() + index.name
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    /** The content at [url]; null when the server says it does not have it. Throws when it cannot be fetched now. */
    private fun getBytes(url: String): ByteArray? {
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
                // Gone or never there: asking again will not help (unlike a timeout or "too many requests").
                if (code in 400..499 && code != 408 && code != 429) return null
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
            val ordered = rows.filter { it.key == ChannelRepository.WATCH_NEXT_KEY || isResumeRow(it.title) }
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

        /** Names to look [title] up by, best first: "Dune: Part Two" is a film, "Tulsa King - Go West" an episode. */
        internal fun searchTitles(title: String): List<String> =
            listOf(title.trim(), title.substringBefore(" - ").substringBefore(" – ").trim(), cleanTitle(title)).distinct().filter { it.length >= 2 }

        /** What an item's details belong to: the IMDb id in a Stremio link, otherwise the title. */
        internal fun sourceOf(p: TvProgram): String = STREMIO.find(p.intentUri.orEmpty())?.groupValues?.get(2) ?: p.title

        /** "S3 E6" from a Stremio link. */
        internal fun episodeOf(p: TvProgram): String? =
            STREMIO.find(p.intentUri.orEmpty())?.groupValues?.get(3)
                ?.let { EPISODE.find(it.replace("%3A", ":", ignoreCase = true)) }
                ?.let { "S${it.groupValues[1]} E${it.groupValues[2]}" }

        /** Whether a row is the app's own "continue watching" ("Stremio: Continue Watching"), not e.g. "Movies to watch". */
        internal fun isResumeRow(title: String) = RESUME.any { it.containsMatchIn(title) }

        private const val TAG = "Featured"
        private const val RETRY_MS = 60_000L
        private const val RETRY_MAX_MS = 30 * 60_000L
        private const val LOGO_W = 720
        private const val CINEMETA = "https://v3-cinemeta.strem.io"
        /** stremio:///detail/series/tt16358384/tt16358384%3A3%3A6 */
        private val STREMIO by lazy { Regex("""stremio:///detail/(series|movie)/(tt\d+)(?:/([^?]+))?""") }
        private val YOUTUBE by lazy { Regex("""youtube\.com/watch\?v=([\w-]{6,})""") }
        /**
         * Phrases in the languages the apps' rows usually come in; whole words only. Lazy, and first
         * used off the main thread: compiling them takes about 0.3 s on TVs.
         */
        private val RESUME by lazy { listOf(
            // en
            """(continue|keep|resume|currently|still) (watching|playing)""", """(continue|pick up|resume) where""",
            // pt, es
            """(contin\p{L}*|segu\p{L}*|sigue|siga) (a )?(assistindo|assistir|vendo|viendo|ver)""", """contin\p{L}* (de|desde)? ?(d?onde)""",
            // fr, it
            """(continue[rz]?|poursui\p{L}*) (à regarder|la lecture|le visionnage)""", """continua (a guardare|la visione|da dove)""",
            // de
            """weiter ?(an)?(schauen|sehen|gucken|ansehen)""",
            // On their own these already mean it.
            """(resume|retomar|reprendre|reprenez|riprendi|fortsetzen)""",
        ).map { Regex("""(?<!\p{L})$it(?!\p{L})""", RegexOption.IGNORE_CASE) } +
            // A row called just "Continue", with or without the app's name before it.
            Regex("""(^|: )(continue|continuar|continuer|continua|continúa)$""", RegexOption.IGNORE_CASE) }
        private val EPISODE by lazy { Regex(""":(\d+):(\d+)$""") }
    }
}

/** inSampleSize for a [w] × [h] picture to be stored [maxWidth] wide, never decoding above [maxPixels]. */
internal fun widthSample(w: Int, h: Int, maxWidth: Int, maxPixels: Int): Int {
    var sample = 1
    while (w / (sample * 2) >= maxWidth || w.toLong() * h / (sample.toLong() * sample) > maxPixels) sample *= 2
    return sample
}
