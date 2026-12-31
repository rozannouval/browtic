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
    val encryptedKey: String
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
                    encryptedKey = o.optString("key")
                )
            }
        }
    }

    fun listModels(): List<ModelConfig> = entries.values.toList()

    fun get(id: String): ModelConfig? = entries[id]

    fun hasModelForRole(settings: BrowserSettings, role: Int): Boolean {
        val primaryId = settings.primaryModelFor(role)
        val backupIds = settings.backupsFor(role)
        if (entries.containsKey(primaryId) || backupIds.any { entries.containsKey(it) }) return true
        val local = localEngine
        if (local != null) {
            if (LocalModelCatalog.isLocalModelId(primaryId) && local.isDownloaded(primaryId)) return true
            if (backupIds.any { LocalModelCatalog.isLocalModelId(it) && local.isDownloaded(it) }) return true
            if (local.downloadedModelConfigs().isNotEmpty()) return true
        }
        return entries.isNotEmpty()
    }

    fun listAllSelectableModels(): List<ModelConfig> =
        listModels() + (localEngine?.downloadedModelConfigs().orEmpty())

    fun saveModel(
        id: String,
        name: String,
        endpoint: String,
        modelId: String,
        plainApiKey: String,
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

        val config = ModelConfig(
            id = targetId,
            name = name.trim().ifBlank { cleanModel }.take(80),
            model = cleanModel,
            endpoint = cleanUrl,
            encryptedKey = finalEncryptedKey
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
        // Fallback smoothly to any other configured cloud or downloaded offline model
        if (isEmpty()) all.firstOrNull()?.let { add(it) }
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
                            val msg = "${config.name} · HTTP $code" + if (errText.isNotBlank()) " ($errText)" else ""
                            if (code in setOf(402, 404, 408, 429) || code >= 500) {
                                throw RetryableAiException(msg)
                            }
                            throw IOException(msg)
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
