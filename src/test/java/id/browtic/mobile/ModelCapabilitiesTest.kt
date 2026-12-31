package id.browtic.mobile

import id.browtic.mobile.data.AiErrorClass
import id.browtic.mobile.data.ModelCapabilitiesRegistry
import id.browtic.mobile.data.ModelConfig
import id.browtic.mobile.data.SharedAiClient
import org.junit.Assert.*
import org.junit.Test

class ModelCapabilitiesTest {
    @Test fun classifiesHttpErrorsCorrectly() {
        assertFalse(AiErrorClass.fromHttpStatus(400).allowFailover)
        assertFalse(AiErrorClass.fromHttpStatus(401).allowFailover)
        assertFalse(AiErrorClass.fromHttpStatus(403).allowFailover)
        assertTrue(AiErrorClass.fromHttpStatus(404).allowFailover)
        assertTrue(AiErrorClass.fromHttpStatus(413).retrySameEndpoint)
        assertTrue(AiErrorClass.fromHttpStatus(429).allowFailover)
        assertTrue(AiErrorClass.fromHttpStatus(503).allowFailover)
    }

    @Test fun selectsVisionModelWhenMediaIsRequired() {
        val textOnly = ModelConfig("t", "Llama Text", "llama-3.3-70b", "https://api.groq.com/openai/v1/chat/completions", "")
        val vision = ModelConfig("v", "Gemini Flash", "gemini-2.5-flash", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "")
        val selected = ModelCapabilitiesRegistry.selectForTask(listOf(textOnly, vision), requiresVision = true, isComplex = false)
        assertEquals(listOf("v"), selected.map { it.id })
    }

    @Test fun parsesAndValidatesSharedAiPairingUri() {
        val pin = "a".repeat(64)
        val ok = SharedAiClient.parsePairingUri("browtic-pair://pair?host=192.168.1.25&port=9443&fp=$pin&code=AbCd1234EfGh&model=qwen-local")
        assertTrue(ok.isSuccess)
        assertEquals("https://192.168.1.25:9443/browtic/v1/chat/completions", ok.getOrThrow().chatEndpoint)

        assertTrue(SharedAiClient.parsePairingUri("http://192.168.1.25:9443/?fp=$pin&code=123456").isFailure)
        assertTrue(SharedAiClient.parsePairingUri("browtic-pair://pair?host=192.168.1.25&port=9443&fp=bad&code=123456").isFailure)
        assertTrue(SharedAiClient.parsePairingUri("browtic-pair://pair?host=192.168.1.25&port=9443&fp=$pin&code=12").isFailure)
    }
}
