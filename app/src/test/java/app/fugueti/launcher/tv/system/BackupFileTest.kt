package app.fugueti.launcher.tv.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupFileTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun writesTheWholeFileAndNothingElse() {
        val file = File(folder.root, "fugueti-tv-1.json")
        SettingsBackup.writeWhole(file, "{}".toByteArray())
        assertEquals("{}", file.readText())
        assertEquals(listOf("fugueti-tv-1.json"), folder.root.list()!!.toList())
    }

    @Test
    fun aFailedWriteLeavesNothingBehind() {
        // A folder in the way: the last step cannot be done.
        val file = File(folder.root, "fugueti-tv-1.json").apply { mkdirs(); File(this, "x").createNewFile() }
        assertThrows(IllegalStateException::class.java) { SettingsBackup.writeWhole(file, "{}".toByteArray()) }
        assertEquals(listOf("fugueti-tv-1.json"), folder.root.list()!!.toList())
    }
}
