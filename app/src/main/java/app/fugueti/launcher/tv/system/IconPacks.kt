package app.fugueti.launcher.tv.system

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Third-party icon packs in the de facto launcher format (ADW / Nova / Projectivy): an app that
 * declares one of [ACTIONS] and ships `appfilter.xml` (res/xml or assets) mapping
 * `ComponentInfo{pkg/activity}` to a drawable name. Read only through the pack's own resources:
 * no permission, nothing runs inside the pack.
 */
object IconPacks {
    private const val TAG = "IconPacks"

    /** ADW (most packs), Nova, Projectivy: together they cover practically every pack. */
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.spocky.projengmenu.icons.ACTION_PICK_ICON",
    )

    data class Pack(val packageName: String, val label: String)

    fun installed(context: Context): List<Pack> {
        val pm = context.packageManager
        return ACTIONS.flatMap { pm.queryIntentActivities(Intent(it), 0) }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != context.packageName }
            .map { Pack(it.first, it.second) }
            .sortedBy { it.label.lowercase() }
    }

    /** A loaded pack: component → drawable, read once. */
    class Loaded(val packageName: String, private val res: Resources, private val map: Map<String, String>, private val names: List<String>) {
        private val byPackage: Map<String, String> = map.entries
            .groupBy({ it.key.substringBefore('/') }, { it.value }).mapValues { it.value.first() }


        /** Every icon in the pack (drawable.xml when the pack has one, else what appfilter maps). */
        val all: List<String> get() = names

        /** The drawable name the pack maps to this activity (or to any activity of its package). */
        fun nameFor(component: ComponentName): String? =
            map["${component.packageName}/${component.className}"] ?: byPackage[component.packageName]

        /** Mapped drawables per vendor (com.amazon, br.com.claro…), built on the first guess. */
        private val byVendor: Map<String, Set<String>> by lazy {
            map.entries.groupBy({ vendorOf(it.key.substringBefore('/')) }, { it.value }).mapValues { it.value.toSet() }
        }
        /** Normalized drawable name → drawable, for exact name matches. */
        private val byNormalName: Map<String, String> by lazy {
            HashMap<String, String>().also { m -> (names + map.values).forEach { m.putIfAbsent(normalize(it), it) } }
        }

        /**
         * Packs are made for phones: TV apps often have their own package (com.netflix.ninja,
         * com.amazon.amazonvideo.livingroom). After the exact mapping, this tries the same vendor's
         * icons with a name like the app's, then the app's name alone (exact, never a generic one).
         */
        fun match(component: ComponentName, label: String): String? {
            nameFor(component)?.let { return it }
            val l = normalize(label)
            if (l.length < 3 || l in GENERIC) return null
            val vendor = byVendor[vendorOf(component.packageName)].orEmpty()
            vendor.firstOrNull { normalize(it) == l }?.let { return it }
            byNormalName[l]?.let { return it }
            // Same vendor, name contains the app's ("amazon_prime_video" for "Prime Video"): the shortest wins.
            vendor.filter { l in normalize(it) }.minByOrNull { it.length }?.let { return it }
            // Any icon whose name starts with a distinctive app name ("claro_tv_plus" for "Claro tv+").
            if (l.length >= 6) byNormalName.entries.filter { it.key.startsWith(l) }.minByOrNull { it.key.length }?.let { return it.value }
            return null
        }

        fun drawable(component: ComponentName, label: String): Drawable? = match(component, label)?.let(::drawable)

        @SuppressLint("DiscouragedApi", "UseCompatLoadingForDrawables")
        fun drawable(name: String): Drawable? {
            val id = runCatching {
                res.getIdentifier(name, "drawable", packageName).takeIf { it != 0 }
                    ?: res.getIdentifier(name, "mipmap", packageName).takeIf { it != 0 }
            }.getOrNull() ?: return null
            // The largest version the pack has: on a low-density TV (720p) the default one is small
            // and blurs once scaled up to fill the circle.
            val hi = runCatching { res.getDrawableForDensity(id, android.util.DisplayMetrics.DENSITY_XXXHIGH, null) }.getOrNull()
            return hi ?: runCatching { res.getDrawable(id, null) }.getOrNull()
        }
    }

    internal fun normalize(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** "com.amazon.avod" → "com.amazon"; country-first names keep one more part ("br.com.claro"). */
    private fun vendorOf(pkg: String): String {
        val parts = pkg.split('.')
        val n = if (parts.size > 2 && parts[0].length == 2 && parts[1] in setOf("com", "org", "net", "co", "gov")) 3 else 2
        return parts.take(n).joinToString(".")
    }

    /** App names too generic to guess an icon from. */
    private val GENERIC = setOf("tv", "app", "apps", "video", "videos", "music", "help", "timer", "timers", "files", "photos",
        "settings", "live", "home", "play", "store", "camera", "gallery", "browser", "guide", "games", "inputs", "media", "player")

    fun load(context: Context, packageName: String): Loaded? = runCatching {
        val res = context.packageManager.getResourcesForApplication(packageName)
        val map = HashMap<String, String>()
        parse(res, packageName, map)
        val names = drawableList(res, packageName).ifEmpty { map.values.distinct() }
        Log.i(TAG, "$packageName: ${map.size} mappings, ${names.size} icons")
        Loaded(packageName, res, map, names)
    }.onFailure { Log.w(TAG, "cannot load $packageName", it) }.getOrNull()

    /** drawable.xml (Blueprint and most templates): `<item drawable="name"/>`, grouped by `<category>`. */
    @SuppressLint("DiscouragedApi")
    private fun drawableList(res: Resources, pkg: String): List<String> {
        val id = res.getIdentifier("drawable", "xml", pkg)
        // The asset stream (packs without the res/xml copy) is closed once parsed.
        var stream: java.io.InputStream? = null
        val parser: XmlPullParser = if (id != 0) res.getXml(id) else {
            stream = runCatching { res.assets.open("drawable.xml") }.getOrNull() ?: return emptyList()
            XmlPullParserFactory.newInstance().newPullParser().apply { setInput(stream, "UTF-8") }
        }
        try {
        val out = LinkedHashSet<String>()
        runCatching {
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "item")
                    parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() }?.let(out::add)
            }
        }
        return out.toList()
        } finally { stream?.close(); (parser as? android.content.res.XmlResourceParser)?.close() }
    }

    @SuppressLint("DiscouragedApi")
    private fun parse(res: Resources, pkg: String, out: MutableMap<String, String>) {
        val id = res.getIdentifier("appfilter", "xml", pkg)
        // The asset stream (packs without the res/xml copy) is closed once parsed.
        var stream: java.io.InputStream? = null
        val parser: XmlPullParser = if (id != 0) res.getXml(id) else {
            stream = runCatching { res.assets.open("appfilter.xml") }.getOrNull() ?: return
            XmlPullParserFactory.newInstance().newPullParser().apply { setInput(stream, "UTF-8") }
        }
        try {
        // A malformed entry ends the read; what was read before it is kept.
        runCatching { while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val component = parser.getAttributeValue(null, "component") ?: continue
            val drawable = parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() } ?: continue
            // "ComponentInfo{pkg/activity}"; entries with an empty package or activity are skipped.
            val inner = component.substringAfter('{', "").substringBefore('}', "")
            val p = inner.substringBefore('/'); val a = inner.substringAfter('/', "")
            if (p.isEmpty() || a.isEmpty()) continue
            val full = if (a.startsWith('.')) p + a else a
            out.putIfAbsent("$p/$full", drawable)
        } }
        } finally { stream?.close(); (parser as? android.content.res.XmlResourceParser)?.close() }
    }
}

