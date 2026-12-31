package id.browtic.mobile.data

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class LocalModelSpec(
    val id: String,
    val name: String,
    val sizeLabel: String,
    val badge: String,
    val description: String,
    val downloadUrl: String,
    val fileName: String,
    val recommendedFor8Gb: Boolean = true
)

data class LocalDownloadProgress(
    val modelId: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBps: Long
)

data class LocalModelsUiState(
    val downloadedIds: Set<String> = emptySet(),
    val activeDownload: LocalDownloadProgress? = null,
    val loadedModelId: String? = null,
    val activeBackend: String = "",
    val lastError: String? = null
)

object LocalModelCatalog {
    const val LOCAL_ID_PREFIX = "local:"
    const val CUSTOM_IMPORT_ID = "custom-imported"

    val models: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "qwen3-0.6b",
            name = "Qwen 3 0.6B (INT4)",
            sizeLabel = "328 MB",
            badge = "Tercepat · Pixel 7",
            description = "Paling cepat dan hemat RAM di Tensor G2.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            fileName = "qwen3-0.6b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "qwen35-0.8b",
            name = "Qwen 3.5 0.8B (GPU Fast)",
            sizeLabel = "848 MB",
            badge = "Cepat & Ringan",
            description = "Prefill cepat pada GPU Android dengan kualitas seimbang.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/main/Qwen3.5-0.8B_int8_fast_prefill_gpu_composite_v0200.litertlm",
            fileName = "qwen35-0.8b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "qwen3-1.7b",
            name = "Qwen 3 1.7B (INT4)",
            sizeLabel = "932 MB",
            badge = "Rekomendasi Pixel 7",
            description = "Cepat di GPU/CPU dengan pemahaman Bahasa Indonesia yang baik.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            fileName = "qwen3-1.7b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "qwen35-2b",
            name = "Qwen 3.5 2B (FP16 GPU)",
            sizeLabel = "1,90 GB",
            badge = "Seimbang · Akurat",
            description = "Pilihan terbaik untuk format JSON agen dan soal umum.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3.5-2B/resolve/main/Qwen3.5-2B_int8_fp16_gpu_composite_v0200.litertlm",
            fileName = "qwen35-2b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "deepseek-r1-1.5b",
            name = "DeepSeek R1 Qwen 1.5B",
            sizeLabel = "1,71 GB",
            badge = "Penalaran / Soal",
            description = "Cocok untuk logika, matematika, dan soal koding.",
            downloadUrl = "https://huggingface.co/litert-community/DeepSeek-R1-Distill-Qwen-1.5B/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm",
            fileName = "deepseek-r1-1.5b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "gemma4-e2b",
            name = "Gemma 4 E2B IT (GPU)",
            sizeLabel = "2,22 GB",
            badge = "Google Next-Gen",
            description = "Model on-device generasi terbaru dari Google.",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-gpu.litertlm",
            fileName = "gemma4-e2b.litertlm",
            recommendedFor8Gb = false
        )
    )

    fun specById(id: String): LocalModelSpec? {
        val clean = id.removePrefix(LOCAL_ID_PREFIX)
        return models.firstOrNull { it.id == clean }
    }

    fun virtualModelId(specId: String): String = "$LOCAL_ID_PREFIX$specId"
    fun isLocalModelId(id: String): Boolean = id.startsWith(LOCAL_ID_PREFIX)
}

/**
 * On-device offline LLM engine powered by Google AI Edge LiteRT-LM.
 * Models are downloaded on-demand into private app storage (never bundled inside the APK).
 */
class LocalLlmEngine(private val context: Context) {
    private val modelsDir = File(context.filesDir, "offline_models").apply { mkdirs() }
    private val cacheDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inferMutex = Mutex()
    private val inferDispatcher = Dispatchers.IO.limitedParallelism(1)

    private var engine: Engine? = null
    private var loadedModelId: String? = null
    private var downloadJob: Job? = null

    @Volatile
    var preferGpu: Boolean = false

    private val _state = MutableStateFlow(LocalModelsUiState(downloadedIds = scanDownloadedIds()))
    val state: StateFlow<LocalModelsUiState> = _state.asStateFlow()

    fun refreshDownloaded() {
        _state.update { it.copy(downloadedIds = scanDownloadedIds()) }
    }

    fun isDownloaded(modelId: String): Boolean {
        val clean = modelId.removePrefix(LocalModelCatalog.LOCAL_ID_PREFIX)
        val f = modelFile(clean)
        return f.exists() && f.length() > 1_000_000L
    }

    fun downloadedModelConfigs(): List<ModelConfig> = scanDownloadedIds().mapNotNull { id ->
        val spec = LocalModelCatalog.specById(id)
        val label = spec?.name ?: when (id) {
            LocalModelCatalog.CUSTOM_IMPORT_ID -> "Model Lokal Impor"
            else -> id.replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
        val size = spec?.sizeLabel ?: formatSize(modelFile(id).length())
        ModelConfig(
            id = LocalModelCatalog.virtualModelId(id),
            name = "$label (Offline)",
            model = "Offline · $size",
            endpoint = "local://litertlm/$id",
            encryptedKey = ""
        )
    }

    fun startDownload(spec: LocalModelSpec, onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        if (downloadJob?.isActive == true) {
            onComplete(false, "Tunggu unduhan model sebelumnya selesai.")
            return
        }
        downloadJob = scope.launch {
            val dest = modelFile(spec.id)
            val tmp = File(modelsDir, "${spec.id}.part")
            var conn: HttpURLConnection? = null
            try {
                _state.update {
                    it.copy(
                        activeDownload = LocalDownloadProgress(spec.id, tmp.takeIf { f -> f.exists() }?.length() ?: 0L, 0L, 0L),
                        lastError = null
                    )
                }

                var currentUrl = spec.downloadUrl
                var existingBytes = if (tmp.exists()) tmp.length() else 0L
                var retried416 = false
                var redirects = 0
                while (redirects < 8) {
                    val u = URL(currentUrl)
                    conn = (u.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 45_000
                        setRequestProperty("User-Agent", "Browtic/0.8.0")
                        if (existingBytes > 0L) setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location") ?: throw IOException("Redirect kosong.")
                        currentUrl = URL(u, loc).toString()
                        conn.disconnect()
                        conn = null
                        redirects++
                        continue
                    }
                    if (code == 200) {
                        existingBytes = 0L
                        break
                    }
                    if (code == 206) break
                    if (code == 416 && !retried416) {
                        retried416 = true
                        tmp.delete()
                        existingBytes = 0L
                        currentUrl = spec.downloadUrl
                        conn.disconnect()
                        conn = null
                        continue
                    }
                    if (code == 401 || code == 403 || code == 404) {
                        tmp.delete()
                        throw IOException("Tautan model tidak tersedia (HTTP $code). Silakan perbarui aplikasi.")
                    }
                    throw IOException("Gagal mengunduh model (HTTP $code)")
                }

                val active = conn ?: throw IOException("Terlalu banyak pengalihan URL.")
                val contentLen = active.contentLengthLong.coerceAtLeast(0L)
                val totalExpected = if (existingBytes > 0L && contentLen > 0L) existingBytes + contentLen else contentLen

                var downloaded = existingBytes
                var lastTime = System.currentTimeMillis()
                var lastBytes = downloaded
                val buf = ByteArray(64 * 1024)

                active.inputStream.use { input ->
                    FileOutputStream(tmp, existingBytes > 0L).use { out ->
                        while (isActive) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            downloaded += n

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastTime
                            if (elapsed >= 350L) {
                                val bps = ((downloaded - lastBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                                lastTime = now
                                lastBytes = downloaded
                                _state.update {
                                    it.copy(activeDownload = LocalDownloadProgress(spec.id, downloaded, totalExpected, bps))
                                }
                            }
                        }
                        out.flush()
                    }
                }
                if (!isActive) throw CancellationException()
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                _state.update {
                    it.copy(downloadedIds = scanDownloadedIds(), activeDownload = null, lastError = null)
                }
                onComplete(true, "${spec.name} siap dipakai secara offline!")
            } catch (_: CancellationException) {
                _state.update { it.copy(activeDownload = null) }
                onComplete(false, "Unduhan dibatalkan.")
            } catch (e: Exception) {
                _state.update { it.copy(activeDownload = null, lastError = e.message) }
                onComplete(false, "Gagal mengunduh: ${e.message ?: "kesalahan jaringan"}")
            } finally {
                runCatching { conn?.disconnect() }
                downloadJob = null
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.update { it.copy(activeDownload = null) }
    }

    fun importModelFromUri(uri: Uri, onComplete: (Boolean, String) -> Unit) {
        scope.launch {
            try {
                val dest = modelFile(LocalModelCatalog.CUSTOM_IMPORT_ID)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: throw IOException("File tidak dapat dibaca.")
                if (dest.length() < 1_000_000L) {
                    dest.delete()
                    throw IOException("File terlalu kecil untuk model LLM.")
                }
                _state.update { it.copy(downloadedIds = scanDownloadedIds(), lastError = null) }
                onComplete(true, "Model lokal berhasil diimpor!")
            } catch (e: Exception) {
                onComplete(false, "Gagal impor: ${e.message}")
            }
        }
    }

    fun deleteModel(modelId: String) {
        val clean = modelId.removePrefix(LocalModelCatalog.LOCAL_ID_PREFIX)
        if (loadedModelId == clean) release()
        modelFile(clean).delete()
        File(modelsDir, "$clean.part").delete()
        _state.update { it.copy(downloadedIds = scanDownloadedIds()) }
    }

    suspend fun generate(
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double = 0.2,
        maxOutputTokens: Int = 384,
        allowThinking: Boolean = false,
        onPartialText: ((String) -> Unit)? = null,
        onTelemetry: ((tokensGenerated: Int, tokensPerSec: Double, elapsedMs: Long, stage: String) -> Unit)? = null
    ): String = withContext(inferDispatcher) {
        inferMutex.withLock {
            val cleanId = modelId.removePrefix(LocalModelCatalog.LOCAL_ID_PREFIX)
            val file = modelFile(cleanId)
            if (!file.exists() || file.length() < 1_000_000L) {
                throw IOException("Model offline belum diunduh. Buka Setelan → Agentic AI → Model offline.")
            }

            val startWall = System.currentTimeMillis()
            var stageLabel = if (engine == null || loadedModelId != cleanId) "Memuat model…" else "Prefill…"
            var gotFirstToken = false
            val tickerJob = launch {
                while (isActive && !gotFirstToken) {
                    onTelemetry?.invoke(0, 0.0, System.currentTimeMillis() - startWall, stageLabel)
                    delay(400L)
                }
            }

            try {
                val activeEngine = ensureEngineLoaded(cleanId, file)
                stageLabel = "Prefill…"

                // Measurable context budgeting in Rust preserving final instructions and code blocks.
                val safeSys = systemPrompt
                val primaryMaxOut = maxOutputTokens.coerceIn(96, 512)
                val primaryUser = id.browtic.mobile.agent.CoreBridge.budgetContext(
                    system = safeSys,
                    goal = "",
                    body = userPrompt,
                    maxContextTokens = 1750,
                    reserveOutputTokens = primaryMaxOut,
                    preserveTailChars = 260
                ).prompt

                suspend fun runAttempt(promptText: String, maxOut: Int): String {
                    val convConfig = ConversationConfig(
                        systemInstruction = Contents.of(safeSys),
                        samplerConfig = SamplerConfig(
                            topK = 24,
                            topP = 0.9,
                            temperature = temperature.coerceIn(0.05, 0.8),
                            seed = 0
                        ),
                        maxOutputToken = maxOut,
                        thinkingConfig = if (allowThinking) {
                            ThinkingConfig(enableThinking = true, thinkingTokenBudget = 128)
                        } else {
                            ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0)
                        }
                    )
                    val conversation = activeEngine.createConversation(convConfig)
                    try {
                        val sb = StringBuilder()
                        var lastEmit = 0L
                        var lastTel = 0L
                        var firstTokenMs = 0L
                        var chunkCount = 0
                        withTimeout(45_000L) {
                            conversation.sendMessageStream(promptText).collect { chunk ->
                                val textParts = chunk.contents.contents
                                    .filterIsInstance<Content.Text>()
                                if (textParts.isNotEmpty()) {
                                    val now = System.currentTimeMillis()
                                    if (!gotFirstToken) {
                                        gotFirstToken = true
                                        firstTokenMs = now
                                    }
                                    chunkCount++
                                    textParts.forEach { sb.append(it.text) }
                                    val estTokens = maxOf(chunkCount, sb.length / 4)
                                    val decodeSec = ((now - firstTokenMs).coerceAtLeast(100L)) / 1000.0
                                    val tps = estTokens / decodeSec
                                    if (onTelemetry != null && now - lastTel >= 150L) {
                                        lastTel = now
                                        onTelemetry(estTokens, tps, now - startWall, "Menjawab…")
                                    }
                                    if (onPartialText != null && now - lastEmit >= 90L) {
                                        val cleaned = stripThinkingTags(sb.toString())
                                        if (cleaned.isNotEmpty()) {
                                            lastEmit = now
                                            onPartialText(cleaned)
                                        }
                                    }
                                }
                            }
                        }
                        val now = System.currentTimeMillis()
                        val estTokens = maxOf(chunkCount, sb.length / 4)
                        if (gotFirstToken) {
                            val decodeSec = ((now - firstTokenMs).coerceAtLeast(100L)) / 1000.0
                            onTelemetry?.invoke(estTokens, estTokens / decodeSec, now - startWall, "Selesai")
                        }
                        val result = stripThinkingTags(sb.toString())
                        if (result.isEmpty()) throw IOException("Model offline mengembalikan jawaban kosong.")
                        return result
                    } catch (e: CancellationException) {
                        runCatching { conversation.cancelProcess() }
                        throw e
                    } finally {
                        runCatching { conversation.close() }
                    }
                }

                try {
                    runAttempt(primaryUser, primaryMaxOut)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    val msg = t.message.orEmpty().lowercase()
                    if (msg.contains("too long") || msg.contains("token") || msg.contains("context")) {
                        throw IOException("Konteks terlalu panjang untuk model lokal. Perlu tinjauan.")
                    } else {
                        if (t is OutOfMemoryError || t is UnsatisfiedLinkError) releaseInternal()
                        throw IOException("Model lokal gagal memproses (${t.message?.take(60) ?: "kesalahan inferensi"}).")
                    }
                }
            } finally {
                gotFirstToken = true
                tickerJob.cancel()
            }
        }
    }

    private fun ensureEngineLoaded(cleanId: String, file: File): Engine {
        if (engine != null && loadedModelId == cleanId) return engine!!
        releaseInternal()

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            if (info.lowMemory || (file.length() > 1_000_000_000L && info.availMem < 700L * 1024L * 1024L)) {
                releaseInternal()
                throw IOException("Memori RAM tidak cukup untuk model ini. Tutup aplikasi lain atau pilih Qwen 3 0.6B.")
            }
            if (info.availMem < 650L * 1024L * 1024L) {
                releaseInternal()
                System.gc()
            }
        }

        val thermalSevere = if (Build.VERSION.SDK_INT >= 29) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            (pm?.currentThermalStatus ?: 0) >= android.os.PowerManager.THERMAL_STATUS_SEVERE
        } else false

        val gpuProbeLock = File(cacheDir, "gpu_probe_${cleanId}.lock")
        val gpuBlocked = File(cacheDir, "gpu_blocked_${cleanId}.flag")
        if (gpuProbeLock.exists()) {
            // Previous GPU initialization crashed natively (SIGSEGV/SIGABRT) — block GPU permanently for this model!
            runCatching { gpuBlocked.createNewFile() }
            runCatching { gpuProbeLock.delete() }
            Log.w("BrowticLocalLLM", "Detected prior native GPU crash for $cleanId; switching to CPU safely.")
        }

        val attempts = buildList<Pair<String, () -> EngineConfig>> {
            if (preferGpu && !thermalSevere && !isEmulator() && !gpuBlocked.exists()) {
                add("GPU" to {
                    EngineConfig(
                        modelPath = file.absolutePath,
                        backend = Backend.GPU(),
                        maxNumTokens = 2048,
                        cacheDir = cacheDir.absolutePath
                    )
                })
            }
            add("CPU (4T)" to {
                EngineConfig(
                    modelPath = file.absolutePath,
                    backend = Backend.CPU(threadCount = 4),
                    maxNumTokens = 2048,
                    cacheDir = cacheDir.absolutePath
                )
            })
            add("CPU" to {
                EngineConfig(
                    modelPath = file.absolutePath,
                    backend = Backend.CPU(),
                    maxNumTokens = 1024
                )
            })
        }
        var lastErr: Throwable? = null
        for ((label, makeConfig) in attempts) {
            val isGpu = label == "GPU"
            if (isGpu) runCatching { gpuProbeLock.createNewFile() }
            try {
                val created = Engine(makeConfig()).also { it.initialize() }
                if (isGpu) runCatching { gpuProbeLock.delete() }
                engine = created
                loadedModelId = cleanId
                _state.update { it.copy(loadedModelId = cleanId, activeBackend = label, lastError = null) }
                return created
            } catch (t: Throwable) {
                if (isGpu) runCatching { gpuProbeLock.delete() }
                Log.w("BrowticLocalLLM", "Backend $label init failed for $cleanId", t)
                lastErr = t
            }
        }
        throw IOException("Gagal memuat model offline (${lastErr?.message?.take(60) ?: "memori tidak cukup"}). Coba model Qwen 3 0.6B.")
    }

    private fun isEmulator(): Boolean {
        val fp = Build.FINGERPRINT.orEmpty().lowercase()
        val hw = Build.HARDWARE.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        return fp.contains("generic") || fp.contains("emulator") || fp.contains("emu64") ||
            hw.contains("goldfish") || hw.contains("ranchu") || model.contains("sdk_gphone")
    }

    fun release() {
        scope.launch(inferDispatcher) {
            inferMutex.withLock { releaseInternal() }
        }
    }

    private fun releaseInternal() {
        runCatching { engine?.close() }
        engine = null
        loadedModelId = null
        _state.update { it.copy(loadedModelId = null, activeBackend = "") }
    }

    private fun modelFile(cleanId: String): File = File(modelsDir, "$cleanId.litertlm")

    private fun scanDownloadedIds(): Set<String> =
        modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".litertlm") && it.length() > 1_000_000L }
            ?.map { it.name.removeSuffix(".litertlm") }
            ?.toSet()
            ?: emptySet()

    companion object {
        fun stripThinkingTags(raw: String): String {
            val noComplete = raw.replace(Regex("(?is)<think>.*?</think>"), "")
            val openIdx = noComplete.indexOf("<think>", ignoreCase = true)
            val cleaned = if (openIdx >= 0) noComplete.substring(0, openIdx) else noComplete
            return cleaned.trim()
        }

        fun formatSize(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) "%.2f GB".format(gb) else "${(bytes / (1024L * 1024L)).coerceAtLeast(1)} MB"
        }
    }
}
