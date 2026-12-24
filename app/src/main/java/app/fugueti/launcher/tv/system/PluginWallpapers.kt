package app.fugueti.launcher.tv.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import app.fugueti.launcher.tv.data.maxDecodePixels
import app.fugueti.launcher.tv.data.widthSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableStateFlow
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.io.InputStream

/**
 * Client for Projectivy-compatible wallpaper provider plugins (e.g. Sofadrop), using the public
 * plugin API (github.com/spocky/projectivy-plugin-wallpaper-provider, Apache 2.0).
 *
 * Talks to the service with raw Binder transactions that mirror the AIDL-generated proxy, so no
 * AIDL/parcelize build setup is needed.
 */
object PluginWallpapers {
    private const val TAG = "PluginWallpapers"
    const val ACTION = "tv.projectivy.plugin.WALLPAPER_PROVIDER"
    private const val DESCRIPTOR = "tv.projectivy.plugin.wallpaperprovider.api.IWallpaperProviderService"
    private const val TX_GET_WALLPAPERS = IBinder.FIRST_CALL_TRANSACTION

    private const val CALL_MS = 30_000L
    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** The last call made to each plugin. */
    private val lastCall = ConcurrentHashMap<ComponentName, Job>()

    /** Event types from the API's WallpaperUpdateEventType. */
    const val EVENT_TIME_ELAPSED = 1

    /** Wallpaper types from the API's WallpaperType: only still images and colors are drawn here. */
    private const val TYPE_IMAGE = 0
    private const val TYPE_COLOR = 5

    /** The plugin wallpaper on screen (null when none, or it has no action): drives the top bar's ▶. */
    val current = MutableStateFlow<Item?>(null)

    /**
     * False until the plugin's first image is on screen (or it gave none): until then the top bar
     * keeps the ▶'s place, so it does not appear later and push the other pills aside.
     */
    val settled = MutableStateFlow(false)

    /** Opens [item]'s actionUri (an http(s)/app link or an intent: URI). */
    fun open(context: Context, item: Item): Boolean {
        val uri = item.actionUri ?: return false
        return runCatching {
            val intent = if (uri.startsWith("intent:")) Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply { selector = null }
            else Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            // A plugin's link never opens Fugueti's own (non-exported) screens.
            if (intent.`package` == context.packageName || intent.component?.packageName == context.packageName) return false
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.onFailure { Log.w(TAG, "open $uri failed", it) }.getOrDefault(false)
    }

    /**
     * Set when the user opens a plugin app from the home screen (likely to change its settings):
     * its list is asked again on return. Sofadrop's own "list changed" broadcast only reaches Projectivy.
     */
    val stale = MutableStateFlow(false)

    /** Package of the plugin drawing the home background now (null: none); compared on every app launch. */
    @Volatile var activePackage: String? = null

    /** Cheap (no package manager query): runs on every app launch from the home screen. */
    fun onAppLaunched(packageName: String) {
        if (packageName == activePackage) stale.value = true
    }

    data class Provider(val component: ComponentName, val label: String)

    data class Item(val uri: String, val type: Int, val title: String?, val actionUri: String?)

    suspend fun providers(context: Context): List<Provider> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        pm.queryIntentServices(Intent(ACTION), 0).map {
            val si = it.serviceInfo
            Provider(ComponentName(si.packageName, si.name), si.loadLabel(pm).toString())
        }.sortedBy { it.label.lowercase() }
    }

    /** The chosen plugin if still installed; with none chosen yet (older setting), the first one. */
    suspend fun find(context: Context, flat: String?): Provider? {
        val all = providers(context)
        return if (flat == null) all.firstOrNull() else all.firstOrNull { it.component.flattenToString() == flat }
    }

    /** Binds, asks for the current wallpapers (TimeElapsed event) and unbinds. */
    suspend fun fetch(context: Context, provider: ComponentName): List<Item> =
        withService(context, provider) { getWallpapers(it) }.orEmpty()

    /**
     * Runs [block] while bound to the plugin's service. Some TVs (TCL) kill background apps right
     * after they start, so the plugin's content provider would be gone before its image is read; a
     * binding from the app on screen keeps the plugin's process alive for the call.
     *
     * A call into another app cannot be interrupted: past [CALL_MS] it is left behind on its own
     * thread, and that plugin is not called again until it ends (unbinding usually ends it).
     */
    private suspend fun <T> withService(context: Context, provider: ComponentName, block: suspend (IBinder) -> T): T? {
        val app = context.applicationContext
        var connection: ServiceConnection? = null
        // Binding is inside the try: leaving while the plugin starts must unbind it too.
        return try {
            val binder = withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine<IBinder?> { cont ->
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName, service: IBinder) {
                            if (cont.isActive) cont.resume(service)
                        }
                        override fun onServiceDisconnected(name: ComponentName) {}
                        override fun onNullBinding(name: ComponentName) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    connection = conn
                    val ok = runCatching {
                        app.bindService(Intent(ACTION).setComponent(provider), conn, Context.BIND_AUTO_CREATE)
                    }.getOrDefault(false)
                    if (!ok && cont.isActive) cont.resume(null)
                }
            }
            if (binder == null) return null
            // Usually only the call of a screen that was just recreated: it ends in a moment.
            withTimeoutOrNull(CALL_MS) { lastCall[provider]?.join() }
            if (lastCall[provider]?.isActive == true) {
                Log.w(TAG, "${provider.packageName} has not answered the last call yet")
                return null
            }
            val call = calls.async { runCatching { block(binder) } }
            lastCall[provider] = call
            val result = withTimeoutOrNull(CALL_MS) { call.await() }
            if (result == null) Log.w(TAG, "${provider.packageName} did not answer")
            result?.getOrThrow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "plugin call failed", e)
            null
        } finally {
            connection?.let { runCatching { app.unbindService(it) } }
        }
    }

    private fun getWallpapers(binder: IBinder): List<Item> {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeInt(1) // non-null `in Event`
            data.writeInt(EVENT_TIME_ELAPSED) // Event.TimeElapsed: its type, no other fields
            binder.transact(TX_GET_WALLPAPERS, data, reply, 0)
            reply.readException()
            val count = reply.readInt()
            if (count < 0) return emptyList()
            return (0 until count).mapNotNull {
                if (reply.readInt() == 0) return@mapNotNull null
                // Wallpaper(uri, type, displayMode, title, source, author, actionUri), @Parcelize order.
                val uri = reply.readString() ?: return@mapNotNull null
                val type = reply.readInt()
                reply.readInt() // displayMode
                val title = reply.readString()
                reply.readString() // source
                reply.readString() // author
                val action = reply.readString()
                Item(uri, type, title, action)
            }
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    /** Types drawn here; the rest (drawables, animations, Lottie, video) are skipped. */
    fun isSupported(item: Item) = item.type == TYPE_IMAGE || item.type == TYPE_COLOR

    /**
     * Decodes [item]: an image (content/file/resource or http(s) URI) at about [targetWidth], or a
     * color. Images served by the plugin itself are read while bound to it (see [withService]).
     */
    suspend fun decode(context: Context, provider: ComponentName, item: Item, targetWidth: Int): Bitmap? {
        val fromPlugin = item.type == TYPE_IMAGE && Uri.parse(item.uri).scheme.let { it == "content" || it == "android.resource" }
        return if (fromPlugin) withService(context, provider) { decode(context, item, targetWidth) }
        else decode(context, item, targetWidth)
    }

    private suspend fun decode(context: Context, item: Item, targetWidth: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            when (item.type) {
                TYPE_COLOR -> Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.parseColor(item.uri)) }
                TYPE_IMAGE -> {
                    val uri = Uri.parse(item.uri)
                    val open: () -> InputStream? = if (uri.scheme == "http" || uri.scheme == "https") {
                        { URL(item.uri).openConnection().apply { connectTimeout = 10_000; readTimeout = 15_000 }.getInputStream() }
                    } else {
                        { context.contentResolver.openInputStream(uri) }
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val lowRam = (context.applicationContext as app.fugueti.launcher.tv.FuguetiApp).lowRam
                    val sample = widthSample(bounds.outWidth, bounds.outHeight, targetWidth, maxDecodePixels(lowRam))
                    open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                        ?.let { fitWidth(it, targetWidth) }
                }
                else -> null
            }
        }.onFailure { Log.w(TAG, "decode ${item.uri} failed", it) }.getOrNull()
    }

    /** Scales down to [targetWidth] (never up): a 1080p wallpaper takes 3.7 MB on a 720p TV instead of 8 MB. */
    private fun fitWidth(bitmap: Bitmap, targetWidth: Int): Bitmap {
        if (bitmap.width <= targetWidth) return bitmap
        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, (bitmap.height.toLong() * targetWidth / bitmap.width).toInt(), true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
