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
