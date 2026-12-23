package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppRepositoryTest {
    private fun app(pkg: String, label: String, leanback: Boolean) =
        InstalledApp(pkg, "$pkg.Main", label, leanback)

    @Test
    fun leanbackEntryWinsOverLauncherEntryOfSamePackage() {
        val result = mergeLaunchables(
            leanback = listOf(app("com.netflix", "Netflix", true)),
            launcher = listOf(app("com.netflix", "Netflix", false), app("com.other", "Other", false)),
            selfPackages = listOf("app.fugueti.launcher.tv"),
        )
        assertEquals(listOf(true, false), result.map { it.isLeanback })
    }

    @Test
    fun excludesSelfAndSortsByLabel() {
        val result = mergeLaunchables(
            leanback = listOf(app("b", "Banana", true), app("self", "Fugueti", true)),
            launcher = listOf(app("a", "abacate", false)),
            selfPackages = listOf("self"),
        )
        assertEquals(listOf("abacate", "Banana"), result.map { it.label })
    }

    @Test
    fun excludesEveryLauncherVariant() {
        val result = mergeLaunchables(
            leanback = listOf(app("app.fugueti.launcher.tv", "Old", true), app("app.fugueti.launcher.tv.debug", "Debug", true)),
            launcher = listOf(app("app.fugueti.launcher.tvplus", "Other", false), app("app.fugueti.launcher.play", "Play", false), app("app.fugueti.launcher.play.debug", "Play debug", true)),
            selfPackages = LAUNCHER_PACKAGES,
        )
        assertEquals(listOf("app.fugueti.launcher.tvplus"), result.map { it.packageName })
    }

    @Test
    fun oneBrokenInputDoesNotHideTheOthers() {
        val names = listOf("HDMI 1", "broken", "skipped", "HDMI 2").mapReadable {
            when (it) {
                "broken" -> error("no label")
                "skipped" -> null
                else -> it
            }
        }
        assertEquals(listOf("HDMI 1", "HDMI 2"), names)
    }
}
