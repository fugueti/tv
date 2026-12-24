package app.fugueti.launcher.tv.data

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart

/** One item of a row (a channel program or a "Continue watching" entry). */
data class TvProgram(
    val id: Long,
    val title: String,
    val imageUri: String?,
    /** Poster width / height. */
    val aspectRatio: Float,
    val intentUri: String?,
    val packageName: String,
)

/** Home screen row. [key] is stable across reads and is used to reorder/remove it. */
data class TvRow(
    val key: String,
    val title: String,
    val packageName: String?,
    val programs: List<TvProgram>,
)

/**
 * Reads app channels (preview channels) and "Continue watching" (Watch Next) from the TvProvider.
 * Requires READ_TV_LISTINGS (a runtime permission); without it the provider only returns this
 * app's own data, i.e. nothing.
 */
class ChannelRepository(context: Context, private val watchNextTitle: String, private val maxPerRow: Int = 30) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver
    private val pm = this.context.packageManager

    fun hasPermission(): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Re-emits when the provider changes (apps update their channels) or when [refresh] emits. */
    @OptIn(FlowPreview::class)
    fun rows(refresh: Flow<Unit>): Flow<List<TvRow>> =
        // Apps rewrite their channels in bursts (YouTube, partner customizers): 2 s debounce. Every
        // onResume also refreshes; distinctUntilChanged keeps identical reads from recomposing home.
        merge(refresh, providerChanges().debounce(2_000))
            .onStart { emit(Unit) }
            .conflate()
            .map { read() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    /** The rows of the last read that worked: a failed one must not empty the home screen. */
    @Volatile private var lastRows: List<TvRow>? = null

    /** No read has worked yet in this process: the first one may take a while (slow on Sony). */
    val neverRead: Boolean get() = lastRows == null

    private fun read(): List<TvRow> {
        if (!hasPermission()) return emptyList()
        return runCatching { query() }
            .onSuccess { lastRows = it }
            .getOrElse { Log.w(TAG, "channels not read", it); lastRows.orEmpty() }
    }

    private fun providerChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = runCatching { resolver.registerContentObserver(BASE, true, observer) }.isSuccess
        awaitClose { if (registered) resolver.unregisterContentObserver(observer) }
    }

    fun query(): List<TvRow> = buildList {
        watchNextRow()?.let(::add)
        addAll(channelRows())
    }.also(::logRows)

    private val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Debug builds only: logs what each row contains (to investigate channel content). */
    private fun logRows(rows: List<TvRow>) {
        if (!debuggable) return
        rows.forEach { row ->
            Log.d(TAG, "ROW ${row.key} \"${row.title}\" (${row.programs.size})")
            row.programs.forEach { Log.d(TAG, "  - [${it.packageName}] ${it.title} | ${it.intentUri?.take(120)}") }
        }
    }

    private fun watchNextRow(): TvRow? {
        val programs = mutableListOf<Pair<Long, TvProgram>>()
        resolver.query(WATCH_NEXT, null, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.int("browsable", 1) == 0) continue
                val program = c.toProgram() ?: continue
                programs += c.long("last_engagement_time_utc_millis") to program
            }
        }
        val items = programs.sortedByDescending { it.first }.map { it.second }
            .distinctBy { it.packageName to it.title }
            .take(maxPerRow)
        return if (items.isEmpty()) null else TvRow(WATCH_NEXT_KEY, watchNextTitle, null, items)
    }

    private fun channelRows(): List<TvRow> {
        data class Channel(val id: Long, val pkg: String, val name: String)
        val channels = mutableListOf<Channel>()
        resolver.query(CHANNELS, null, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (debuggable && c.string("type") == "TYPE_PREVIEW") {
                    Log.d(TAG, "CHANNEL ${c.long("_id")} [${c.string("package_name")}] \"${c.string("display_name")}\" browsable=${c.int("browsable", -1)}")
                }
                // Only app channels (tuner channels number in the hundreds). Not-yet-approved ones
                // (browsable=0, e.g. on a fresh Google TV) count too: the user picks in Sources.
                if (c.string("type") != "TYPE_PREVIEW") continue
                val pkg = c.string("package_name") ?: continue
                channels += Channel(c.long("_id"), pkg, c.string("display_name").orEmpty())
            }
        }
        if (channels.isEmpty()) return emptyList()

        val byChannel = mutableMapOf<Long, MutableList<Pair<Int, TvProgram>>>()
        resolver.query(PREVIEW_PROGRAMS, null, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.int("browsable", 1) == 0) continue
                val program = c.toProgram() ?: continue
                byChannel.getOrPut(c.long("channel_id")) { mutableListOf() } += c.int("weight", 0) to program
            }
        }
        // Before empty channels are dropped, so a key does not change when a channel fills up.
        val keys = uniqueKeys(channels.map { "ch:${it.pkg}:${it.name.replace('\n', ' ')}" })
        return channels.mapIndexedNotNull { i, ch ->
            val programs = byChannel[ch.id].orEmpty().sortedByDescending { it.first }.map { it.second }.take(maxPerRow)
            if (programs.isEmpty()) return@mapIndexedNotNull null
            val app = appLabel(ch.pkg)
            TvRow(
                key = keys[i],
                title = when {
                    ch.name.isBlank() || ch.name.equals(app, ignoreCase = true) -> app
                    app.isBlank() -> ch.name
                    else -> "$app: ${ch.name}"
                },
                packageName = ch.pkg,
                programs = programs,
            )
        }
    }

    private fun appLabel(pkg: String): String =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().trim() }.getOrDefault("")

    private fun Cursor.toProgram(): TvProgram? {
        val poster = string("poster_art_uri")
        val thumb = string("thumbnail_uri")
        val usePoster = !poster.isNullOrBlank()
        val image = if (usePoster) poster else thumb
        val ratio = aspectRatio(if (usePoster) int("poster_art_aspect_ratio", 0) else int("thumbnail_aspect_ratio", 0))
        val title = string("title").orEmpty()
        if (image.isNullOrBlank() && title.isBlank()) return null
        return TvProgram(
            id = long("_id"),
            title = title,
            imageUri = image,
            aspectRatio = ratio,
            intentUri = string("intent_uri"),
            packageName = string("package_name").orEmpty(),
        )
    }

    private fun Cursor.string(column: String): String? =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getString)

    private fun Cursor.long(column: String): Long =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong) ?: 0L

    private fun Cursor.int(column: String, default: Int): Int =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getInt) ?: default

    companion object {
        const val WATCH_NEXT_KEY = "watch_next"

        /** Not a public SDK constant (TvContract), but a regular runtime permission. */
        const val PERMISSION = "android.permission.READ_TV_LISTINGS"
        private const val TAG = "ChannelRepository"
        private val BASE: Uri = Uri.parse("content://android.media.tv")
        private val CHANNELS: Uri = Uri.parse("content://android.media.tv/channel")
        private val PREVIEW_PROGRAMS: Uri = Uri.parse("content://android.media.tv/preview_program")
        private val WATCH_NEXT: Uri = Uri.parse("content://android.media.tv/watch_next_program")
    }
}

/**
 * An app may publish two channels with the same name; two rows with the same key crash the home
 * grid. The first keeps its key (saved orders still match), the next ones get "#2", "#3"…
 */
internal fun uniqueKeys(keys: List<String>): List<String> {
    val taken = keys.toHashSet()
    val seen = HashSet<String>()
    return keys.map { key ->
        if (seen.add(key)) return@map key
        var n = 2
        while (!taken.add("$key#$n")) n++
        "$key#$n"
    }
}

/** TvContract ASPECT_RATIO_* constants. */
internal fun aspectRatio(code: Int): Float = when (code) {
    0 -> 16f / 9f
    1 -> 3f / 2f
    2 -> 4f / 3f
    3 -> 1f
    4 -> 2f / 3f
    5 -> 1f / 1.441f // MOVIE_POSTER
    else -> 16f / 9f
}

/** Visible rows in final order: saved order first, then new rows in their natural order. */
internal fun arrangeRows(rows: List<TvRow>, settings: LauncherSettings, order: List<String> = settings.rowOrder): List<TvRow> {
    val visible = rows.filter { settings.isRowVisible(it) }
    val byKey = visible.associateBy { it.key }
    val manual = order.distinct().mapNotNull { byKey[it] }
    val manualKeys = manual.mapTo(HashSet()) { it.key }
    return manual + visible.filter { it.key !in manualKeys }
}
