package id.browtic.mobile.data

import java.util.concurrent.ConcurrentHashMap

data class ModelCapabilities(
    val supportsVision: Boolean = false,
    val supportsStructuredJson: Boolean = true,
    val supportsStreaming: Boolean = true,
    val maxContextTokens: Int = 8192,
    val maxOutputTokens: Int = 1024,
    val isLocal: Boolean = false,
    val isShared: Boolean = false,
    val lastLatencyMs: Long = 0L,
    val available: Boolean = true
)

enum class AiErrorClass(val retrySameEndpoint: Boolean, val allowFailover: Boolean, val userMessage: String) {
    INVALID_REQUEST_400(false, false, "Permintaan tidak diterima oleh model (HTTP 400). Periksa ID model atau format prompt."),
    UNAUTHORIZED_401(false, false, "API key atau token perangkat tidak valid (HTTP 401)."),
    FORBIDDEN_403(false, false, "Akses ke model ditolak (HTTP 403). Periksa izin akun atau token."),
    NOT_FOUND_404(false, true, "Endpoint atau ID model tidak ditemukan (HTTP 404)."),
    CONTEXT_OVERFLOW_413(true, true, "Konteks terlalu panjang (HTTP 413). Meringkas konteks otomatis."),
    RATE_LIMITED_429(false, true, "Batas kuota atau laju tercapai (HTTP 429)."),
    SERVER_5XX(false, true, "Server model sedang bermasalah (HTTP 5xx)."),
    TIMEOUT(false, true, "Waktu tunggu respons model habis."),
    NETWORK(false, true, "Koneksi ke model gagal."),
    MALFORMED_OUTPUT(false, true, "Keluaran model tidak sesuai format.");

    companion object {
        fun fromHttpStatus(code: Int): AiErrorClass = when (code) {
            400, 422 -> INVALID_REQUEST_400
            401 -> UNAUTHORIZED_401
            403 -> FORBIDDEN_403
            404 -> NOT_FOUND_404
            413 -> CONTEXT_OVERFLOW_413
            408, 504 -> TIMEOUT
            429, 402 -> RATE_LIMITED_429
            in 500..599 -> SERVER_5XX
            else -> INVALID_REQUEST_400
        }
    }
}

data class ConnectionTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
    val capabilities: ModelCapabilities? = null,
    val discoveredModels: List<String> = emptyList(),
    val errorClass: AiErrorClass? = null
)

object ModelCapabilitiesRegistry {
    private val overrides = ConcurrentHashMap<String, ModelCapabilities>()

    fun record(modelId: String, caps: ModelCapabilities) {
        overrides[modelId] = caps
    }

    fun get(config: ModelConfig): ModelCapabilities =
        overrides[config.id] ?: inferCapabilities(config)

    fun inferCapabilities(config: ModelConfig): ModelCapabilities {
        val isLocal = LocalModelCatalog.isLocalModelId(config.id)
        val isShared = config.endpoint.endsWith("/browtic/v1/chat/completions")
        val lower = "${config.model} ${config.name}".lowercase()
        val vision = when {
            isLocal -> false
            Regex("""(gemini|gpt-4o|gpt-4\.1|gpt-5|claude-3|claude-4|vision|vl|llava|gemma-3|gemma-4|qwen.*vl)""").containsMatchIn(lower) -> true
            else -> false
        }
        val maxCtx = when {
            isLocal -> 2048
            isShared -> 4096
            lower.contains("gemini") -> 128_000
            else -> 16_384
        }
        return ModelCapabilities(
            supportsVision = vision,
            supportsStructuredJson = true,
            supportsStreaming = true,
            maxContextTokens = maxCtx,
            maxOutputTokens = if (isLocal) 512 else 1536,
            isLocal = isLocal,
            isShared = isShared
        )
    }

    /**
     * Routes candidates according to task needs while preserving privacy boundaries
     * (never injects an unrelated provider that wasn't already inside `candidates`).
     */
    fun selectForTask(
        candidates: List<ModelConfig>,
        requiresVision: Boolean,
        isComplex: Boolean
    ): List<ModelConfig> {
        if (candidates.size <= 1) return candidates
        return if (requiresVision) {
            val visionOnly = candidates.filter { get(it).supportsVision }
            if (visionOnly.isNotEmpty()) visionOnly else candidates
        } else if (isComplex) {
            candidates.sortedByDescending {
                val c = get(it)
                (if (c.isLocal) 0 else 2) + (if (c.maxContextTokens >= 16_384) 1 else 0)
            }
        } else {
            candidates
        }
    }
}
