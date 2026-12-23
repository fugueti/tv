package app.fugueti.launcher.tv.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import app.fugueti.launcher.tv.system.IconPacks
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AppImage(
    val bitmap: ImageBitmap,
    val isBanner: Boolean,
    /** Covers its whole tile, so a see-through tile needs no card behind it. */
    val solid: Boolean = isBanner && isSolid(bitmap),
)

/** Samples the middle of [image] (inside the circle of a round tile) for see-through pixels. */
private fun isSolid(image: ImageBitmap): Boolean = runCatching {
    val b = image.asAndroidBitmap()
    (2..8).all { y -> (2..8).all { x -> android.graphics.Color.alpha(b.getPixel(b.width * x / 10, b.height * y / 10)) > 250 } }
}.getOrDefault(false)

/**
 * Loads the app's TV banner (or its icon when there is no banner) off the main thread, with a cache.
 * Banners are rendered at the grid tile's real size in pixels (focused zoom included), not a fixed
 * 320x180: on a 720p TV that is ~190x107, a third of the memory and texture upload.
 */
class AppImageLoader(context: Context, lowRam: Boolean = false) {
    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    /** The icon pack in use (Settings → Apps → Icon pack); tiles reload when it changes. */
    var pack by mutableStateOf<IconPacks.Loaded?>(null)
        private set

    /** Per-app choices (package → [IconChoice]); tiles reload when they change. */
    var overrides by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** Bumped when a pack in use changes on the TV: tiles redraw from the fresh pack. */
    var generation by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    private val loadedPacks = HashMap<String, IconPacks.Loaded?>()

    /** The pack chosen in Settings, even while it is uninstalled ([pack] is then null). */
    @Volatile private var selected: String? = null
    // One package broadcast at a time: an update sends REMOVED, ADDED and REPLACED together.
    private val forgetting = kotlinx.coroutines.sync.Mutex()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * A pack was updated or removed: its Resources must not be reused. Called from a broadcast on
     * the main thread, so the work (and any lock held by a pack being parsed) runs on IO.
     */
    fun forgetPack(packageName: String) {
        scope.launch { forgetting.withLock {
            synchronized(loadedPacks) { loadedPacks.remove(packageName); packEpoch++ }
            synchronized(linePacks) { linePacks.remove(packageName) }
            if (selected == packageName) {
                cache.evictAll()
                val fresh = loadedPack(packageName)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    // Switched to another pack meanwhile: that choice wins.
                    if (selected == packageName) { pack = fresh; generation++ }
                }
            } else if (overrides.values.any { it.startsWith("$packageName/") }) {
                cache.evictAll()
                kotlinx.coroutines.withContext(Dispatchers.Main) { generation++ }
            }
        } }
    }

    /** Drops packs only browsed in Change icon: keeps the selected one and those apps use. */
    fun trimPacks() {
        val used = overrides.values.mapNotNull { IconChoice.parse(it)?.takeIf { c -> !c.original && !c.image }?.pack }.toSet() + listOfNotNull(selected)
        synchronized(loadedPacks) { loadedPacks.keys.retainAll(used); packEpoch++ }
        synchronized(linePacks) { linePacks.keys.retainAll(used) }
    }

    /** A pack, loaded once and kept (its appfilter is parsed on first use, outside the lock). */
    fun loadedPack(packageName: String): IconPacks.Loaded? {
        val epoch = synchronized(loadedPacks) {
            if (packageName in loadedPacks) return loadedPacks[packageName]
            packEpoch
        }
        val loaded = IconPacks.load(appContext, packageName)
        return synchronized(loadedPacks) {
            when {
                // Forgotten or trimmed while parsing: the result may hold old Resources, or was
                // only browsed; it is returned but not kept.
                packEpoch != epoch -> loaded
                packageName in loadedPacks -> loadedPacks[packageName]
                else -> loaded.also { loadedPacks[packageName] = it }
            }
        }
    }

    /** Bumped (under the loadedPacks lock) whenever packs are forgotten or trimmed. */
    private var packEpoch = 0

    /** Loads [packageName]'s pack (null = none, the apps' own images). */
    suspend fun usePack(packageName: String?) {
        selected = packageName
        if (packageName != pack?.packageName) {
            // Not while forgetPack runs: the icons from before an update would replace the new ones.
            forgetting.withLock {
                val loaded = packageName?.let { withContext(Dispatchers.IO) { loadedPack(it) } }
                // The user may have picked another pack meanwhile.
                if (selected == packageName) pack = loaded
            }
        }
        packReady.value = true
    }

    /**
     * False until the saved pack is applied (cold start): tiles wait instead of loading and caching
     * the apps' own images first, then swapping them all.
     */
    private val packReady = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun useOverrides(map: Map<String, String>) { if (map != overrides) overrides = map }

    /** What draws this app: its own choice, else the global pack; null = the app's own images. */
    private fun packDrawable(app: InstalledApp, component: ComponentName, src: Source): Pair<Drawable, IconPacks.Loaded?>? {
        val pack = src.pack
        val choice = src.choice?.let(IconChoice::parse)
        if (choice?.image == true) {
            val bitmap = android.graphics.BitmapFactory.decodeFile(customIconFile(appContext, app.packageName).path) ?: return null
            return android.graphics.drawable.BitmapDrawable(appContext.resources, bitmap) to null
        }
        val p = when {
            choice == null -> pack
            choice.original -> null
            else -> loadedPack(choice.pack)
        } ?: return null
        val d = (if (choice == null) p.drawable(component, app.label) else p.drawable(choice.name)) ?: return null
        return d to p
    }

    private val linePacks = HashMap<String, Boolean>()

    /**
     * Whether a pack draws loose shapes (Arcticons, Appstract) rather than plates (Delta, Ameixa),
     * from a sample of its icons: in such a pack no icon is blown up, even a solid-looking logo.
     */
    private fun isLinePack(p: IconPacks.Loaded): Boolean {
        synchronized(linePacks) { linePacks[p.packageName]?.let { return it } }
        // Sampled outside the lock: a broadcast may need it meanwhile.
        val line = run {
            val all = p.all
            val sample = if (all.size <= 48) all else List(48) { all[it * all.size / 48] }
            val drawn = sample.mapNotNull { runCatching { p.drawable(it) }.getOrNull() }
            val plates = drawn.count { solidShape(it) != null }
            android.util.Log.i("IconPacks", "${p.packageName}: $plates/${drawn.size} plates")
            drawn.isNotEmpty() && plates < drawn.size / 4
        }
        return synchronized(linePacks) { linePacks.getOrPut(p.packageName) { line } }
    }

    /** A picked image ([p] null) is a plate when it is opaque, like a pack icon. */
    private fun shapeOf(d: Drawable, p: IconPacks.Loaded?): Shape? = if (p != null && isLinePack(p)) null else solidShape(d)

    /** Banner bitmap width for the grid's column count (App size); tiles reload when it changes. */
    var bannerW by androidx.compose.runtime.mutableIntStateOf(bannerWidth(context, 8))
        private set

    fun useBannerColumns(columns: Int) {
        val w = bannerWidth(appContext, columns)
        if (w != bannerW) bannerW = w
    }

    // Same geometry as the home grid: 48 dp side margins, 12 dp gaps; ×1.2 focus zoom.
    private fun bannerWidth(context: Context, columns: Int): Int {
        val dm = context.resources.displayMetrics
        val widthDp = dm.widthPixels / dm.density
        val tileDp = (widthDp - 2 * 48 - (columns - 1) * 12) / columns
        return (tileDp * dm.density * 1.2f).toInt().coerceIn(120, 400)
    }

    private val cache = object : LruCache<String, AppImage>(if (lowRam) 8 shl 20 else 16 shl 20) {
        override fun sizeOf(key: String, value: AppImage): Int =
            value.bitmap.width * value.bitmap.height * 4
    }

    /**
     * What draws an app, read once per load: the key and the image come from the same pack even
     * if the user switches packs while it renders.
     */
    private class Source(val pack: IconPacks.Loaded?, val choice: String?, val key: String)

    private fun source(app: InstalledApp): Source {
        val p = pack; val choice = overrides[app.packageName]
        return Source(p, choice, "${app.key}@${app.lastUpdateTime}#${p?.packageName}#$choice#$generation")
    }

    fun cached(app: InstalledApp): AppImage? = if (!packReady.value) null else cache.get(source(app).key + "@" + bannerW)

    suspend fun load(app: InstalledApp): AppImage? {
        packReady.first { it }
        val src = source(app)
        val bw = bannerW; val bh = bw * 9 / 16
        val cacheKey = src.key + "@" + bw
        cache.get(cacheKey)?.let { return it }
        if (app.isInput) return inputImage(app.label, bw, bh, round = false, square = false).also { cache.put(cacheKey, it) }
        return withContext(Dispatchers.IO) {
            val component = ComponentName(app.packageName, app.activityName)
            packImage(app, component, src, bw, bh)?.let { cache.put(cacheKey, it); return@withContext it }
            val banner = runCatching { pm.getActivityBanner(component) ?: pm.getApplicationBanner(app.packageName) }
                .getOrNull()
            val image = if (banner != null) {
                banner.render(bw, bh, isBanner = true)
            } else {
                runCatching { pm.getActivityIcon(component) }.getOrNull()
                    ?.render(ICON_SIZE, ICON_SIZE, isBanner = false)
            }
            image?.also { cache.put(cacheKey, it) }
        }
    }

    fun cachedRound(app: InstalledApp, sizePx: Int, square: Boolean = false): AppImage? =
        if (!packReady.value) null else cache.get(source(app).key + (if (square) SQUARE else ROUND) + sizePx)

    /** The tile's outline: a circle, or (Square style) a rounded square like a phone icon. */
    private fun Canvas.clipTile(s: Float, square: Boolean) = clipPath(Path().apply {
        if (square) addRoundRect(0f, 0f, s, s, s * 0.22f, s * 0.22f, Path.Direction.CW)
        else addCircle(s / 2, s / 2, s / 2, Path.Direction.CW)
    })

    /**
     * The app's icon as a circle, [sizePx] wide, baked into one bitmap (no clipping when drawn):
     * adaptive icons fill the circle with their own layers; legacy icons sit at 70% on a disc of
     * their edge color; icons too small to look sharp (< 96 px) fall back to the banner's center.
     */
    suspend fun loadRound(app: InstalledApp, sizePx: Int, square: Boolean = false): AppImage? {
        packReady.first { it }
        val src = source(app)
        val key = src.key + (if (square) SQUARE else ROUND) + sizePx
        cache.get(key)?.let { return it }
        if (app.isInput) return inputImage(app.label, sizePx, sizePx, round = true, square = square).also { cache.put(key, it) }
        return withContext(Dispatchers.IO) {
            val component = ComponentName(app.packageName, app.activityName)
            packDrawable(app, component, src)?.let { (d, p) ->
                val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val s = sizePx.toFloat()
                canvas.clipTile(s, square)
                val wide = d.intrinsicWidth > 0 && d.intrinsicHeight > 0 && d.intrinsicWidth.toDouble() / d.intrinsicHeight >= 1.4
                if (p == null || wide) {
                    // A picked picture or a pack's 16:9 banner: center-cropped to fill the tile, never squashed.
                    val iw = d.intrinsicWidth.coerceAtLeast(1).toDouble()
                    val ih = d.intrinsicHeight.coerceAtLeast(1).toDouble()
                    val k = sizePx / (if (iw < ih) iw else ih)
                    val w = (iw * k).toInt(); val h = (ih * k).toInt()
                    d.setBounds((sizePx - w) / 2, (sizePx - h) / 2, (sizePx - w) / 2 + w, (sizePx - h) / 2 + h)
                    d.draw(canvas)
                    out.prepareToDraw()
                    return@withContext AppImage(out.asImageBitmap(), isBanner = true).also { cache.put(key, it) }
                }
                // A solid shape (square, squircle, circle) is scaled until it fills the circle;
                // line packs (Arcticons) sit on a dark disc.
                val shape = shapeOf(d, p)
                if (shape != null) {
                    // The icon drawn this big puts its shape's box exactly on the circle's box.
                    // Double math on purpose: Android 9's ART (TCL) corrupted the float version.
                    val size = sizePx.toDouble()
                    val sw = (shape.right - shape.left).toDouble()
                    val sh = (shape.bottom - shape.top).toDouble()
                    val wf = size / (if (sw > sh) sw else sh)
                    val w = wf.toInt()
                    val left = ((size - sw * wf) / 2 - shape.left * wf).toInt()
                    val top = ((size - sh * wf) / 2 - shape.top * wf).toInt()
                    canvas.drawColor(shape.color)
                    d.setBounds(left, top, left + w, top + w)
                } else {
                    canvas.drawColor(PACK_BACKDROP)
                    val inset = (sizePx * 0.2f).toInt()
                    d.setBounds(inset, inset, sizePx - inset, sizePx - inset)
                }
                d.draw(canvas)
                out.prepareToDraw()
                return@withContext AppImage(out.asImageBitmap(), isBanner = true).also { cache.put(key, it) }
            }
            val icon = runCatching { pm.getActivityIcon(component) }.getOrNull()
            val banner by lazy { runCatching { pm.getActivityBanner(component) ?: pm.getApplicationBanner(app.packageName) }.getOrNull() }
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val s = sizePx.toFloat()
            canvas.clipTile(s, square)
            when {
                icon != null && Build.VERSION.SDK_INT >= 26 && icon is AdaptiveIconDrawable -> {
                    // Layers are 108 dp with the visible 72 dp in the middle: extend them by 1/4 per side.
                    val e = sizePx / 4
                    listOfNotNull(icon.background, icon.foreground).forEach {
                        it.setBounds(-e, -e, sizePx + e, sizePx + e); it.draw(canvas)
                    }
                }
                icon != null && (icon.intrinsicWidth >= MIN_SHARP_ICON || banner == null) -> {
                    canvas.drawColor(edgeColor(icon))
                    val inset = (sizePx * 0.15f).toInt()
                    icon.setBounds(inset, inset, sizePx - inset, sizePx - inset); icon.draw(canvas)
                }
                banner != null -> {
                    // Center square of the 16:9 banner, scaled to the circle.
                    val h = sizePx; val w = sizePx * 16 / 9
                    banner!!.setBounds(-(w - sizePx) / 2, 0, -(w - sizePx) / 2 + w, h); banner!!.draw(canvas)
                }
                else -> return@withContext null
            }
            out.prepareToDraw()
            AppImage(out.asImageBitmap(), isBanner = true).also { cache.put(key, it) }
        }
    }

    /**
     * The pack's image as a 16:9 tile: a wide image is used as the banner; a square icon sits
     * centered on its own edge color (or a dark backdrop when the pack draws only lines).
     */
    private fun packImage(app: InstalledApp, component: ComponentName, src: Source, bannerW: Int, bannerH: Int): AppImage? {
        val (d, p) = packDrawable(app, component, src) ?: return null
        val w = d.intrinsicWidth; val h = d.intrinsicHeight
        if (w > 0 && h > 0 && w.toFloat() / h >= 1.4f) return d.render(bannerW, bannerH, isBanner = true)
        if (p == null) {
            // A picked picture: center-cropped to fill the card, like the Round and Square tiles.
            val out = Bitmap.createBitmap(bannerW, bannerH, Bitmap.Config.ARGB_8888)
            val iw = w.coerceAtLeast(1).toDouble(); val ih = h.coerceAtLeast(1).toDouble()
            val k = maxOf(bannerW / iw, bannerH / ih)
            val dw = (iw * k).toInt(); val dh = (ih * k).toInt()
            d.setBounds((bannerW - dw) / 2, (bannerH - dh) / 2, (bannerW - dw) / 2 + dw, (bannerH - dh) / 2 + dh)
            d.draw(Canvas(out))
            out.prepareToDraw()
            return AppImage(out.asImageBitmap(), isBanner = true)
        }
        val out = Bitmap.createBitmap(bannerW, bannerH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val shape = shapeOf(d, p)
        if (shape != null) {
            // The plate fills the card's height and melts into a card of its own color: the logo shows big.
            canvas.drawColor(shape.color)
            // Double math: see loadRound (Android 9 ART float bug).
            // Only the plate's inner 80% is shown and its edges are cut away: rounded corners and
            // shadows would otherwise draw thin lines across the flat card.
            val sz = bannerH.toDouble() / ((shape.bottom - shape.top) * 0.8)
            val size = sz.toInt()
            val left = (bannerW / 2.0 - (shape.left + shape.right) / 2.0 * sz).toInt()
            val top = (bannerH / 2.0 - (shape.top + shape.bottom) / 2.0 * sz).toInt()
            val inner = (shape.right - shape.left) * 0.1 * sz
            canvas.clipRect((left + shape.left * sz + inner).toFloat(), 0f, (left + shape.right * sz - inner).toFloat(), bannerH.toFloat())
            d.setBounds(left, top, left + size, top + size)
        } else {
            canvas.drawColor(PACK_BACKDROP)
            val size = (bannerH * 0.72f).toInt()
            val left = (bannerW - size) / 2; val top = (bannerH - size) / 2
            d.setBounds(left, top, left + size, top + size)
        }
        d.draw(canvas)
        out.prepareToDraw()
        return AppImage(out.asImageBitmap(), isBanner = true)
    }

    /** Where an icon's solid shape sits (fractions of the icon) and the color just inside its edge. */
    private class Shape(val left: Float, val top: Float, val right: Float, val bottom: Float, val color: Int) {
    }

    /**
     * The icon's opaque shape when it is a solid plate (most of its bounding box opaque), or null
     * for line or cut-out icons. Read from a 64 px render.
     */
    private fun solidShape(d: Drawable): Shape? {
        val n = 64
        val b = d.toBitmap(n, n, Bitmap.Config.ARGB_8888)
        var l = n; var t = n; var r = -1; var bo = -1
        for (y in 0 until n) for (x in 0 until n) if (android.graphics.Color.alpha(b.getPixel(x, y)) > 200) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bo) bo = y
        }
        if (r < 0 || r - l < n / 2 || bo - t < n / 2) return null
        var opaque = 0
        for (y in t..bo) for (x in l..r) if (android.graphics.Color.alpha(b.getPixel(x, y)) > 200) opaque++
        // A circle fills ~79% of its box, a squircle ~90%: below that it is a drawing, not a plate.
        if (opaque < (r - l + 1) * (bo - t + 1) * 0.74f) return null
        // Color: the plate's dominant color (the area it covers most), not an average: a wide
        // white logo would otherwise lighten the card around it. Inset 6% skips the soft edge.
        val ix = ((r - l) * 0.06f).toInt().coerceAtLeast(1); val iy = ((bo - t) * 0.06f).toInt().coerceAtLeast(1)
        val counts = HashMap<Int, IntArray>()
        for (y in t + iy..bo - iy) for (x in l + ix..r - ix) {
            val px = b.getPixel(x, y)
            if (android.graphics.Color.alpha(px) <= 200) continue
            val rr = android.graphics.Color.red(px); val gg = android.graphics.Color.green(px); val bb = android.graphics.Color.blue(px)
            val e = counts.getOrPut((rr shr 4 shl 8) or (gg shr 4 shl 4) or (bb shr 4)) { IntArray(4) }
            e[0]++; e[1] += rr; e[2] += gg; e[3] += bb
        }
        val dominant = counts.values.maxByOrNull { it[0] }
        val color = if (dominant == null) PACK_BACKDROP else android.graphics.Color.rgb(dominant[1] / dominant[0], dominant[2] / dominant[0], dominant[3] / dominant[0])
        // A plate whose inner edge is not one color (a folder tab, a long shadow reaching the edge)
        // cannot be enlarged into a flat card without showing seams: treat it like a drawing.
        // Transparent pixels (a circle's corners) are skipped.
        var edge = 0; var same = 0
        fun near(px: Int) = kotlin.math.abs(android.graphics.Color.red(px) - android.graphics.Color.red(color)) +
            kotlin.math.abs(android.graphics.Color.green(px) - android.graphics.Color.green(color)) +
            kotlin.math.abs(android.graphics.Color.blue(px) - android.graphics.Color.blue(color)) < 60
        for (x in l + ix..r - ix) for (y in intArrayOf(t + iy, bo - iy)) { val px = b.getPixel(x, y); if (android.graphics.Color.alpha(px) > 200) { edge++; if (near(px)) same++ } }
        for (y in t + iy..bo - iy) for (x in intArrayOf(l + ix, r - ix)) { val px = b.getPixel(x, y); if (android.graphics.Color.alpha(px) > 200) { edge++; if (near(px)) same++ } }
        if (edge == 0 || same < edge * 0.85f) return null
        return Shape(l / n.toFloat(), t / n.toFloat(), (r + 1) / n.toFloat(), (bo + 1) / n.toFloat(), color)
    }

    /** Color around the icon's edge (its own background), or white when the edge is transparent. */
    private fun edgeColor(icon: Drawable): Int {
        val b = icon.toBitmap(24, 24, Bitmap.Config.ARGB_8888)
        var r = 0L; var g = 0L; var bl = 0L; var n = 0
        for (i in 0 until 24) for (p in intArrayOf(b.getPixel(i, 0), b.getPixel(i, 23), b.getPixel(0, i), b.getPixel(23, i))) {
            if (android.graphics.Color.alpha(p) > 200) { r += android.graphics.Color.red(p); g += android.graphics.Color.green(p); bl += android.graphics.Color.blue(p); n++ }
        }
        return if (n < 24) android.graphics.Color.WHITE else android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }

    // The generation keeps an image drawn from a pack's old version out of the fresh entries.

    /**
     * An input tile: the inputs icon on the dark pack backdrop; banners also write the input's name
     * (HDMI 1, Game console…) under it, since every input shares the same icon.
     */
    private fun inputImage(label: String, w: Int, h: Int, round: Boolean, square: Boolean): AppImage {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (round) canvas.clipTile(w.toFloat(), square)
        canvas.drawColor(PACK_BACKDROP)
        val icon = androidx.core.content.ContextCompat.getDrawable(appContext, app.fugueti.launcher.tv.R.drawable.ic_inputs)?.mutate()
        icon?.setTint(android.graphics.Color.WHITE)
        if (round) {
            val inset = w / 4
            icon?.setBounds(inset, inset, w - inset, h - inset)
            icon?.draw(canvas)
        } else {
            val s = h * 2 / 5
            val top = h / 7
            icon?.setBounds((w - s) / 2, top, (w + s) / 2, top + s)
            icon?.draw(canvas)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = h * 0.17f
                textAlign = android.graphics.Paint.Align.CENTER
            }
            val text = android.text.TextUtils.ellipsize(label, android.text.TextPaint(paint), w * 0.9f, android.text.TextUtils.TruncateAt.END).toString()
            canvas.drawText(text, w / 2f, h * 0.84f, paint)
        }
        out.prepareToDraw()
        return AppImage(out.asImageBitmap(), isBanner = true)
    }

    private fun Drawable.render(w: Int, h: Int, isBanner: Boolean): AppImage {
        val bitmap = toBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.prepareToDraw()
        return AppImage(bitmap.asImageBitmap(), isBanner)
    }

    private companion object {
        const val ICON_SIZE = 144
        const val ROUND = "@round"
        const val SQUARE = "@square"
        const val MIN_SHARP_ICON = 96
        const val PACK_BACKDROP = 0xFF22252E.toInt()
    }
}

/** Where a picked icon image is kept (inside the app: the original file may go away). */
fun customIconFile(context: android.content.Context, packageName: String) =
    java.io.File(java.io.File(context.filesDir, "customIcons"), "$packageName.png")

/** A per-app icon: "pack/drawable", or [ORIGINAL] to keep the app's own image under a global pack. */
data class IconChoice(val pack: String, val name: String) {
    val original get() = pack == ORIGINAL
    /** A picture the user chose (files/customIcons/<package>.png); [name] is its version. */
    val image get() = pack == IMAGE
    fun encode() = when { original -> ORIGINAL; image -> "$IMAGE:$name"; else -> "$pack/$name" }

    companion object {
        const val ORIGINAL = "-"
        const val IMAGE = "@image"
        val Original = IconChoice(ORIGINAL, "")
        /** A new version each pick, so the tiles reload even when the app already had an image. */
        fun image() = IconChoice(IMAGE, System.currentTimeMillis().toString())
        fun parse(s: String): IconChoice? = when {
            s == ORIGINAL -> Original
            s.startsWith("$IMAGE:") -> IconChoice(IMAGE, s.substringAfter(':'))
            '/' in s -> IconChoice(s.substringBefore('/'), s.substringAfter('/'))
            else -> null
        }
    }
}
