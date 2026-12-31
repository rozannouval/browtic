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

    @Test
    fun migratesLegacySingleBackupAndPersistsMultiBackups() {
        val legacy = JSONObject().put("role0", "m1").put("backup0", "m2")
        val s = BrowserSettings.fromJson(legacy)
        assertEquals(listOf("m2"), s.backupsFor(0))

        val chained = s.withBackupsFor(0, listOf("m2", "m3", "m4", "m2"))
        assertEquals(listOf("m2", "m3", "m4"), chained.backupsFor(0))
        val reloaded = BrowserSettings.fromJson(chained.toJson())
        assertEquals(listOf("m2", "m3", "m4"), reloaded.backupsFor(0))

        val removed = reloaded.removeModelEverywhere("m3")
        assertEquals(listOf("m2", "m4"), removed.backupsFor(0))
    }
}
