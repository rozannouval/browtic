package id.browtic.mobile

import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.BrowserSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPrefsMigrationTest {

    @Test
    fun migratesV02PrefsSafelyWithAutoSubmitOff() {
        val v02Json = JSONObject()
            .put("theme", "Gelap")
            .put("engine", "Brave")
            .put("auto", false)
            .put("write", false)
            .put("limit", 15)
            .put("steps", 4)

        val s = BrowserSettings.fromJson(v02Json)
        assertEquals("Gelap", s.theme.id)
        assertEquals("Brave", s.engine.id)
        assertEquals(AutopilotMode.AUTO, s.autopilotMode)
        assertFalse("autoSubmit MUST default to false!", s.autoSubmit)
        assertTrue("autoFillQuiz defaults to true in v0.3!", s.autoFillQuiz)
        assertTrue("restoreTabs defaults to true so tabs survive restarts/LMK!", s.restoreTabs)
        assertEquals(15, s.maxQuizPages)
        assertEquals(4, s.maxConcurrentAgents)
    }

    @Test
    fun migratesLegacyAutoTrueToTurboMode() {
        val v02Json = JSONObject().put("auto", true)
        val s = BrowserSettings.fromJson(v02Json)
        assertEquals(AutopilotMode.TURBO, s.autopilotMode)
        assertFalse(s.autoSubmit)
    }
}
