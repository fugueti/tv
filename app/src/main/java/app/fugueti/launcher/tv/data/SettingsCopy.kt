package app.fugueti.launcher.tv.data

import androidx.datastore.preferences.core.Preferences
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * A second copy of the settings, used when the main file turns out damaged or emptied (power loss,
 * worn storage). Unlike a backup it stays on this TV, so it has every setting.
 */
internal class SettingsCopy(private val file: File) {
    /** Without reading it: "{}" is the copy of settings never changed. */
    fun hasValues(): Boolean = file.length() > 2

    /** The copied settings; null when there is no copy or it cannot be used either. */
    fun read(): Preferences? = runCatching {
        // Read once as settings too: a value of the wrong type must not crash every start.
        decodeValues(JSONObject(file.readText())).also(::readSettings)
    }.getOrNull()

    /** Aside first, and on the disk before it takes the place of the last one. */
    fun write(settings: Preferences) {
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use {
            it.write(encodeValues(settings).toString().toByteArray())
            it.fd.sync()
        }
        check(tmp.renameTo(file)) { "cannot write ${file.name}" }
    }

    fun delete() { file.delete() }
}
