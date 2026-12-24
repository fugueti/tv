package app.fugueti.launcher.tv.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsCopyTest {
    @get:Rule val temp = TemporaryFolder()
    private val file by lazy { File(temp.root, "copy.json") }
    private val settings = preferencesOf(
        stringPreferencesKey("app_order") to "a\nb",
        intPreferencesKey("topbar_size") to 2,
        booleanPreferencesKey("rows_enabled") to false,
        longPreferencesKey("wallpaper_custom_version") to 1797264343000,
        stringSetPreferencesKey("hidden_apps") to setOf("x", "y"),
        stringPreferencesKey("profile_account") to "me",
    )

    @Test fun everySettingComesBack() {
        SettingsCopy(file).write(settings)
        assertEquals(settings, SettingsCopy(file).read())
    }

    @Test fun noCopyOrADamagedOne_isNull() {
        assertNull(SettingsCopy(file).read())
        file.writeText("{\"app_order\":{\"t\":\"s\"")
        assertNull(SettingsCopy(file).read())
    }

    @Test fun aValueOfTheWrongType_isNull() {
        SettingsCopy(file).write(preferencesOf(intPreferencesKey("app_order") to 1))
        assertNull(SettingsCopy(file).read())
    }

    @Test fun backupsLeaveThisTvsValuesOut() =
        assertEquals(false, encodeValues(settings, without = setOf("profile_account")).has("profile_account"))
}
