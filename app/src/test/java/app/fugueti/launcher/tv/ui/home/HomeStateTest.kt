package app.fugueti.launcher.tv.ui.home

import app.fugueti.launcher.tv.data.InstalledApp
import app.fugueti.launcher.tv.data.LauncherSettings
import app.fugueti.launcher.tv.data.Weather
import app.fugueti.launcher.tv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HomeStateTest {
    private val youtube = InstalledApp("yt", "yt.Main", "YouTube", true, firstInstallTime = 1)
    private val globoplay = InstalledApp("gp", "gp.Main", "Globoplay", true, firstInstallTime = 2)
    private val weather = Weather(25, false, R.drawable.weather_clear, R.string.weather_clear, "São Paulo")

    @Test
    fun moveOrderOverridesSavedOrderWhileMoving() {
        val settings = LauncherSettings(order = listOf("yt", "gp"))
        val state = buildHomeState(listOf(youtube, globoplay), settings, MoveState("gp", listOf("gp", "yt")), null)
        assertEquals(listOf(globoplay, youtube), state.apps)
        assertEquals("gp", state.movingPackage)
        assertFalse(state.loading)
    }

    @Test
    fun hiddenAppsStayInAllAppsButNotOnHome() {
        val state = buildHomeState(listOf(youtube, globoplay), LauncherSettings(hidden = setOf("yt")), null, null)
        assertEquals(listOf(globoplay), state.apps)
        assertEquals(2, state.allApps.size)
    }

    @Test
    fun weatherHiddenWhenDisabled() {
        val state = buildHomeState(listOf(youtube), LauncherSettings(weatherEnabled = false), null, weather)
        assertNull(state.weather)
    }

    @Test
    fun `a new folder takes the first free number`() {
        val name = { n: Int -> "Folder $n" }
        assertEquals("Folder 1", freeFolderName(emptyList(), name))
        assertEquals("Folder 1", freeFolderName(listOf("Folder 2"), name))
        assertEquals("Folder 3", freeFolderName(listOf("Folder 1", "Movies", "Folder 2"), name))
    }
}
