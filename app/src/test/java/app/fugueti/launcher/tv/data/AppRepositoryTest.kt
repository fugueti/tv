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
            selfPackage = "app.fugueti.launcher.tv",
        )
        assertEquals(listOf(true, false), result.map { it.isLeanback })
    }

    @Test
    fun excludesSelfAndSortsByLabel() {
        val result = mergeLaunchables(
            leanback = listOf(app("b", "Banana", true), app("self", "Fugueti", true)),
            launcher = listOf(app("a", "abacate", false)),
            selfPackage = "self",
        )
        assertEquals(listOf("abacate", "Banana"), result.map { it.label })
    }

    @Test
    fun excludesEveryLauncherVariant() {
        val result = mergeLaunchables(
            leanback = listOf(app("app.fugueti.launcher.tv", "Old", true), app("app.fugueti.launcher.tv.debug", "Debug", true)),
            launcher = listOf(app("app.fugueti.launcher.tvplus", "Other", false)),
            selfPackage = LAUNCHER_PACKAGE,
        )
        assertEquals(listOf("app.fugueti.launcher.tvplus"), result.map { it.packageName })
    }
}
