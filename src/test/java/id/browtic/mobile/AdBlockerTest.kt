package id.browtic.mobile

import id.browtic.mobile.browser.AdBlocker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerTest {

    @Test
    fun blocksAdNetworksAndPopundersWithoutBreakingGoogleForms() {
        assertTrue(AdBlocker.isAdOrTrackerUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://example.com"))
        assertTrue(AdBlocker.isAdOrTrackerUrl("https://popads.net/pop.js", "https://otakudesu.cloud"))
        assertTrue(AdBlocker.isAdOrTrackerUrl("https://highcpmgate.com/abc", "https://anime.example"))
        assertTrue(AdBlocker.isSuspiciousPopupUrl("https://popcash.net/click?x=1", "https://anime.example"))

        // Google Forms & core Google assets MUST NEVER be blocked
        assertFalse(AdBlocker.isAdOrTrackerUrl("https://docs.google.com/forms/d/e/1FAIpQLSc/viewform", "https://docs.google.com"))
        assertFalse(AdBlocker.isAdOrTrackerUrl("https://ssl.gstatic.com/docs/forms/qp_sprite196.svg", "https://docs.google.com"))
        assertFalse(AdBlocker.isAdOrTrackerUrl("https://accounts.google.com/ServiceLogin", "https://docs.google.com"))
        assertFalse(AdBlocker.isSuspiciousPopupUrl("https://accounts.google.com/o/oauth2/v2/auth", "https://docs.google.com"))
    }
}
