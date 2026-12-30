package id.browtic.mobile

import id.browtic.mobile.data.VisitTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitTrackerTest {

    @Test
    fun ranksFrequentSitesFirstAndSerializes() {
        val now = 1_700_000_000_000L
        val tracker = VisitTracker()
        repeat(5) { tracker.recordVisit("https://www.otakudesu.cloud/anime/kny", "Otakudesu", now) }
        repeat(2) { tracker.recordVisit("https://github.com/rozannouval/browtic", "GitHub", now) }
        tracker.recordVisit("https://scholar.google.com/scholar?q=llm", "Google Scholar", now)

        val top = tracker.topShortcuts(limit = 6, nowMs = now)
        assertEquals("otakudesu.cloud", top[0].host)
        assertEquals(5, top[0].visitCount)
        assertFalse(top[0].isStarter)
        assertEquals("github.com", top[1].host)

        // Pinning boosts lower-count site to top
        tracker.togglePin("github.com")
        assertEquals("github.com", tracker.topShortcuts(limit = 6, nowMs = now)[0].host)

        // Persistence round-trip
        val restored = VisitTracker(tracker.toJson())
        assertEquals("github.com", restored.topShortcuts(limit = 6, nowMs = now)[0].host)

        // Dismiss removes from home
        restored.dismiss("otakudesu.cloud")
        assertTrue(restored.topShortcuts(limit = 6, nowMs = now).none { it.host == "otakudesu.cloud" })
    }
}
