package id.browtic.mobile

import id.browtic.mobile.data.UpdateChecker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("v0.4.0", "0.3.0"))
        assertTrue(UpdateChecker.isNewerVersion("v1.0.0", "0.9.9"))
        assertTrue(UpdateChecker.isNewerVersion("v0.4.1", "0.4"))
        assertFalse(UpdateChecker.isNewerVersion("v0.4", "0.4.0"))
        assertFalse(UpdateChecker.isNewerVersion("v0.3.9", "0.4.0"))
    }
}
