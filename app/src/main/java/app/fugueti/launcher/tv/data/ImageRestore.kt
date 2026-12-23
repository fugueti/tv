package app.fugueti.launcher.tv.data

import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Swaps the user's images ([names], files or folders in [dir]) together with the settings that go
 * with them: either both are the new ones or both stay as they were, even when the TV is switched
 * off halfway.
 *
 * New images are written aside ("x.new") and the current ones kept ("x.old") until the settings are
 * saved with the id of the swap. A marker file says a swap is under way; [settle] then finishes or
 * undoes it, depending on whether the saved settings carry that id.
 *
 * [step] runs before every change to the files (tests make it fail).
 */
internal class ImageRestore(private val dir: File, private val names: List<String>, private val step: () -> Unit = {}) {
    private val marker = File(dir, "images_restoring")
    private fun current(name: String) = File(dir, name)
    private fun new(name: String) = File(dir, "$name.new")
    private fun old(name: String) = File(dir, "$name.old")

    /**
     * [write] creates the new image in the file it gets, or nothing when there is none. [save] stores
     * the settings and the id together; [savedId] reads the id back. Throws when nothing was replaced.
     */
    suspend fun replace(write: (name: String, target: File) -> Unit, save: suspend (id: String) -> Unit, savedId: suspend () -> String?) {
        settle(savedId())
        val id = UUID.randomUUID().toString()
        try {
            names.forEach { step(); write(it, new(it)) }
            names.forEach { name -> new(name).walk().filter(File::isFile).forEach(::sync) }
            // The images there now: one that is not listed did not exist and goes away when undoing.
            val tmp = File(dir, "${marker.name}.tmp")
            step()
            tmp.writeText((listOf(id) + names.filter { current(it).exists() }).joinToString("\n"))
            sync(tmp)
            rename(tmp, marker)
            for (name in names) {
                if (current(name).exists()) rename(current(name), old(name))
                if (new(name).exists()) rename(new(name), current(name))
            }
            save(id)
        } catch (e: Throwable) {
            // Saving may fail after the settings are already stored: then the swap did happen.
            val saved = runCatching { savedId() }.getOrNull()
            runCatching { settle(saved) }.onFailure(e::addSuppressed)
            if (saved != id) throw e
            return
        }
        // Leftovers that cannot be deleted now go on the next start.
        runCatching { settle(id) }
    }

    /** Finishes or undoes a swap that was interrupted; does nothing when there was none. */
    fun settle(savedId: String?) {
        if (marker.exists()) {
            val lines = marker.readLines()
            val existed = lines.drop(1).toSet()
            if (lines.firstOrNull() == savedId) names.forEach { delete(old(it)) }
            else for (name in names) {
                if (old(name).exists()) {
                    delete(current(name))
                    rename(old(name), current(name))
                } else if (name !in existed) delete(current(name))
            }
        }
        names.forEach { delete(new(it)) }
        delete(File(dir, "${marker.name}.tmp"))
        // Last: until here the next start can do all of this again.
        delete(marker)
    }

    private fun rename(from: File, to: File) {
        step()
        check(from.renameTo(to)) { "cannot rename $from" }
    }

    private fun delete(file: File) {
        if (!file.exists()) return
        step()
        check(file.deleteRecursively()) { "cannot delete $file" }
    }

    /** On the disk before the swap counts on it. */
    private fun sync(file: File) = FileOutputStream(file, true).use { it.fd.sync() }
}
