package app.fugueti.launcher.tv.system

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException

/**
 * GitHub build only (declared in src/github/AndroidManifest.xml): hands this build's settings backups
 * to the Google Play build, which is another package and cannot see them without a storage
 * permission. Read only, and only for the Play package installed on the same TV.
 *
 * content://<authority>        -> rows (name, modified)
 * content://<authority>/<name> -> the backup file
 */
class BackupShareProvider : ContentProvider() {

    override fun onCreate() = true

    private fun checkCaller() {
        val context = context ?: throw SecurityException()
        val allowed = SettingsBackup.playPackage(context.packageName)
        val callers = context.packageManager.getPackagesForUid(Binder.getCallingUid()).orEmpty()
        if (allowed !in callers) throw SecurityException("Fugueti backups are shared only with $allowed")
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        checkCaller()
        val cursor = MatrixCursor(arrayOf(COLUMN_NAME, COLUMN_MODIFIED))
        runBlocking { SettingsBackup.listOwn(context!!) }.forEach { cursor.addRow(arrayOf<Any>(it.name, it.modified)) }
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        checkCaller()
        if (mode != "r") throw SecurityException("read only")
        val context = context!!
        val name = uri.lastPathSegment ?: throw FileNotFoundException()
        val entry = runBlocking { SettingsBackup.listOwn(context) }.firstOrNull { it.name == name } ?: throw FileNotFoundException(name)
        return if (entry.uri.scheme == "file") {
            ParcelFileDescriptor.open(File(entry.uri.path!!), ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            context.contentResolver.openFileDescriptor(entry.uri, "r") ?: throw FileNotFoundException(name)
        }
    }

    override fun getType(uri: Uri) = "application/json"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        const val COLUMN_NAME = "name"
        const val COLUMN_MODIFIED = "modified"
    }
}
