package id.browtic.mobile.data

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ModelConfig(
    val id: String,
    val name: String,
    val model: String,
    val endpoint: String,
    val encryptedKey: String,
    val certPinSha256: String = ""
)

data class ChatMessage(
    val role: String,
    val content: String,
    val imageBase64Jpeg: String? = null
)

data class AiCallTelemetry(
    val modelName: String,
    val roleTag: String,
    val tokensGenerated: Int = 0,
    val tokensPerSec: Double = 0.0,
    val elapsedMs: Long = 0L,
    val stage: String = ""
)

class ModelStore(
    private val prefs: SharedPreferences,
    private val incognito: Boolean,
    var localEngine: LocalLlmEngine? = null
) {
    private val entries = LinkedHashMap<String, ModelConfig>()

    init {
        if (!incognito) {
            loadFromDisk()
        }
    }

    private fun loadFromDisk() {
        val raw = prefs.getString("models", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        entries.clear()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isNotEmpty()) {
                entries[id] = ModelConfig(
                    id = id,
                    name = o.optString("name", o.optString("model")),
                    model = o.optString("model"),
                    endpoint = o.optString("url"),
                    encryptedKey = o.optString("key"),
                    certPinSha256 = o.optString("pin", "")
                )
            }
        }
    }

    fun listModels(): List<ModelConfig> = entries.values.toList()

    fun get(id: String): ModelConfig? = entries[id]

    fun hasModelForRole(settings: BrowserSettings, role: Int): Boolean {
        return candidatesForRole(settings, role).isNotEmpty()
    }

    fun listAllSelectableModels(): List<ModelConfig> =
        listModels() + (localEngine?.downloadedModelConfigs().orEmpty())

    fun saveModel(
        id: String,
        name: String,
        endpoint: String,
        modelId: String,
        plainApiKey: String,
        certPinSha256: String = "",
        onFirstModelCreated: (String) -> Unit = {}
    ): ModelConfig {
        val cleanUrl = endpoint.trim()
        val cleanModel = modelId.trim()
        val cleanKey = plainApiKey.trim()
        require(isValidHttpsEndpoint(cleanUrl)) { "Endpoint harus menggunakan HTTPS yang valid tanpa query string." }
        require(cleanModel.isNotEmpty()) { "ID model tidak boleh kosong." }
        require(!cleanKey.contains('\n') && !cleanKey.contains('\r')) { "API key tidak valid." }

        val targetId = id.ifBlank { UUID.randomUUID().toString() }
        val existing = entries[targetId]
        val finalEncryptedKey = when {
            cleanKey.isNotEmpty() -> encrypt(cleanKey)
            existing != null && existing.endpoint == cleanUrl -> existing.encryptedKey
            else -> throw IllegalArgumentException("Masukkan API key untuk endpoint ini.")
        }
        val finalPin = certPinSha256.trim().lowercase().replace(":", "").ifBlank {
            if (existing != null && existing.endpoint == cleanUrl) existing.certPinSha256 else ""
        }

        val config = ModelConfig(
            id = targetId,
            name = name.trim().ifBlank { cleanModel }.take(80),
            model = cleanModel,
            endpoint = cleanUrl,
            encryptedKey = finalEncryptedKey,
            certPinSha256 = finalPin
        )
        val wasEmpty = entries.isEmpty()
        entries[targetId] = config
        persist()
        if (wasEmpty) onFirstModelCreated(targetId)
        return config
    }

    fun deleteModel(id: String) {
        entries.remove(id)
        persist()
    }

    private fun persist() {
        val arr = JSONArray()
        entries.values.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("model", it.model)
                    .put("url", it.endpoint)
                    .put("key", it.encryptedKey)
                    .put("pin", it.certPinSha256)
            )
        }
        prefs.edit().putString("models", arr.toString()).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias("api")) {
            return ks.getKey("api", null) as SecretKey
        }
        val gen = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder("api", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM")
                .setEncryptionPaddings("NoPadding")
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.getEncoder().encodeToString(cipher.iv)
        val body = Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8)))
        return "$iv.$body"
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(".")
        if (parts.size != 2) throw IOException("Kunci terenkripsi rusak.")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(128, Base64.getDecoder().decode(parts[0]))
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        return String(cipher.doFinal(Base64.getDecoder().decode(parts[1])), StandardCharsets.UTF_8)
    }

    fun candidatesForRole(settings: BrowserSettings, role: Int): List<ModelConfig> = buildList {
        val all = listAllSelectableModels()
        val byId = all.associateBy { it.id }
        byId[settings.primaryModelFor(role)]?.let { add(it) }
        settings.backupsFor(role).forEach { bId ->
            byId[bId]?.let { candidate ->
                if (none { ex -> ex.id == candidate.id }) add(candidate)
            }
        }
        val primary = settings.primaryModelFor(role)
        if (primary.isBlank() && isEmpty()) all.firstOrNull { LocalModelCatalog.isLocalModelId(it.id) }?.let { add(it) }
        if (firstOrNull()?.endpoint?.endsWith("/browtic/v1/chat/completions") == true) {
            // Shared prompts must not fall through to unrelated providers if Wi-Fi drops.
            while (size > 1) removeAt(lastIndex)
        }
        if (LocalModelCatalog.isLocalModelId(primary) || firstOrNull()?.let { LocalModelCatalog.isLocalModelId(it.id) } == true) {
            removeAll { !LocalModelCatalog.isLocalModelId(it.id) }
        }
    }

    suspend fun testConnection(config: ModelConfig): ConnectionTestResult = withContext(Dispatchers.IO) {
        if (LocalModelCatalog.isLocalModelId(config.id)) {
            val ok = localEngine?.isDownloaded(config.id) == true
            val caps = ModelCapabilitiesRegistry.inferCapabilities(config).copy(available = ok)
            return@withContext ConnectionTestResult(
                ok = ok,
                latencyMs = 0L,
                message = if (ok) "Model offline siap digunakan." else "Model offline belum diunduh.",
                capabilities = caps
            )
        }
        val start = System.currentTimeMillis()
        try {
            val apiKey = decrypt(config.encryptedKey)
            val isShared = config.endpoint.endsWith("/browtic/v1/chat/completions")
            val probeUrl = if (isShared) {
                config.endpoint.removeSuffix("/chat/completions") + "/capabilities"
            } else {
                config.endpoint.substringBefore("/chat/completions").trimEnd('/') + "/models"
            }
            val conn = (URL(probeUrl).openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 6_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $apiKey")
                SharedAiClient.applyPinIfNeeded(this, config.certPinSha256)
            }
            try {
                val code = conn.responseCode
                val latency = System.currentTimeMillis() - start
                if (code != 200) {
                    val errClass = AiErrorClass.fromHttpStatus(code)
                    return@withContext ConnectionTestResult(false, latency, errClass.userMessage, errorClass = errClass)
                }
                val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
                val json = runCatching { JSONObject(body) }.getOrNull()
                val discovered = buildList {
                    json?.optJSONArray("models")?.let { arr ->
                        for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                    json?.optJSONArray("data")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.distinct().take(25)
                val caps = ModelCapabilitiesRegistry.inferCapabilities(config).copy(
                    supportsVision = json?.optBoolean("vision", ModelCapabilitiesRegistry.inferCapabilities(config).supportsVision)
                        ?: ModelCapabilitiesRegistry.inferCapabilities(config).supportsVision,
                    maxContextTokens = json?.optInt("maxContext", ModelCapabilitiesRegistry.inferCapabilities(config).maxContextTokens)
                        ?: ModelCapabilitiesRegistry.inferCapabilities(config).maxContextTokens,
                    lastLatencyMs = latency,
                    available = true
                )
                ModelCapabilitiesRegistry.record(config.id, caps)
                ConnectionTestResult(
                    ok = true,
                    latencyMs = latency,
                    message = if (isShared) "Laptop terhubung (${latency} ms)." else "Koneksi berhasil (${latency} ms).",
                    capabilities = caps,
                    discoveredModels = discovered
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Throwable) {
            ConnectionTestResult(
                ok = false,
                latencyMs = System.currentTimeMillis() - start,
                message = "Gagal terhubung: ${e.message?.take(80) ?: "kesalahan jaringan"}",
                errorClass = AiErrorClass.NETWORK
            )
        }
    }

    suspend fun discoverModels(endpoint: String, plainApiKey: String, certPinSha256: String = ""): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(isValidHttpsEndpoint(endpoint.trim())) { "Endpoint HTTPS tidak valid." }
                val clean = endpoint.trim()
                val probeUrl = if (clean.endsWith("/browtic/v1/chat/completions")) {
                    clean.removeSuffix("/chat/completions") + "/capabilities"
                } else {
                    clean.substringBefore("/chat/completions").trimEnd('/') + "/models"
                }
                val conn = (URL(probeUrl).openConnection() as HttpsURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 6_000
                    readTimeout = 8_000
                    requestMethod = "GET"
                    if (plainApiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${plainApiKey.trim()}")
                    SharedAiClient.applyPinIfNeeded(this, certPinSha256)
                }
                try {
                    val code = conn.responseCode
                    if (code != 200) throw IOException(AiErrorClass.fromHttpStatus(code).userMessage)
                    val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
                    val json = JSONObject(body)
                    val ids = buildList {
                        json.optJSONArray("models")?.let { arr ->
                            for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                        json.optJSONArray("data")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    }.distinct().take(40)
                    if (ids.isEmpty()) throw IOException("Server tidak mengembalikan daftar model.")
                    ids
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun chatCompletion(
        candidates: List<ModelConfig>,
        messages: List<ChatMessage>,
        temperature: Double = 0.2,
        maxOutputTokens: Int = 384,
        allowThinking: Boolean = false,
        onPartialText: ((String) -> Unit)? = null,
        onTelemetry: ((AiCallTelemetry) -> Unit)? = null
    ): String {
        if (candidates.isEmpty()) throw IOException("Belum ada model AI (cloud atau offline). Buka Setelan → Agentic AI.")
        var lastError = "Layanan AI tidak merespons."
        for ((index, model) in candidates.withIndex()) {
            val roleTag = if (index == 0) "Utama" else "Cadangan $index"
            val shortName = model.name.removeSuffix(" (Offline)").take(26)
            onTelemetry?.invoke(
                AiCallTelemetry(
                    modelName = shortName,
                    roleTag = roleTag,
                    stage = if (index == 0) "Menganalisis…" else "Pindah ke $roleTag…"
                )
            )
            try {
                if (LocalModelCatalog.isLocalModelId(model.id)) {
                    val local = localEngine ?: throw RetryableAiException("Engine offline tidak tersedia.")
                    val sys = messages.firstOrNull { it.role == "system" }?.content.orEmpty()
                    val user = messages.filter { it.role != "system" }.joinToString("\n\n") { it.content }
                    return local.generate(
                        modelId = model.id,
                        systemPrompt = sys,
                        userPrompt = user,
                        temperature = temperature,
                        maxOutputTokens = maxOutputTokens,
                        allowThinking = allowThinking,
                        onPartialText = onPartialText,
                        onTelemetry = { tok, tps, ms, stage ->
                            onTelemetry?.invoke(AiCallTelemetry(shortName, roleTag, tok, tps, ms, stage))
                        }
                    )
                }
                return LocalLlmEngine.stripThinkingTags(
                    callSingleModel(model, roleTag, shortName, messages, temperature, onPartialText, onTelemetry)
                )
            } catch (e: FatalAiException) {
                // Auth/permission/bad-request on this endpoint: never retry identically,
                // only try another candidate if it uses a different endpoint.
                lastError = e.message ?: lastError
                val curHost = runCatching { URI(model.endpoint).host }.getOrNull()
                val nextSame = candidates.getOrNull(index + 1)?.let { runCatching { URI(it.endpoint).host }.getOrNull() } == curHost
                if (nextSame || index == candidates.lastIndex) throw IOException(lastError)
            } catch (e: RetryableAiException) {
                lastError = e.message ?: lastError
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e.message ?: lastError
            }
            if (index < candidates.lastIndex) {
                onTelemetry?.invoke(
                    AiCallTelemetry(shortName, roleTag, stage = "Gagal → Cadangan ${index + 1}")
                )
            }
        }
        throw IOException(lastError)
    }

    private class RetryableAiException(message: String) : IOException(message)
    private class FatalAiException(message: String) : IOException(message)

    private suspend fun callSingleModel(
        config: ModelConfig,
        roleTag: String,
        shortName: String,
        messages: List<ChatMessage>,
        temperature: Double,
        onPartialText: ((String) -> Unit)?,
        onTelemetry: ((AiCallTelemetry) -> Unit)?
    ): String = withContext(Dispatchers.IO) {
        val apiKey = decrypt(config.encryptedKey)
        val wantStream = onPartialText != null || onTelemetry != null
        val payload = JSONObject().apply {
            put("model", config.model)
            put("temperature", temperature)
            if (wantStream) put("stream", true)
            val msgArray = JSONArray()
            messages.forEach { msg ->
                if (msg.imageBase64Jpeg != null) {
                    val contentArr = JSONArray()
                        .put(JSONObject().put("type", "text").put("text", msg.content))
                        .put(
                            JSONObject()
                                .put("type", "image_url")
                                .put(
                                    "image_url",
                                    JSONObject().put("url", "data:image/jpeg;base64,${msg.imageBase64Jpeg}")
                                )
                        )
                    msgArray.put(JSONObject().put("role", msg.role).put("content", contentArr))
                } else {
                    msgArray.put(JSONObject().put("role", msg.role).put("content", msg.content))
                }
            }
            put("messages", msgArray)
        }.toString().toByteArray(StandardCharsets.UTF_8)

        val startWall = System.currentTimeMillis()
        var gotFirst = false
        coroutineScope {
            val waitTicker = launch {
                while (isActive && !gotFirst) {
                    onTelemetry?.invoke(AiCallTelemetry(shortName, roleTag, elapsedMs = System.currentTimeMillis() - startWall, stage = "Menunggu respons…"))
                    delay(500L)
                }
            }
            try {
                val conn = (URL(config.endpoint).openConnection() as HttpsURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 45_000
                    doOutput = true
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Connection", "keep-alive")
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    SharedAiClient.applyPinIfNeeded(this, config.certPinSha256)
                }

                suspendCancellableCoroutine<String> { cont ->
                    val resumed = AtomicBoolean(false)
                    cont.invokeOnCancellation {
                        Thread { runCatching { conn.disconnect() } }.start()
                    }
                    try {
                        conn.outputStream.use { it.write(payload) }
                        val code = conn.responseCode
                        if (code != 200) {
                            val errText = runCatching {
                                conn.errorStream?.let { BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).readText() }
                            }.getOrNull()?.take(200).orEmpty()
                            val errClass = AiErrorClass.fromHttpStatus(code)
                            val msg = "${config.name} · ${errClass.userMessage}" + if (errText.isNotBlank()) " ($errText)" else ""
                            if (errClass.allowFailover) {
                                throw RetryableAiException(msg)
                            }
                            throw FatalAiException(msg)
                        }

                        val contentType = conn.contentType.orEmpty().lowercase()
                        val reader = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8))
                        val firstLine = reader.readLine() ?: throw RetryableAiException("${config.name} mengembalikan jawaban kosong.")

                        if (contentType.contains("text/event-stream") || firstLine.startsWith("data:")) {
                            // Live SSE streaming parser (OpenAI-compatible)
                            val sb = StringBuilder()
                            var chunks = 0
                            var firstMs = 0L
                            var lastEmit = 0L
                            var lastTel = 0L

                            fun handleLine(rawLine: String) {
                                if (!rawLine.startsWith("data:")) return
                                val data = rawLine.removePrefix("data:").trim()
                                if (data.isEmpty() || data == "[DONE]") return
                                val obj = runCatching { JSONObject(data) }.getOrNull() ?: return
                                val delta = obj.optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("delta")
                                    ?.optString("content", "")
                                    .orEmpty()
                                if (delta.isNotEmpty()) {
                                    val now = System.currentTimeMillis()
                                    if (!gotFirst) {
                                        gotFirst = true
                                        firstMs = now
                                    }
                                    chunks++
                                    sb.append(delta)
                                    val estTok = maxOf(chunks, sb.length / 4)
                                    val tps = estTok / (((now - firstMs).coerceAtLeast(100L)) / 1000.0)
                                    if (onTelemetry != null && now - lastTel >= 150L) {
                                        lastTel = now
                                        onTelemetry(AiCallTelemetry(shortName, roleTag, estTok, tps, now - startWall, "Menjawab…"))
                                    }
                                    if (onPartialText != null && now - lastEmit >= 90L) {
                                        lastEmit = now
                                        onPartialText(LocalLlmEngine.stripThinkingTags(sb.toString()))
                                    }
                                }
                            }

                            handleLine(firstLine)
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                if (sb.length > 500_000) break
                                handleLine(line!!)
                            }
                            reader.close()
                            val now = System.currentTimeMillis()
                            val estTok = maxOf(chunks, sb.length / 4)
                            if (gotFirst) {
                                val tps = estTok / (((now - firstMs).coerceAtLeast(100L)) / 1000.0)
                                onTelemetry?.invoke(AiCallTelemetry(shortName, roleTag, estTok, tps, now - startWall, "Selesai"))
                            }
                            val content = sb.toString().trim()
                            if (content.isEmpty()) throw RetryableAiException("${config.name} mengembalikan jawaban kosong.")
                            if (resumed.compareAndSet(false, true) && cont.isActive) cont.resume(content)
                        } else {
                            // Standard non-streaming JSON response
                            val sb = StringBuilder(firstLine).append('\n')
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                sb.append(line).append('\n')
                                if (sb.length > 2_000_000) break
                            }
                            reader.close()
                            val root = JSONObject(sb.toString())
                            val content = root.getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .optString("content", "")
                                .trim()
                            if (content.isEmpty() || content == "null") {
                                throw RetryableAiException("${config.name} mengembalikan jawaban kosong.")
                            }
                            gotFirst = true
                            val elapsed = (System.currentTimeMillis() - startWall).coerceAtLeast(100L)
                            val tokens = root.optJSONObject("usage")?.optInt("completion_tokens", 0)
                                ?.takeIf { it > 0 } ?: maxOf(1, content.length / 4)
                            onTelemetry?.invoke(AiCallTelemetry(shortName, roleTag, tokens, tokens / (elapsed / 1000.0), elapsed, "Selesai"))
                            if (resumed.compareAndSet(false, true) && cont.isActive) cont.resume(content)
                        }
                    } catch (e: RetryableAiException) {
                        if (resumed.compareAndSet(false, true) && cont.isActive) cont.resumeWithException(e)
                    } catch (e: IOException) {
                        if (resumed.compareAndSet(false, true) && cont.isActive) {
                            cont.resumeWithException(RetryableAiException("Gagal terhubung ke ${config.name}: ${e.message}"))
                        }
                    } catch (e: Throwable) {
                        if (resumed.compareAndSet(false, true) && cont.isActive) cont.resumeWithException(e)
                    } finally {
                        runCatching { conn.disconnect() }
                    }
                }
            } finally {
                gotFirst = true
                waitTicker.cancel()
            }
        }
    }

    companion object {
        fun isValidHttpsEndpoint(raw: String): Boolean = try {
            val u = URI(raw)
            u.scheme == "https" && !u.host.isNullOrBlank() && u.rawUserInfo == null && !raw.contains('?') && !raw.contains('#')
        } catch (_: Exception) {
            false
        }
    }
}
