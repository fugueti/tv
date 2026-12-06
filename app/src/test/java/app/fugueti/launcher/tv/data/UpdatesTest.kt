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
