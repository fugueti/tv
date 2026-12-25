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

    @Test
    fun `card size and row spacing stay within what is offered`() {
        fun read(key: String, value: Int) = readSettings(preferencesOf(intPreferencesKey(key) to value))
        assertEquals(65, read("card_size", 65).cardSize)
        assertEquals(50, read("card_size", 0).cardSize)
        assertEquals(150, read("row_spacing", 900).rowSpacing)
        assertEquals(50, read("app_row_spacing", 1).appRowSpacing)
        assertEquals(150, read("text_scale", 900).textScale)
        assertEquals(80, read("text_scale", 10).textScale)
    }
}
