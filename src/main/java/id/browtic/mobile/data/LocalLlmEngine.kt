package id.browtic.mobile.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
            id = "gemma3-1b",
            name = "Gemma 3 1B IT",
            sizeLabel = "557 MB",
            badge = "Sangat cepat · Pixel 7",
            description = "Paling ringan dan dingin di Tensor G2. Cocok untuk autopilot klik, ringkasan cepat, dan chat offline.",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
            fileName = "gemma3-1b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "qwen35-2b",
            name = "Qwen 3.5 2B",
            sizeLabel = "1,95 GB",
            badge = "Rekomendasi Pixel 7",
            description = "Seimbang terbaik untuk Bahasa Indonesia, format JSON agen, dan soal umum/koding ringan offline.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3.5-2B/resolve/main/Qwen3.5-2B_int8_gpu_composite_v0200.litertlm",
            fileName = "qwen35-2b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "deepseek-r1-1.5b",
            name = "DeepSeek R1 Qwen 1.5B",
            sizeLabel = "1,6 GB",
            badge = "Penalaran / Thinking",
            description = "Model reasoning kompak yang berpikir bertahap sebelum menjawab soal logika & matematika.",
            downloadUrl = "https://huggingface.co/litert-community/DeepSeek-R1-Distill-Qwen-1.5B/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm",
            fileName = "deepseek-r1-1.5b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "gemma4-e2b",
            name = "Gemma 4 E2B IT",
            sizeLabel = "1,92 GB",
            badge = "Google Next-Gen",
            description = "Generasi terbaru Gemma on-device untuk perangkat Android modern dengan efisiensi daya tinggi.",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-web.litertlm",
            fileName = "gemma4-e2b.litertlm",
            recommendedFor8Gb = true
        ),
        LocalModelSpec(
            id = "qwen35-4b",
            name = "Qwen 3.5 4B (INT4)",
            sizeLabel = "2,29 GB",
            badge = "RAM ketat di 8 GB",
            description = "Penalaran & koding lebih tajam. Tutup tab tidak terpakai saat dipakai di Pixel 7 (8 GB RAM).",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3.5-4B/resolve/main/Qwen3.5-4B_mixed_int4_fp16_gpu_composite_v0200.litertlm",
            fileName = "qwen35-4b.litertlm",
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inferMutex = Mutex()
    private val inferDispatcher = Dispatchers.IO.limitedParallelism(1)

    private var engine: Engine? = null
    private var loadedModelId: String? = null
    private var downloadJob: Job? = null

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
        val label = spec?.name ?: "Model Lokal Impor"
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
                var redirects = 0
                while (redirects < 8) {
                    val u = URL(currentUrl)
                    conn = (u.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 45_000
                        setRequestProperty("User-Agent", "Browtic/0.6.0")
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
        userPrompt: String
    ): String = withContext(inferDispatcher) {
        inferMutex.withLock {
            val cleanId = modelId.removePrefix(LocalModelCatalog.LOCAL_ID_PREFIX)
            val file = modelFile(cleanId)
            if (!file.exists() || file.length() < 1_000_000L) {
                throw IOException("Model offline belum diunduh. Buka Setelan → Agentic AI → Model Offline.")
            }

            val activeEngine = ensureEngineLoaded(cleanId, file)
            val convConfig = ConversationConfig(
                systemInstruction = Contents.of(systemPrompt.take(1800))
            )
            val conversation = activeEngine.createConversation(convConfig)
            try {
                val sb = StringBuilder()
                conversation.sendMessageStream(userPrompt.take(4500)).collect { chunk ->
                    val textParts = chunk.contents.contents
                        .filterIsInstance<com.google.ai.edge.litertlm.Content.Text>()
                    if (textParts.isNotEmpty()) {
                        textParts.forEach { sb.append(it.text) }
                    } else {
                        sb.append(chunk.toString())
                    }
                }
                val result = sb.toString().trim()
                if (result.isEmpty()) throw IOException("Model offline mengembalikan jawaban kosong.")
                result
            } finally {
                runCatching { conversation.close() }
            }
        }
    }

    private fun ensureEngineLoaded(cleanId: String, file: File): Engine {
        if (engine != null && loadedModelId == cleanId) return engine!!
        releaseInternal()

        // Try GPU backend first (Tensor G2 Mali-G710 friendly), fallback safely to CPU!
        val attempts = listOf(
            "GPU" to { EngineConfig(modelPath = file.absolutePath, backend = Backend.GPU(), maxNumTokens = 2048) },
            "CPU" to { EngineConfig(modelPath = file.absolutePath, backend = Backend.CPU(), maxNumTokens = 2048) }
        )
        var lastErr: Throwable? = null
        for ((label, makeConfig) in attempts) {
            try {
                val created = Engine(makeConfig()).also { it.initialize() }
                engine = created
                loadedModelId = cleanId
                _state.update { it.copy(loadedModelId = cleanId, activeBackend = label, lastError = null) }
                return created
            } catch (t: Throwable) {
                Log.w("BrowticLocalLLM", "Backend $label init failed for $cleanId", t)
                lastErr = t
            }
        }
        throw IOException("Gagal memuat model offline (${lastErr?.message ?: "memori tidak cukup"}). Coba model lebih kecil (Gemma 3 1B).")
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
        fun formatSize(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) "%.2f GB".format(gb) else "${(bytes / (1024L * 1024L)).coerceAtLeast(1)} MB"
        }
    }
}
