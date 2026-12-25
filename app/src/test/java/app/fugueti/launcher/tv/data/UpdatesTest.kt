package app.fugueti.launcher.tv.data

import app.fugueti.launcher.tv.system.AppVersion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun newerVersions() {
        assertTrue(AppVersion.isNewer("v0.0.3", "0.0.2"))
        assertTrue(AppVersion.isNewer("0.1.0", "0.0.9"))
        assertTrue(AppVersion.isNewer("v1.0.0", "0.10.10"))
    }

    @Test fun sameOrOlderOrInvalid() {
        assertFalse(AppVersion.isNewer("v0.0.2", "0.0.2"))
        assertFalse(AppVersion.isNewer("v0.0.1", "0.0.2"))
        assertFalse(AppVersion.isNewer("nightly", "0.0.2"))
        assertFalse(AppVersion.isNewer("v0.0.3-beta", "0.0.2"))
    }
}

class UpdatesSiteFallbackTest {
    @Test fun tagFromRedirect() {
        org.junit.Assert.assertEquals("v0.0.6", app.fugueti.launcher.tv.system.Updates.tagFromLocation("https://github.com/fugueti/tv/releases/tag/v0.0.6"))
        org.junit.Assert.assertNull(app.fugueti.launcher.tv.system.Updates.tagFromLocation("https://github.com/fugueti/tv/releases"))
        org.junit.Assert.assertNull(app.fugueti.launcher.tv.system.Updates.tagFromLocation("https://github.com/fugueti/tv/releases/tag/nightly"))
    }

    @Test fun shaFromSums() {
        val sums = "396e76030099bd83edd2a363297826587c81e3f14f1fc62a7195818af8d51db9  FuguetiTV-0.0.6.release.apk\n"
        org.junit.Assert.assertEquals(
            "396e76030099bd83edd2a363297826587c81e3f14f1fc62a7195818af8d51db9",
            app.fugueti.launcher.tv.system.Updates.shaFromSums(sums, "FuguetiTV-0.0.6.release.apk"),
        )
        org.junit.Assert.assertNull(app.fugueti.launcher.tv.system.Updates.shaFromSums(sums, "FuguetiTV-0.0.7.release.apk"))
    }
}

class ReleaseAssetTest {
    private val sha = "c273cdccd2f97871045769b3fdc61ee0f3e06ce2f27ce1c001798ba85df2d776"
    private fun asset(name: String, digest: String = "sha256:$sha") = app.fugueti.launcher.tv.system.Updates.Asset(name, "https://x/$name", digest)
    private fun find(vararg assets: app.fugueti.launcher.tv.system.Updates.Asset, tag: String = "v1.0.7") =
        app.fugueti.launcher.tv.system.Updates.findUpdate(tag, assets.toList(), "1.0.6")

    @Test fun takesOnlyTheApkOfThatVersion() {
        // The Play build and other files ending alike do not count, wherever they are in the list.
        val found = find(asset("FuguetiTV-1.0.7-play.release.apk"), asset("Other.release.apk"), asset("FuguetiTV-1.0.7.release.apk"), asset("SHA256SUMS.txt"))
        org.junit.Assert.assertEquals(app.fugueti.launcher.tv.system.FoundUpdate("1.0.7", "https://x/FuguetiTV-1.0.7.release.apk", sha), found)
    }

    @Test fun incompleteReleaseIsAnError() {
        for (assets in listOf(
            emptyArray(),
            arrayOf(asset("FuguetiTV-1.0.6.release.apk")),
            arrayOf(asset("FuguetiTV-1.0.7.release.apk", digest = "")),
            arrayOf(asset("FuguetiTV-1.0.7.release.apk", digest = "sha256:abc")),
            arrayOf(asset("FuguetiTV-1.0.7.release.apk", digest = "sha512:$sha")),
        )) org.junit.Assert.assertThrows(assets.contentToString(), IllegalStateException::class.java) { find(*assets) }
    }

    @Test fun sameVersionIsUpToDateWhateverItsFiles() {
        org.junit.Assert.assertNull(find(tag = "v1.0.6"))
    }

    @Test fun takesTheProfileOfThisAndroid() {
        val files = listOf("FuguetiTV-1.0.7.release.apk", "FuguetiTV-1.0.7.release.sdk28.dm", "FuguetiTV-1.0.7.release.sdk31.dm").map { asset(it) }
        fun profile(sdk: Int) = app.fugueti.launcher.tv.system.Updates.findUpdate("v1.0.7", files, "1.0.6", sdk)?.profile?.url
        org.junit.Assert.assertNull(profile(27))
        org.junit.Assert.assertEquals("https://x/FuguetiTV-1.0.7.release.sdk28.dm", profile(28))
        org.junit.Assert.assertEquals("https://x/FuguetiTV-1.0.7.release.sdk28.dm", profile(30))
        org.junit.Assert.assertEquals("https://x/FuguetiTV-1.0.7.release.sdk31.dm", profile(36))
    }

    @Test fun aProfileWithoutItsHashIsLeftOut() {
        val files = listOf(asset("FuguetiTV-1.0.7.release.apk"), asset("FuguetiTV-1.0.7.release.sdk28.dm", digest = ""))
        val found = app.fugueti.launcher.tv.system.Updates.findUpdate("v1.0.7", files, "1.0.6", 28)
        org.junit.Assert.assertEquals("1.0.7", found?.version)
        org.junit.Assert.assertNull(found?.profile)
    }
}
