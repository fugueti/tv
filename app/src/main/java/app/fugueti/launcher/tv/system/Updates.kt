package app.fugueti.launcher.tv.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicBoolean

/** Release versions `X.Y.Z`, as in the `vX.Y.Z` tags. */
object AppVersion {
    fun parse(version: String): List<Int>? {
        val parts = version.trim().removePrefix("v").split('.')
        if (parts.size != 3) return null
        return parts.map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
    }

    /** Whether [latest] is newer than [current]; false when either does not parse. */
    fun isNewer(latest: String, current: String): Boolean {
        val l = parse(latest) ?: return false
        val c = parse(current) ?: return false
        for (i in l.indices) if (l[i] != c[i]) return l[i] > c[i]
        return false
    }
}

/** The latest GitHub release when it is newer than the installed version. */
data class FoundUpdate(val version: String, val url: String, val sha256: String, val profile: UpdateProfile? = null)

/** The release's compilation profile (.dm) for this Android version: see [Updates.install]. */
data class UpdateProfile(val url: String, val sha256: String)

/** What About shows below the version (same steps as Fugueti Launcher). */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: FoundUpdate) : UpdateState
    data class Downloading(val update: FoundUpdate, val progress: Float) : UpdateState
    data class Downloaded(val update: FoundUpdate, val file: File, val profile: File? = null) : UpdateState
    data object Failed : UpdateState
}

/**
 * Updates from the GitHub release marked "Latest" of fugueti/tv. Every day around [CHECK_TIME] an
 * alarm checks for a newer release; when there is one the Fugueti icon on the home screen shows a
 * "1" badge, and Fugueti → About downloads it and hands it to the system installer.
 */
object Updates {
    private const val TAG = "FuguetiUpdates"
    private const val LATEST_URL = "https://api.github.com/repos/fugueti/tv/releases/latest"
    private const val SITE_LATEST_URL = "https://github.com/fugueti/tv/releases/latest"
    private const val SITE_DOWNLOAD_URL = "https://github.com/fugueti/tv/releases/download"

    private val SHA256 = Regex("[0-9a-fA-F]{64}")

    private val CHECK_TIME: LocalTime = LocalTime.of(10, 0)
    private val CHECK_WINDOW: Duration = Duration.ofMinutes(30)
    private val CHECK_INTERVAL: Duration = Duration.ofDays(1)
    /** After a check that failed (GitHub blocked or no network): not every minute, waking the process. */
    private val RETRY_INTERVAL: Duration = Duration.ofHours(1)
    /** Android gives a background broadcast 60 s; the network timeouts of one check can add up to more. */
    private const val BROADCAST_MS = 45_000L

    private const val PREFS = "fugueti_updates"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_LAST_FAILURE = "last_failure"
    private const val KEY_VERSION = "version"
    private const val KEY_URL = "url"
    private const val KEY_SHA = "sha256"
    private const val KEY_PROFILE_URL = "profile_url"
    private const val KEY_PROFILE_SHA = "profile_sha256"

    const val ACTION_CHECK = "app.fugueti.launcher.tv.update.CHECK"
    const val ACTION_INSTALL_STATUS = "app.fugueti.launcher.tv.update.INSTALL_STATUS"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** The update the daily check found (badge on the Fugueti icon); null when up to date. */
    private val _available = MutableStateFlow<FoundUpdate?>(null)
    val available: StateFlow<FoundUpdate?> = _available.asStateFlow()

    private var initialized = false

    /** Loads the last result and sets the alarm. Call from the activity; safe to call often. */
    fun init(context: Context) {
        val app = context.applicationContext
        if (!initialized) {
            initialized = true
            _available.value = stored(app)
            _available.value?.let { if (_state.value == UpdateState.Idle) _state.value = UpdateState.Available(it) }
        }
        schedule(app)
    }

    fun currentVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    /** Sets the alarm for the next check. A check missed by more than a day runs within minutes. */
    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = nextCheck(ZonedDateTime.now(), prefs(context).getLong(KEY_LAST_CHECK, 0L), prefs(context).getLong(KEY_LAST_FAILURE, 0L))
        alarmManager.setWindow(AlarmManager.RTC, triggerAt.toInstant().toEpochMilli(), CHECK_WINDOW.toMillis(), checkIntent(context))
        Log.d(TAG, "Next update check at $triggerAt")
    }

    /** When to check next, given the last check that worked and the last that failed (epoch ms, 0: never). */
    internal fun nextCheck(now: ZonedDateTime, lastCheck: Long, lastFailure: Long): ZonedDateTime {
        val nowMs = now.toInstant().toEpochMilli()
        if (nowMs - lastCheck > CHECK_INTERVAL.toMillis()) {
            // A failure "in the future" is from before the TV's clock was set.
            val sinceFailure = (nowMs - lastFailure).takeIf { it >= 0 } ?: Long.MAX_VALUE
            val wait = (RETRY_INTERVAL.toMillis() - sinceFailure).coerceAtLeast(0)
            return now.plus(Duration.ofMillis(wait)).plusMinutes(1)
        }
        val today = now.with(CHECK_TIME).withSecond(0).withNano(0)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    private fun checkIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, UpdateCheckReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Background check (alarm), then the next alarm. */
    fun runScheduledCheck(context: Context, onDone: () -> Unit) {
        val app = context.applicationContext
        val check = scope.launch {
            try {
                check(app, showProgress = false)
            } finally {
                schedule(app)
            }
        }
        // The broadcast ends in time even when the check is still waiting for the network.
        scope.launch {
            if (withTimeoutOrNull(BROADCAST_MS) { check.join() } == null) {
                // Android may close Fugueti once the broadcast ends, and the check with it: the next
                // one is set now, as after a failure.
                prefs(app).edit().putLong(KEY_LAST_FAILURE, System.currentTimeMillis()).commit()
                schedule(app)
            }
            onDone()
        }
    }

    /** Check started by opening About: shows "Checking…" unless a download is under way. */
    fun checkNow(context: Context) {
        val app = context.applicationContext
        when (_state.value) {
            is UpdateState.Downloading, is UpdateState.Downloaded, UpdateState.Checking -> return
            else -> scope.launch { check(app, showProgress = true) }
        }
    }

    private suspend fun check(context: Context, showProgress: Boolean) = mutex.withLock {
        if (showProgress) _state.value = UpdateState.Checking
        try {
            val update = fetchLatest(context, currentVersion(context))
            prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).remove(KEY_LAST_FAILURE).apply()
            store(context, update)
            _available.value = update
            val busy = _state.value is UpdateState.Downloading || _state.value is UpdateState.Downloaded
            if (!busy) _state.value = update?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
        } catch (e: Exception) {
            Log.w(TAG, "Update check failed", e)
            prefs(context).edit().putLong(KEY_LAST_FAILURE, System.currentTimeMillis()).apply()
            if (showProgress) _state.value = _available.value?.let { UpdateState.Available(it) } ?: UpdateState.Failed
        }
    }

    /**
     * The API first (it also says whether the release is a pre-release). Unauthenticated it allows
     * 60 calls an hour per IP, shared by every device at home or behind a carrier's NAT; when it
     * refuses (403/429) or fails, [fetchLatestFromSite] reads the same release from github.com.
     */
    private fun fetchLatest(context: Context, current: String): FoundUpdate? {
        if (!forceSiteFallback(context)) {
            try {
                return fetchLatestFromApi(current)
            } catch (e: Exception) {
                Log.w(TAG, "Release API failed, trying github.com: $e")
            }
        }
        return fetchLatestFromSite(current)
    }

    private fun fetchLatestFromApi(current: String): FoundUpdate? {
        val connection = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val body = try {
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        return parseRelease(body, current)
    }

    /**
     * Without the API: /releases/latest redirects to the tag of the release marked "Latest" (never a
     * pre-release), and the APK and its SHA256SUMS.txt are release assets under that tag.
     */
    private fun fetchLatestFromSite(current: String): FoundUpdate? {
        val connection = (URL(SITE_LATEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = false
        }
        val location = try {
            if (connection.responseCode !in 300..399) error("HTTP ${connection.responseCode}")
            connection.getHeaderField("Location") ?: error("no redirect")
        } finally {
            connection.disconnect()
        }
        val tag = tagFromLocation(location) ?: error("no tag in $location")
        if (!AppVersion.isNewer(tag, current)) return null
        val version = tag.removePrefix("v")
        val apk = apkName(version)
        // Without the API's digest the checksum file is required: no unverified APK is installed.
        val sums = readText("$SITE_DOWNLOAD_URL/$tag/SHA256SUMS.txt")
        val sha = shaFromSums(sums, apk) ?: error("$apk not in SHA256SUMS.txt")
        // Releases up to 1.0.8 have no profile.
        val profile = profileName(version)?.let { name -> shaFromSums(sums, name)?.let { UpdateProfile("$SITE_DOWNLOAD_URL/$tag/$name", it) } }
        return FoundUpdate(version, "$SITE_DOWNLOAD_URL/$tag/$apk", sha, profile)
    }

    private fun readText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
        }
        return try {
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** "…/releases/tag/v0.0.7" → "v0.0.7"; null for anything that is not a vX.Y.Z tag. */
    fun tagFromLocation(location: String): String? =
        location.substringAfterLast("/releases/tag/", "").takeIf { AppVersion.parse(it) != null && it.startsWith("v") }

    /** The hash of [file] in a `sha256sum` listing ("<hash>  <name>" or "<hash> *<name>"). */
    fun shaFromSums(sums: String, file: String): String? = sums.lineSequence()
        .map { it.trim().split(Regex("\\s+"), limit = 2) }
        .firstOrNull { it.size == 2 && it[1].removePrefix("*") == file && SHA256.matches(it[0]) }
        ?.get(0)?.lowercase()

    /** Debug builds only: `setprop debug.fugueti.update.site 1` skips the API to test the fallback. */
    private fun forceSiteFallback(context: Context): Boolean {
        if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return false
        return runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "debug.fugueti.update.site") == "1"
        }.getOrDefault(false)
    }

    /** The only file of a release the updater takes, as named by the build. */
    private fun apkName(version: String) = "FuguetiTV-$version.release.apk"

    /**
     * The profile of a release for Android [sdk], as named by the release workflow: its format changed
     * in Android 12, and before Android 9 the installer takes none.
     */
    internal fun profileName(version: String, sdk: Int = Build.VERSION.SDK_INT): String? = when {
        sdk >= 31 -> "FuguetiTV-$version.release.sdk31.dm"
        sdk >= 28 -> "FuguetiTV-$version.release.sdk28.dm"
        else -> null
    }

    /** A file of a release; [digest] is GitHub's "sha256:<hash>". */
    data class Asset(val name: String, val url: String, val digest: String)

    private fun parseRelease(json: String, current: String): FoundUpdate? {
        val release = JSONObject(json)
        if (release.optBoolean("prerelease")) return null
        val assets = release.getJSONArray("assets")
        return findUpdate(
            tag = release.getString("tag_name"),
            assets = (0 until assets.length()).map { assets.getJSONObject(it) }
                .map { Asset(it.getString("name"), it.getString("browser_download_url"), it.optString("digest")) },
            current = current,
        )
    }

    /**
     * The APK of release [tag] when it is newer than [current]. Throws when the release does not
     * have that APK or its SHA-256 (e.g. still being published): nothing unverified is installed.
     */
    fun findUpdate(tag: String, assets: List<Asset>, current: String, sdk: Int = Build.VERSION.SDK_INT): FoundUpdate? {
        if (!AppVersion.isNewer(tag, current)) return null
        val version = tag.removePrefix("v")
        val apk = assets.firstOrNull { it.name == apkName(version) } ?: error("${apkName(version)} not in release $tag")
        val sha = apk.sha256() ?: error("no SHA-256 for ${apk.name}")
        // Optional: without it (or its hash) the update only starts out slower.
        val profile = assets.firstOrNull { it.name == profileName(version, sdk) }?.let { dm -> dm.sha256()?.let { UpdateProfile(dm.url, it) } }
        return FoundUpdate(version, apk.url, sha, profile)
    }

    private fun Asset.sha256(): String? =
        digest.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.takeIf(SHA256::matches)?.lowercase()

    fun download(context: Context) {
        val update = (_state.value as? UpdateState.Available)?.update ?: return
        val app = context.applicationContext
        _state.value = UpdateState.Downloading(update, 0f)
        scope.launch {
            val dir = File(app.cacheDir, "updates").apply { mkdirs() }
            val file = runCatching {
                download(update.url, update.sha256, File(dir, "FuguetiTV-update.apk")) { _state.value = UpdateState.Downloading(update, it) }
            }.onFailure { Log.w(TAG, "Download failed", it) }.getOrNull()
            val profile = if (file == null) null else update.profile?.let { p ->
                runCatching { download(p.url, p.sha256, File(dir, "FuguetiTV-update.dm")) {} }.onFailure { Log.w(TAG, "Profile download failed", it) }.getOrNull()
            }
            _state.value = if (file != null) UpdateState.Downloaded(update, file, profile) else UpdateState.Failed
        }
    }

    /** Downloads [url] to [file], which is only kept when its hash is [sha256]. */
    private fun download(url: String, sha256: String, file: File, onProgress: (Float) -> Unit): File {
        file.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
            val total = connection.contentLengthLong.toFloat()
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastStep = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val progress = done / total
                            val step = (progress * 100).toInt()
                            if (step != lastStep) {
                                lastStep = step
                                onProgress(progress)
                            }
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (!hash.equals(sha256, ignoreCase = true)) {
            file.delete()
            error("SHA-256 mismatch")
        }
        return file
    }

    private val installing = AtomicBoolean(false)

    /**
     * Hands the update to the system, which asks the user first. With the release's profile, Android
     * compiles Fugueti while installing, as Google Play does; the APK alone runs uncompiled, and slow,
     * until the TV has been idle for hours.
     */
    fun install(context: Context) {
        val downloaded = _state.value as? UpdateState.Downloaded ?: return
        val profile = downloaded.profile?.takeIf { it.exists() }
        if (profile == null || !downloaded.file.exists()) return installApk(context)
        if (!installing.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch {
            try {
                installWithProfile(app, downloaded.file, profile)
            } catch (e: Exception) {
                Log.w(TAG, "Install session failed", e)
                installApk(app)
            } finally {
                installing.set(false)
            }
        }
    }

    private fun installWithProfile(context: Context, apk: File, profile: File) {
        val installer = context.packageManager.packageInstaller
        // Left from an install the user did not finish.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(context.packageName) }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                // Android pairs them by name.
                for ((name, file) in listOf("base.apk" to apk, "base.dm" to profile)) {
                    session.openWrite(name, 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                }
                // Mutable: the system adds the status to it.
                val status = PendingIntent.getBroadcast(
                    context, id, Intent(context, UpdateInstallReceiver::class.java).setAction(ACTION_INSTALL_STATUS),
                    PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
                )
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** What the system says about the session of [installWithProfile]. */
    internal fun onInstallStatus(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                try {
                    context.startActivity(confirm!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    Log.w(TAG, "Could not ask to install", e)
                    installApk(context)
                }
            }
            // Fugueti is replaced (and closed) by then; or the user said no.
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                Log.w(TAG, "Install failed ($status): ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                installApk(context)
            }
        }
    }

    /** The APK alone, opened with the system installer (it asks for "install unknown apps" itself). */
    private fun installApk(context: Context) {
        val (update, file) = _state.value as? UpdateState.Downloaded ?: return
        // Android empties the cache when storage runs low: download it again.
        if (!file.exists()) {
            _state.value = UpdateState.Available(update)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No package installer", e)
            _state.value = UpdateState.Failed
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun store(context: Context, update: FoundUpdate?) {
        prefs(context).edit().apply {
            if (update == null) {
                remove(KEY_VERSION); remove(KEY_URL); remove(KEY_SHA)
                remove(KEY_PROFILE_URL); remove(KEY_PROFILE_SHA)
            } else {
                putString(KEY_PROFILE_URL, update.profile?.url); putString(KEY_PROFILE_SHA, update.profile?.sha256)
                putString(KEY_VERSION, update.version); putString(KEY_URL, update.url); putString(KEY_SHA, update.sha256)
            }
        }.apply()
    }

    /** The stored update, dropped once the app is already at (or past) that version. */
    private fun stored(context: Context): FoundUpdate? {
        val p = prefs(context)
        val version = p.getString(KEY_VERSION, null) ?: return null
        val url = p.getString(KEY_URL, null) ?: return null
        // Older versions could store one without its hash: the next check finds it again.
        val sha = p.getString(KEY_SHA, null)
        if (sha == null || !AppVersion.isNewer(version, currentVersion(context))) {
            store(context, null)
            return null
        }
        val profile = p.getString(KEY_PROFILE_URL, null)?.let { u -> p.getString(KEY_PROFILE_SHA, null)?.let { UpdateProfile(u, it) } }
        return FoundUpdate(version, url, sha, profile)
    }
}

/** The answers to an update's install session; not exported. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Updates.ACTION_INSTALL_STATUS) Updates.onInstallStatus(context, intent)
    }
}

/** Runs the daily check (alarm from [Updates.schedule]); not exported. */
class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Updates.ACTION_CHECK) return
        val pending = goAsync()
        Updates.runScheduledCheck(context) { pending.finish() }
    }
}

/** Restores the alarm after a reboot, an app update or a clock change. */
class UpdateScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> Updates.schedule(context)
        }
    }
}
