package id.browtic.mobile

import id.browtic.mobile.agent.AgentCheckpointStore
import id.browtic.mobile.agent.CoreBridge
import id.browtic.mobile.agent.TaskStatus
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID

class CheckpointStoreTest {
    @Test fun savesAtomicallyRestoresPausedAndRefusesIncognito() {
        val dir = Files.createTempDirectory("browtic-cp-test").toFile()
        try {
            val normal = AgentCheckpointStore(dir, isIncognito = false)
            val incog = AgentCheckpointStore(dir, isIncognito = true)
            val runId = "cp-${UUID.randomUUID()}"
            val incId = "inc-${UUID.randomUUID()}"

            CoreBridge.startTask(runId, 41, "prof", "kerjakan kuis biologi", "SOLVE_QUIZ", "AUTO", targetCount = 5)
            normal.save("prof", runId)
            val items = normal.list("prof")
            assertEquals(1, items.size)
            assertEquals(runId, items[0].runId)

            val restored = normal.restore("prof", runId)!!
            assertEquals(TaskStatus.PAUSED, restored.status)
            assertTrue(restored.requiresReobserve)

            // Incognito must never write or read checkpoints.
            CoreBridge.startTask(incId, 42, "prof", "rahasia", "NAVIGATE", "AUTO", incognito = true)
            incog.save("prof", incId)
            assertTrue(incog.list("prof").isEmpty())

            // Clean up
            normal.remove("prof", runId)
            assertTrue(normal.list("prof").isEmpty())
            CoreBridge.cancelTask(runId)
            CoreBridge.cancelTask(incId)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun redactsCredentialLikeGoalsBeforePersisting() {
        val dir = Files.createTempDirectory("browtic-cp-secret").toFile()
        try {
            val store = AgentCheckpointStore(dir, isIncognito = false)
            val runId = "sec-${UUID.randomUUID()}"
            CoreBridge.startTask(runId, 43, "prof", "gunakan password rahasia sk-1234567", "NAVIGATE", "AUTO")
            store.save("prof", runId)
            val diskText = File(dir.listFiles()!!.first().absolutePath).readText()
            assertFalse(diskText.contains("sk-1234567"))
            assertFalse(diskText.contains("password rahasia"))
            assertTrue(diskText.contains("[redacted]"))
            CoreBridge.cancelTask(runId)
        } finally {
            dir.deleteRecursively()
        }
    }
}
