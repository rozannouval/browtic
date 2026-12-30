package id.browtic.mobile

import id.browtic.mobile.agent.AgentWorkflows
import id.browtic.mobile.data.LocalModelCatalog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentWorkflowsTest {

    @Test
    fun producesTailoredCloudAndOfflineWorkflows() {
        val autoCloud = AgentWorkflows.autopilotSystemPrompt("Indonesia", isOfflineModel = false)
        assertTrue(autoCloud.contains("PROSEDUR KERJA"))
        assertTrue(autoCloud.contains("downloadLinks"))

        val autoOffline = AgentWorkflows.autopilotSystemPrompt("English", isOfflineModel = true)
        assertTrue(autoOffline.length < autoCloud.length)
        assertTrue(autoOffline.contains("English"))

        val quizCode = AgentWorkflows.quizSolverSystemPrompt("Indonesia", hasCode = true, isOfflineModel = false)
        assertTrue(quizCode.contains("ATURAN SOAL KODING"))
        assertTrue(quizCode.contains("trace"))

        val sum = AgentWorkflows.summarizeSystemPrompt("Indonesia", isOfflineModel = false)
        assertTrue(sum.contains("Ringkasan Utama"))

        val res = AgentWorkflows.researchSynthesisSystemPrompt("Indonesia", isOfflineModel = false)
        assertTrue(res.contains("DILARANG mengarang URL"))
    }

    @Test
    fun catalogContainsVerifiedPixel7FriendlyModels() {
        assertTrue(LocalModelCatalog.models.size >= 5)
        assertNotNull(LocalModelCatalog.specById("qwen3-0.6b"))
        assertNotNull(LocalModelCatalog.specById("qwen3-1.7b"))
        assertNotNull(LocalModelCatalog.specById("qwen35-2b"))
        assertTrue(LocalModelCatalog.isLocalModelId(LocalModelCatalog.virtualModelId("qwen3-0.6b")))
        assertFalse(LocalModelCatalog.isLocalModelId("cloud-uuid-123"))
        assertTrue(LocalModelCatalog.models.all { it.downloadUrl.startsWith("https://huggingface.co/litert-community/") })
    }
}
