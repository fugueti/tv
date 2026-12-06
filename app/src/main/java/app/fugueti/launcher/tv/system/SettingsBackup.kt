package app.fugueti.launcher.tv.system

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import app.fugueti.launcher.tv.data.LauncherPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backup files of the Fugueti settings in Download/Fugueti. TVs usually have no file picker, so the
 * files are written and listed directly: MediaStore on Android 10+, the app's own external folder
 * before that (no storage permission either way).
 */
object SettingsBackup {
    private const val TAG = "SettingsBackup"
    private const val FOLDER = "Fugueti"
    private const val PREFIX = "fugueti-tv-"
    const val PATH = "Download/$FOLDER"

    data class Entry(val uri: Uri, val name: String, val modified: Long)

    /** Writes a new backup; returns its file name, or null on failure. */
    suspend fun save(context: Context, prefs: LauncherPrefs): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = prefs.export().toString(2).toByteArray()
            val name = PREFIX + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date()) + ".json"
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching null
            } else {
                File(legacyDir(context).apply { mkdirs() }, name).writeBytes(bytes)
            }
            name
        }.onFailure { Log.w(TAG, "save failed", it) }.getOrNull()
    }

    /** Backups this app can read, newest first. */
    suspend fun list(context: Context): List<Entry> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val out = mutableListOf<Entry>()
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.DATE_MODIFIED),
                    "${MediaStore.Downloads.RELATIVE_PATH} LIKE ? AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?",
                    arrayOf("${Environment.DIRECTORY_DOWNLOADS}/$FOLDER%", "$PREFIX%"),
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        out += Entry(
                            Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0).toString()),
                            c.getString(1), c.getLong(2) * 1000,
                        )
                    }
                }
                out
            } else {
                legacyDir(context).listFiles { f -> f.name.startsWith(PREFIX) }.orEmpty()
                    .map { Entry(Uri.fromFile(it), it.name, it.lastModified()) }.sortedByDescending { it.modified }
            }
        }.onFailure { Log.w(TAG, "list failed", it) }.getOrDefault(emptyList())
    }

    /** Reads and applies a backup; false when the file is not a Fugueti TV backup. */
    suspend fun restore(context: Context, prefs: LauncherPrefs, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@runCatching false
            prefs.import(JSONObject(text))
        }.onFailure { Log.w(TAG, "restore failed", it) }.getOrDefault(false)
    }

    /** Deletes a backup file this app wrote. */
    suspend fun delete(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (uri.scheme == "file") File(uri.path!!).delete() else context.contentResolver.delete(uri, null, null) > 0
        }.onFailure { Log.w(TAG, "delete failed", it) }.getOrDefault(false)
    }

    private fun legacyDir(context: Context) = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FOLDER)
}
