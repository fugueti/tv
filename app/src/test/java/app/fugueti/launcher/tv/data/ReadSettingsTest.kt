package app.fugueti.launcher.tv.data

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** A restored backup is checked by reading it once before it is saved. */
class ReadSettingsTest {
    @Test
    fun readsSavedValues() {
        assertEquals(10, readSettings(preferencesOf(intPreferencesKey("featured_count") to 10)).featuredCount)
        assertEquals(LauncherSettings(), readSettings(preferencesOf()))
    }

    @Test
    fun rejectsValuesOfTheWrongType() {
        assertThrows(ClassCastException::class.java) { readSettings(preferencesOf(stringPreferencesKey("wallpaper_color") to "x")) }
        assertThrows(ClassCastException::class.java) { readSettings(preferencesOf(intPreferencesKey("app_order") to 1)) }
        assertThrows(ClassCastException::class.java) { readSettings(preferencesOf(intPreferencesKey("hidden_apps") to 1)) }
    }

    @Test
    fun `a spotlight size that is not offered falls back to the default`() {
        val key = intPreferencesKey("featured_count")
        assertEquals(3, readSettings(preferencesOf(key to 0)).featuredCount)
        assertEquals(10, readSettings(preferencesOf(key to 10)).featuredCount)
    }
}
