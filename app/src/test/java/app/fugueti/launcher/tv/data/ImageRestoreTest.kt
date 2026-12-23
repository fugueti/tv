package app.fugueti.launcher.tv.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ImageRestoreTest {
    @get:Rule val temp = TemporaryFolder()

    /** The TV: images on disk and the id saved with the settings. */
    private inner class Tv(val before: Map<String, String>, val after: Map<String, String>) {
        val dir: File = temp.newFolder()
        var saved: String? = "earlier"
        init { before.forEach { (path, text) -> File(dir, path).apply { parentFile!!.mkdirs() }.writeText(text) } }

        fun files() = dir.walk().filter(File::isFile).associate { it.relativeTo(dir).path to it.readText() }
        fun images(step: () -> Unit = {}) = ImageRestore(dir, listOf("wallpaper", "icons"), step)

        fun restore(step: () -> Unit = {}, save: (String) -> Unit = { saved = it }) = runCatching {
            runBlocking {
                images(step).replace(
                    write = { name, target ->
                        after.filterKeys { it.substringBefore('/') == name }.forEach { (path, text) ->
                            (if ('/' in path) File(target.apply { mkdirs() }, path.substringAfter('/')) else target).writeText(text)
                        }
                    },
                    save = { save(it) },
                    savedId = { saved },
                )
            }
        }

        /** Settings and images agree, and nothing else is left on the disk. */
        fun check(what: String) = assertEquals(what, if (saved == "earlier") before else after, files())
    }

    private val full = mapOf("wallpaper" to "old", "icons/a.png" to "old a", "icons/b.png" to "old b")
    private val other = mapOf("wallpaper" to "new", "icons/a.png" to "new a", "icons/c.png" to "new c")
    private val cases = listOf(full to other, full to emptyMap(), emptyMap<String, String>() to other, full to mapOf("wallpaper" to "new"), mapOf("icons/a.png" to "old a") to mapOf("wallpaper" to "new"))

    private fun steps(before: Map<String, String>, after: Map<String, String>): Int {
        var n = 0
        val tv = Tv(before, after)
        assertTrue(tv.restore({ n++ }).isSuccess)
        assertTrue(tv.saved != "earlier")
        tv.check("no failure")
        return n
    }

    @Test
    fun oneFailedStepKeepsImagesAndSettingsTogether() = cases.forEach { (before, after) ->
        repeat(steps(before, after)) { failing ->
            val tv = Tv(before, after)
            var n = 0
            val result = tv.restore({ if (n++ == failing) throw IOException("step $failing") })
            assertEquals(tv.saved != "earlier", result.isSuccess)
            tv.images().settle(tv.saved) // the next start
            tv.check("$before -> $after, step $failing")
        }
    }

    @Test
    fun switchedOffAtAnyStepIsSettledOnTheNextStart() = cases.forEach { (before, after) ->
        repeat(steps(before, after)) { off ->
            // Switched off again during the first start, at every point of it.
            for (offAgain in 0..12) {
                val tv = Tv(before, after)
                var n = 0
                tv.restore({ if (n++ >= off) throw IOException("off") })
                var m = 0
                runCatching { tv.images { if (m++ >= offAgain) throw IOException("off") }.settle(tv.saved) }
                tv.images().settle(tv.saved)
                tv.check("$before -> $after, off at $off, again at $offAgain")
            }
        }
    }

    @Test
    fun settingsNotSavedBringTheOldImagesBack() {
        val tv = Tv(full, other)
        assertTrue(tv.restore(save = { throw IOException("disk full") }).isFailure)
        tv.check("not saved")
    }

    @Test
    fun anErrorAfterSavingStillCountsAsRestored() {
        val tv = Tv(full, other)
        assertTrue(tv.restore(save = { tv.saved = it; throw IOException("late") }).isSuccess)
        tv.check("saved")
    }
}
