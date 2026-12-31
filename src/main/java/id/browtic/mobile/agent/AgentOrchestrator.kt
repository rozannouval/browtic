package id.browtic.mobile.agent

import android.content.Context
import android.net.Uri
import android.webkit.WebView
import id.browtic.mobile.browser.BrowserController
import id.browtic.mobile.browser.BrowserTab
import id.browtic.mobile.browser.TabAgentBadge
import id.browtic.mobile.data.AiCallTelemetry
import id.browtic.mobile.data.ChatMessage
import id.browtic.mobile.service.BrowticForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import id.browtic.mobile.data.LocalModelCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class AgentOrchestrator(
    private val context: Context,
    private val browser: BrowserController,
    private val onRequestOpenSettingsAgent: () -> Unit,
    private val onRequestOpenResults: () -> Unit
) {
    private val errHandler = CoroutineExceptionHandler { _, t ->
        android.util.Log.e("BrowticAgent", "Caught unhandled agent error", t)
        browser.showToast("Tugas AI dihentikan: ${t.message?.take(60) ?: "kesalahan sistem"}")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + errHandler)
    private val jobs = ConcurrentHashMap<Int, Job>()
    private val activeRunIds = ConcurrentHashMap<Int, String>()
    private val corrections = mutableMapOf<Int, (String) -> Unit>()
    private val confirmedRoutes = mutableMapOf<Pair<String, String>, String>()
    private val resumeSignals = ConcurrentHashMap<Int, CompletableDeferred<String?>>()
    private val checkpointStore = AgentCheckpointStore(
        java.io.File(context.filesDir, "agent_checkpoints"),
        browser.isIncognito
    )
    private val domScript by lazy { browser.readAsset("agent_dom.js") }

    private val _state = MutableStateFlow(
        AgentUiState(
            detectedLanguageHint = browser.state.value.settings.preferredLanguage.ifBlank { "Indonesia" },
            pendingCheckpoints = checkpointStore.list(browser.state.value.profile)
        )
    )
    val state: StateFlow<AgentUiState> = _state.asStateFlow()

    init {
        browser.onAgentForgetTab = { tabId -> stopTab(tabId, silent = true) }
        BrowticForegroundService.onStopAiRequested = { stopAll() }
    }

    fun refreshCheckpoints() {
        _state.update { it.copy(pendingCheckpoints = checkpointStore.list(browser.state.value.profile)) }
    }

    fun dismissCheckpoint(runId: String) {
        checkpointStore.remove(browser.state.value.profile, runId)
        refreshCheckpoints()
    }

    fun resumeCheckpoint(runId: String) {
        if (browser.isIncognito) return
        val profile = browser.state.value.profile
        val restored = checkpointStore.restore(profile, runId) ?: return
        checkpointStore.remove(profile, runId)
        refreshCheckpoints()
        val tab = browser.getTabById(restored.tabId) ?: browser.getActiveTab() ?: return
        if (restored.intent == "SOLVE_QUIZ") {
            startSolveQuiz(tab.id, restored.goal.ifBlank { "Lanjutkan soal kosong." })
        } else {
            startAutopilot(tab.id, restored.goal)
        }
    }

    /** Automatically learns the user's language/style from every prompt. */
    private fun learnUserLanguage(prompt: String): String {
        val lower = prompt.lowercase(Locale.ROOT)
        val enWords = Regex("\\b(the|and|what|please|summarize|find|search|download|open|solve|explain|how|why|write|answer|quiz|page|this)\\b").findAll(lower).count()
        val idWords = Regex("\\b(yang|dan|tolong|ringkas|carikan|cari|buka|unduh|kerjakan|jawab|soal|halaman|ini|saya|aku|gimana|apa|buatkan|dengan|untuk|di)\\b").findAll(lower).count()
        val detected = when {
            enWords > idWords + 1 -> "English"
            idWords > 0 -> "Indonesia"
            else -> _state.value.detectedLanguageHint.ifBlank { "Indonesia" }
        }
        if (detected != _state.value.detectedLanguageHint) {
            _state.update { it.copy(detectedLanguageHint = detected) }
            browser.updateSettings { it.copy(preferredLanguage = detected) }
        }
        return detected
    }

    fun submitPrompt(prompt: String, targetTabId: Int = browser.state.value.activeTabId, backup: String? = null, navigationOnly: Boolean = false) {
        if (browser.isIncognito) {
            browser.showToast("Mode AI dinonaktifkan di tab samaran.")
            return
        }
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        learnUserLanguage(clean)

        val tab = browser.getTabById(targetTabId) ?: return
        if (corrections.containsKey(tab.id)) {
            resumeWithUserReply(tab.id, clean)
            return
        }
        val direct = AgentActionParser.directAddress(clean)
        if (direct != null && BrowserController.isSafeWebUrl(direct)) {
            startAutopilot(tab.id, clean, backup)
            return
        }
        val cls = if (navigationOnly) PromptClassification(AgentTaskKind.AUTOPILOT, true, "Navigasi di tab aktif")
            else AgentActionParser.routePrompt(clean, tab.url.isNotEmpty(), browser.state.value.settings.autopilotMode.id == "TURBO")
        val isDemo = cls.kind != AgentTaskKind.AUTOPILOT && cls.kind != AgentTaskKind.MULTI_RESEARCH && tab.url.startsWith("https://demo.invalid/")
        val role = roleFor(cls.kind)

        if (!isDemo && !browser.modelStore.hasModelForRole(browser.state.value.settings, role)) {
            browser.showToast("Tambahkan model & API key terlebih dahulu.")
            onRequestOpenSettingsAgent()
            return
        }

        val runner: () -> Unit = {
            when (cls.kind) {
                AgentTaskKind.AUTOPILOT -> startAutopilot(tab.id, clean, backup)
                AgentTaskKind.SUMMARIZE -> startSummarize(tab.id, clean)
                AgentTaskKind.SOLVE_QUIZ -> startSolveQuiz(tab.id, clean)
                AgentTaskKind.MULTI_RESEARCH -> startMultiTabResearch(clean)
                AgentTaskKind.CHAT -> {
                    onRequestOpenResults()
                    sendChatFollowUp(clean)
                }
            }
        }

        val mode = browser.state.value.settings.autopilotMode
        if (isDemo || AgentActionParser.shouldExecuteImmediately(mode.id, cls.isClear)) {
            runner()
        } else {
            _state.update {
                it.copy(
                    pendingApproval = PendingAutopilotApproval(
                        prompt = clean,
                        summary = cls.explanation,
                        kind = cls.kind,
                        onApprove = {
                            dismissApproval()
                            runner()
                        }
                    )
                )
            }
        }
    }

    /** Conversational Gemini-style follow-up directly inside the Hasil AI chat screen. */
    fun sendChatFollowUp(userText: String) {
        val clean = userText.trim()
        if (clean.isEmpty()) return
        val lang = learnUserLanguage(clean)
        if (!browser.modelStore.hasModelForRole(browser.state.value.settings, 1)) {
            browser.showToast("Tambahkan model AI terlebih dahulu.")
            onRequestOpenSettingsAgent()
            return
        }
        appendUserMessage(clean, AgentTaskKind.CHAT)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.CHAT, "Berpikir…")
        val tab = browser.getActiveTab()

        scope.launch {
            try {
                val recent = _state.value.chatMessages
                    .filter { !it.isWorking && it.id != assistantId }
                    .takeLast(8)
                    .map { ChatMessage(if (it.role == ChatRole.USER) "user" else "assistant", it.text.take(1800)) }
                val pageHint = if (tab != null && tab.url.isNotEmpty()) {
                    "\nKonteks tab aktif: ${tab.title} (${tab.url})"
                } else ""
                val candidates = browser.modelStore.candidatesForRole(browser.state.value.settings, 1)
                val isOffline = candidates.firstOrNull()?.let { LocalModelCatalog.isLocalModelId(it.id) } == true
                val reply = browser.modelStore.chatCompletion(
                    candidates,
                    listOf(
                        ChatMessage("system", AgentWorkflows.chatSystemPrompt(lang, pageHint))
                    ) + recent,
                    temperature = if (isOffline) 0.25 else 0.35,
                    maxOutputTokens = 448,
                    allowThinking = false,
                    onPartialText = { partial ->
                        updateAssistantMessage(assistantId, partial, emptyList(), working = true)
                    },
                    onTelemetry = { tel ->
                        if (_state.value.chatMessages.any { it.id == assistantId && it.isWorking && it.text.endsWith("…") }) {
                            val sec = "%.1f dtk".format(tel.elapsedMs / 1000.0)
                            val label = if (tel.tokensPerSec > 0) "${tel.modelName} (${tel.roleTag}) · %.1f tok/s…".format(tel.tokensPerSec)
                            else "${tel.modelName} (${tel.roleTag}) · ${tel.stage} $sec…"
                            updateAssistantMessage(assistantId, label, emptyList(), working = true)
                        }
                    }
                )
                updateAssistantMessage(assistantId, reply, tab?.url?.takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList(), working = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                updateAssistantMessage(assistantId, "Gagal membalas: ${e.message ?: "periksa koneksi & model AI."}", emptyList(), working = false)
            }
        }
    }

    fun dismissApproval() = _state.update { it.copy(pendingApproval = null) }
    fun dismissSummarySheet() = _state.update { it.copy(activeSummarySheet = null) }
    fun setHudMode(mode: AgentHudMode) = _state.update { it.copy(hudMode = mode) }
    fun clearReports() = _state.update { it.copy(reports = emptyList(), chatMessages = emptyList(), activeSummarySheet = null) }

    fun startSummarize(tabId: Int = browser.state.value.activeTabId, instruction: String = "Ringkas halaman ini.") {
        if (jobs[tabId]?.isActive == true) {
            browser.showToast("Selesaikan tugas di tab ini dahulu.")
            return
        }
        if (browser.isIncognito) {
            browser.showToast("Mode AI dinonaktifkan di tab samaran.")
            return
        }
        val tab = browser.getTabById(tabId) ?: return
        if (tab.url.isEmpty()) {
            browser.showToast("Buka halaman web terlebih dahulu untuk diringkas.")
            return
        }
        val lang = learnUserLanguage(instruction)
        val isDemo = tab.url.startsWith("https://demo.invalid/")
        if (!isDemo && !browser.modelStore.hasModelForRole(browser.state.value.settings, 1)) {
            browser.showToast("Tambahkan model AI terlebih dahulu.")
            onRequestOpenSettingsAgent()
            return
        }
        stopTab(tabId, silent = true)
        appendUserMessage(instruction, AgentTaskKind.SUMMARIZE)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.SUMMARIZE, "Membaca halaman…")

        val job = scope.launch {
            try {
                updateSession(tabId, tab.title, AgentTaskKind.SUMMARIZE, "Membaca isi halaman…", 1, 2)
                val doc = evalDom(tab, "extract", JSONObject())
                val blocker = doc?.optJSONObject("blocker")
                if (blocker != null) {
                    val msg = blocker.optString("message")
                    updateAssistantMessage(assistantId, msg, emptyList(), working = false)
                    browser.showToast(msg)
                    return@launch
                }
                val text = CoreBridge.sanitizeUntrusted(doc?.optString("text", "").orEmpty().trim()).text
                if (text.isEmpty()) {
                    updateAssistantMessage(assistantId, "Konten teks halaman tidak ditemukan.", emptyList(), working = false)
                    return@launch
                }
                updateSession(tabId, tab.title, AgentTaskKind.SUMMARIZE, "Menyusun ringkasan…", 2, 2)
                val summary = if (isDemo) {
                    "## Ringkasan Utama\nHalaman demo Browtic berisi latihan soal pilihan ganda dan isian teks lokal tanpa API key.\n\n### Poin Penting\n- Soal 1 menanyakan ibu kota Jepang (Tokyo).\n- Soal 2 menanyakan hasil 12 × 3 (36)."
                } else {
                    val candidates = browser.modelStore.candidatesForRole(browser.state.value.settings, 1)
                    val isOffline = candidates.firstOrNull()?.let { LocalModelCatalog.isLocalModelId(it.id) } == true
                    val sys = AgentWorkflows.summarizeSystemPrompt(lang, isOffline)
                    val budgeted = CoreBridge.budgetContext(
                        system = sys,
                        goal = "$instruction (${tab.title})",
                        body = text,
                        maxContextTokens = if (isOffline) 1600 else 6000,
                        reserveOutputTokens = 448,
                        preserveTailChars = 260
                    )
                    browser.modelStore.chatCompletion(
                        candidates,
                        listOf(
                            ChatMessage("system", sys),
                            ChatMessage("user", budgeted.prompt)
                        ),
                        temperature = 0.25,
                        maxOutputTokens = 448,
                        allowThinking = false,
                        onTelemetry = { tel -> updateSessionTelemetry(tabId, tel) }
                    )
                }
                updateAssistantMessage(assistantId, summary, listOf(tab.url), working = false)
                val report = AgentReport(UUID.randomUUID().toString(), tab.title.ifBlank { tab.url }, summary, listOf(tab.url))
                addReport(report)
                _state.update { it.copy(activeSummarySheet = report) }
                postAiDone("Ringkasan siap: ${tab.title}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val err = "Gagal meringkas: ${e.message ?: "kesalahan jaringan"}"
                updateAssistantMessage(assistantId, err, emptyList(), working = false)
                browser.showToast(err)
            } finally {
                clearSession(tabId)
            }
        }
        jobs[tabId] = job
    }

    suspend fun hasQuestions(tabId: Int): Boolean {
        if (browser.isIncognito) return false
        val tab = browser.getTabById(tabId) ?: return false
        return evalDom(tab, "detect_questions", JSONObject())?.optBoolean("found") == true
    }

    fun quizProvider(): String {
        val config = browser.modelStore.candidatesForRole(browser.state.value.settings, 2).firstOrNull()
            ?: return "Pilih model"
        return when {
            LocalModelCatalog.isLocalModelId(config.id) -> "Lokal"
            config.endpoint.endsWith("/browtic/v1/chat/completions") -> "Laptop · ${config.name}"
            else -> "Cloud · ${config.name}"
        }
    }

    fun startSolveQuiz(
        tabId: Int = browser.state.value.activeTabId,
        instruction: String = "Kerjakan soal kosong sesuai cakupan.",
        options: QuizOptions = QuizOptions()
    ) {
        if (jobs[tabId]?.isActive == true) return
        if (browser.isIncognito) {
            browser.showToast("Mode AI dinonaktifkan di tab samaran.")
            return
        }
        val tab = browser.getTabById(tabId) ?: return
        if (tab.url.isEmpty()) {
            browser.showToast("Buka halaman soal terlebih dahulu.")
            return
        }
        val lang = learnUserLanguage(instruction)
        val isDemo = tab.url.startsWith("https://demo.invalid/")
        if (!isDemo && !browser.modelStore.hasModelForRole(browser.state.value.settings, 2)) {
            browser.showToast("Tambahkan model AI terlebih dahulu.")
            onRequestOpenSettingsAgent()
            return
        }
        stopTab(tabId, silent = true)
        val settings = browser.state.value.settings
        val runId = "quiz-${UUID.randomUUID().toString().take(8)}"
        val profile = browser.state.value.profile
        CoreBridge.startTask(
            runId = runId,
            tabId = tabId,
            profileId = profile,
            goal = instruction,
            intent = "SOLVE_QUIZ",
            mode = browser.state.value.settings.autopilotMode.id,
            maxSteps = settings.maxQuizPages,
            targetCount = options.limit ?: 0,
            incognito = browser.isIncognito
        )
        activeRunIds[tabId] = runId
        appendUserMessage(instruction, AgentTaskKind.SOLVE_QUIZ)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.SOLVE_QUIZ, "Memindai semua soal di halaman…")

        val candidates = browser.modelStore.candidatesForRole(settings, 2)
        val local = candidates.firstOrNull()?.let { LocalModelCatalog.isLocalModelId(it.id) } == true
        val origin = Uri.parse(tab.url).let { it.scheme to it.encodedAuthority }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            suspend fun guard() {
                if (_state.value.sessions[tabId]?.isPaused == true) awaitResume(tabId)
                val here = Uri.parse(tab.url)
                check(tab.alive && !browser.isIncognito && origin == (here.scheme to here.encodedAuthority))
            }
            suspend fun dom(action: String, payload: JSONObject): JSONObject? {
                guard()
                return evalDom(tab, action, payload)
            }
            suspend fun solve(batch: List<JSONObject>): JSONArray {
                guard()
                val q = batch.first()
                if (isDemo) {
                    val answer = JSONObject().put("id", q.getInt("id"))
                    if (q.getString("question").contains("Jepang", true)) answer.put("choices", JSONArray().put(2))
                    else answer.put("text", "36")
                    return JSONArray().put(answer)
                }
                val hasMedia = q.optBoolean("hasMedia")
                val routed = id.browtic.mobile.data.ModelCapabilitiesRegistry.selectForTask(
                    candidates = candidates,
                    requiresVision = hasMedia,
                    isComplex = batch.any { it.optBoolean("hasCode") }
                )
                val prompt = AgentWorkflows.quizSolverSystemPrompt(lang, batch.any { it.optBoolean("hasCode") }, local)
                val data = batch.map { item ->
                    JSONObject().apply {
                        for (field in listOf("id", "question", "type", "options")) {
                            val rawVal = item.get(field)
                            if (field == "question" && rawVal is String) {
                                put(field, CoreBridge.sanitizeUntrusted(rawVal).text)
                            } else {
                                put(field, rawVal)
                            }
                        }
                    }
                }
                val budgeted = CoreBridge.budgetContext(
                    system = prompt,
                    goal = instruction,
                    body = JSONArray(data).toString(),
                    maxContextTokens = if (local) 1600 else 6000,
                    reserveOutputTokens = if (local) 256 else 1200,
                    preserveTailChars = 320
                )
                val messages = mutableListOf(
                    ChatMessage("system", prompt),
                    ChatMessage("user", budgeted.prompt)
                )
                if (hasMedia) {
                    if (local) throw QuizReview("Gambar memerlukan model visual")
                    val images = dom("question_media", JSONObject().put("id", q.getInt("id")))
                        ?.optJSONArray("images")?.objects().orEmpty()
                    if (images.isEmpty() || images.size != q.getJSONArray("media").length()) throw QuizReview("Gambar belum terbaca")
                    images.forEach { img ->
                        messages.add(ChatMessage("user", "${q.getInt("id")} · ${img.getString("owner")}", img.getString("jpeg")))
                    }
                }
                val raw = browser.modelStore.chatCompletion(
                    routed.ifEmpty { candidates.take(1) },
                    messages,
                    temperature = 0.0,
                    maxOutputTokens = if (local) 256 else 1500,
                    onTelemetry = { updateSessionTelemetry(tabId, it) }
                )
                val parsed = CoreBridge.validateQuizAnswers(batch, rawOutput = raw)
                return JSONArray(parsed.valid).also { arr ->
                    parsed.skippedIds.forEach { id -> arr.put(JSONObject().put("id", id).put("skip", true)) }
                }
            }
            val run = QuizRun(options, settings.maxQuizPages, settings.autoFillQuiz, local, ::dom, ::solve) { status, page ->
                updateSession(tabId, tab.title, AgentTaskKind.SOLVE_QUIZ, status, page, settings.maxQuizPages, runId = runId)
            }
            try {
                val reason = try {
                    withTimeoutOrNull(600_000L) { run.execute() } ?: "Batas waktu tercapai."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    "Sesi atau halaman berubah. Periksa isian."
                }
                val rep = run.completionReport()
                CoreBridge.finishTask(
                    runId = runId,
                    verifiedCount = rep.verifiedFilled,
                    targetCount = rep.totalTarget,
                    skippedCount = rep.skippedManual,
                    failedCount = rep.failed,
                    reason = reason
                )
                checkpointStore.remove(profile, runId)
                refreshCheckpoints()
                val summary = "${rep.status.label} · ${run.summary()}"
                val statsLine = "Terdeteksi ${rep.totalDetected} · Target ${rep.totalTarget} · Dilewati manual ${rep.skippedManual} · Gagal ${rep.failed} · Tinjau ${rep.needsReview}"
                val detail = "$reason\n$statsLine\n${run.report()}\nCatatan: verifikasi memastikan isi tersimpan di halaman, bukan kebenaran jawaban. Tinjau sebelum mengirim sendiri."
                updateAssistantMessage(assistantId, "$summary\n$detail", emptyList(), working = false)
                addReport(AgentReport(UUID.randomUUID().toString(), summary, detail, emptyList()))
                browser.showToast("$summary · $reason")
                postAiDone(summary)
            } catch (e: CancellationException) {
                CoreBridge.cancelTask(runId)
                checkpointStore.save(profile, runId)
                refreshCheckpoints()
                updateAssistantMessage(assistantId, "Dihentikan · ${run.summary()}", emptyList(), working = false)
                throw e
            } finally {
                if (jobs[tabId] === coroutineContext[Job]) clearSession(tabId)
            }
        }
        jobs[tabId] = job
        job.start()
    }

    fun startAutopilot(tabId: Int, goal: String, backup: String? = null) {
        val tab = browser.getTabById(tabId) ?: return
        if (browser.isIncognito || jobs[tabId]?.isActive == true) return
        val lang = learnUserLanguage(goal)
        stopTab(tabId, silent = true)
        appendUserMessage(goal, AgentTaskKind.AUTOPILOT)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.AUTOPILOT, "Memulai autopilot…")
        val settings = browser.state.value.settings
        val maxSteps = settings.maxAgentSteps

        val runId = "nav-${UUID.randomUUID().toString().take(8)}"
        val profileForRun = browser.state.value.profile
        CoreBridge.startTask(
            runId = runId,
            tabId = tabId,
            profileId = profileForRun,
            goal = goal,
            intent = "NAVIGATE",
            mode = settings.autopilotMode.id,
            maxSteps = maxSteps,
            incognito = browser.isIncognito
        )
        activeRunIds[tabId] = runId

        val job = scope.launch(start = CoroutineStart.LAZY) {
            val logs = mutableListOf<AgentStepLog>()
            val userInstructions = mutableListOf<String>()
            val clickedIds = mutableSetOf<Int>()
            var typedSearch = false
            var invalidReplies = 0
            var inference: Job? = null
            val run = NavigationRun()
            val deterministic = CoreBridge.resolveGoal(goal)
            var triedFallback = false
            var direct = AgentActionParser.directAddress(goal) ?: deterministic.url.takeIf { deterministic.resolved }
            val initial = Domains.preferred(goal) ?: deterministic.url.takeIf { deterministic.resolved }
            val profile = profileForRun
            var lastSig = ""
            var repeatCount = 0

            suspend fun perform(payload: JSONObject) {
                if (_state.value.sessions[tabId]?.isPaused == true) {
                    awaitResume(tabId)
                    return
                }
                val result = evalDom(tab, "act", payload)
                if (result?.optBoolean("ok") != true) {
                    logs.add(AgentStepLog(logs.size, "Periksa ulang", "Elemen berubah atau aksi ditolak"))
                    repeatCount++
                    return
                }
                if (payload.optString("type") == "click" || payload.optBoolean("submit")) {
                    for (attempt in 0..6) {
                        delay(75)
                        if (tab.isLoading || evalDom(tab, "changed", result)?.optBoolean("changed") == true) break
                    }
                }
            }

            fun open(url: String) {
                val host = Domains.host(url) ?: return
                typedSearch = false
                clickedIds.clear()
                repeatCount = 0
                lastSig = ""
                updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, "Membuka $host", logs.size, maxSteps)
                logs.add(AgentStepLog(logs.size, "Navigasi", "Buka $host"))
                browser.loadUrlInTab(tab, url)
            }

            fun consumeReply(reply: String?) {
                if (reply.isNullOrBlank()) return
                val old = Domains.host(tab.url)
                val replacement = Domains.replacement(reply, old)
                val obsolete = inference
                if (replacement != null) {
                    run.correct(replacement, old)
                    CoreBridge.correctTask(runId, reply)
                    if (direct != null) direct = replacement
                    userInstructions.clear()
                    logs.clear()
                    invalidReplies = 0
                    tab.webView?.stopLoading()
                    open(replacement)
                } else {
                    run.revise()
                    CoreBridge.correctTask(runId, reply)
                    userInstructions.add(reply)
                    if (Domains.changeRequested(reply) && Regex("(?i)domain|situs|website").containsMatchIn(reply)) {
                        tab.loadProblem = LoadProblem.UNREACHABLE
                    }
                }
                obsolete?.cancel()
            }

            suspend fun pause(reason: String): String? {
                pauseForUser(tabId, reason)
                return awaitResume(tabId)
            }

            suspend fun recover(problem: LoadProblem) {
                val host = Domains.host(tab.url) ?: return
                val revision = run.revision
                val key = profile to host
                val offline = problem == LoadProblem.UNREACHABLE && runCatching {
                    context.getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork == null
                }.getOrDefault(false)
                val cause = if (offline) LoadProblem.OFFLINE else problem
                val failureClass = when (cause) {
                    LoadProblem.UNREACHABLE -> "dns"
                    LoadProblem.MISSING -> "http_404"
                    LoadProblem.TLS -> "tls"
                    LoadProblem.OFFLINE -> "offline"
                    LoadProblem.EMPTY -> "empty"
                    LoadProblem.MANUAL -> "http_403"
                }
                val qRes = CoreBridge.markHostFailure(profile, host, failureClass)
                if (cause == LoadProblem.MISSING && !triedFallback && deterministic.fallbackUrl.isNotBlank()) {
                    triedFallback = true
                    direct = deterministic.fallbackUrl
                    open(deterministic.fallbackUrl)
                    return
                }
                if (qRes.quarantined) {
                    CoreBridge.invalidateRoute(profile, host)
                }
                if (cause == LoadProblem.TLS) {
                    pause("Masalah sertifikat TLS di $host. Koneksi dibatalkan demi keamanan Anda.")
                    return
                }
                val decision = run.failure(host, cause)
                if (decision == NavigationRun.ROOT && direct != null) {
                    pause("Halaman tidak ditemukan di $host. Berikan alamat lengkap yang baru atau buka manual.")
                    return
                }
                if (decision == NavigationRun.ROOT) {
                    open("https://$host")
                    return
                }
                if (decision == NavigationRun.ALTERNATE) {
                    confirmedRoutes.entries.removeAll { it.key.first == profile && Domains.host(it.value) == host }
                    val trusted = listOfNotNull(backup, confirmedRoutes[key]).firstOrNull {
                        Domains.host(it) != host && run.allows(it)
                    }
                    if (trusted != null) {
                        run.correct(trusted, host)
                        open(trusted)
                        return
                    }
                    val brand = Domains.brand(host)
                    if (brand != null && (initial == null || goal.contains(brand, true)) &&
                        !Regex("""(?i)login|masuk|bank|bayar|sandi|password|akun|lms|portal|admin|private""").containsMatchIn(goal)) {
                        updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, "Mencari alamat alternatif untuk $brand", logs.size, maxSteps)
                        val links = discover("$brand situs terbaru").map { it.second }
                        if (revision != run.revision || !tab.alive || _state.value.sessions[tabId]?.isPaused == true) return
                        val candidate = run.alternative(host, links)
                        if (candidate != null) {
                            val reply = pause("$host gagal. Hasil pencarian menyarankan $candidate. Kepemilikan belum terverifikasi. Ketuk Lanjutkan untuk membuka atau ketik alamat lain.")
                            if (revision != run.revision) return
                            if (reply.isNullOrBlank()) {
                                run.correct(candidate, host)
                                open(candidate)
                            } else consumeReply(reply)
                            return
                        }
                    }
                }
                if (revision != run.revision) return
                val reply = pause("${cause.label} di $host. Ketik domain pengganti atau buka halaman secara manual lalu lanjutkan.")
                if (revision != run.revision) return
                if (reply != null) consumeReply(reply)
            }

            try {
                tab.suppressHistory = true
                tab.navigationAllowed = run::allows
                corrections[tabId] = { consumeReply(it) }
                updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, "Menemukan tujuan", 0, maxSteps, runId = runId)
                val cached = CoreBridge.lookupRoute(profile, Domains.host(tab.url).orEmpty(), goal)
                    ?.takeIf { !CoreBridge.isHostQuarantined(profile, Domains.host(it).orEmpty()) }
                val destination = cached ?: direct ?: initial
                if (destination != null) {
                    open(destination)
                } else if (tab.url.isEmpty()) {
                    val revision = run.revision
                    val resolved = resolveTargetUrlSilently(goal)
                    if (run.revision == revision && _state.value.sessions[tabId]?.isPaused != true) {
                        val start = resolved ?: buildFastInitialUrl(goal)
                        open(confirmedRoutes[profile to Domains.host(start)] ?: start)
                    }
                }
                var step = 0
                var missing = 0
                var lastEpoch = -1L
                var turns = 0
                while (step < maxSteps && ++turns <= maxSteps * 3 + 6) {
                    if (!tab.alive) break
                    if (_state.value.sessions[tabId]?.isPaused == true) {
                        consumeReply(awaitResume(tabId))
                        continue
                    }
                    val revision = run.revision
                    awaitDomInteractive(tab, 5500)
                    if (revision != run.revision || _state.value.sessions[tabId]?.isPaused == true) continue
                    val observedUrl = tab.url
                    val epoch = tab.navigationEpoch
                    if (epoch != lastEpoch) {
                        clickedIds.clear()
                        typedSearch = false
                        lastEpoch = epoch
                    }
                    val problem = tab.loadProblem ?: when {
                        tab.isLoading && tab.progress < 45 -> LoadProblem.UNREACHABLE
                        !run.allows(observedUrl) -> LoadProblem.MANUAL
                        else -> null
                    }
                    if (problem != null) {
                        recover(problem)
                        continue
                    }
                    val obs = evalDom(tab, "observe", JSONObject())
                    if (obs?.optBoolean("networkError") == true) {
                        if (revision == run.revision && epoch == tab.navigationEpoch) recover(LoadProblem.UNREACHABLE)
                        continue
                    }
                    if (revision != run.revision || epoch != tab.navigationEpoch || tab.loadProblem != null) continue
                    if (obs == null || Domains.host(obs.optString("url")) != Domains.host(observedUrl) ||
                        (obs.optString("text").isBlank() && obs.optJSONArray("elements")?.length() == 0)) {
                        if (++missing >= 3) {
                            missing = 0
                            recover(LoadProblem.MANUAL)
                        } else delay(250)
                        continue
                    }
                    missing = 0
                    val blocker = obs.optJSONObject("blocker")
                    if (blocker != null) {
                        pauseForUser(tabId, blocker.optString("message", "Diperlukan interaksi manual."))
                        consumeReply(awaitResume(tabId))
                        continue
                    }

                    if (browser.downloadStore.pending.value != null) {
                        val file = browser.downloadStore.pending.value?.fileName.orEmpty()
                        val msg = "Tautan unduhan **$file** ditemukan di `${tab.url}`. Konfirmasi dialog unduhan di layar untuk mulai mengunduh."
                        updateAssistantMessage(assistantId, msg, listOf(tab.url), working = false)
                        postAiDone("Unduhan siap dikonfirmasi: $file")
                        break
                    }

                    val currentHost = Domains.host(observedUrl) ?: continue
                    val originalHost = initial?.let(Domains::host)
                    if (currentHost == run.preferredHost && originalHost != null && Domains.compatible(originalHost, currentHost)) {
                        confirmedRoutes[profile to originalHost] = "https://$currentHost"
                    }
                    val requested = direct
                    if (requested != null && currentHost == (run.preferredHost ?: Domains.host(requested))) {
                        val verified = if (deterministic.resolved && run.preferredHost == null) {
                            CoreBridge.verifyDestination(
                                url = observedUrl,
                                title = obs.optString("title"),
                                text = obs.optString("text"),
                                expectedHost = deterministic.expectedHost,
                                expectedTokens = deterministic.expectedTokens,
                                expectedVersion = deterministic.expectedVersion
                            ).verified
                        } else {
                            run.preferredHost != null || Uri.parse(requested).path.orEmpty().trimEnd('/') ==
                                Uri.parse(observedUrl).path.orEmpty().trimEnd('/')
                        }
                        if (verified) {
                            CoreBridge.cacheRoute(profile, "", goal, observedUrl)
                            CoreBridge.finishTask(runId, 1, 1)
                            checkpointStore.remove(profile, runId)
                            refreshCheckpoints()
                            val msg = "Halaman $currentHost terverifikasi."
                            updateAssistantMessage(assistantId, msg, listOf(obs.optString("url")), working = false)
                            browser.showToast(msg)
                            break
                        } else if (!triedFallback && deterministic.fallbackUrl.isNotBlank()) {
                            triedFallback = true
                            direct = deterministic.fallbackUrl
                            open(deterministic.fallbackUrl)
                            continue
                        }
                    }
                    if (requested != null) {
                        consumeReply(pause("Alamat tujuan berubah di $currentHost. Periksa halaman atau masukkan alamat pengganti."))
                        continue
                    }
                    step++
                    updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, "Langkah $step · Menganalisis", step, maxSteps)
                    if (obs.optBoolean("editing")) {
                        pause("Anda sedang mengetik. Selesaikan ketikan, ketuk di luar kolom lalu lanjutkan.")
                        step--
                        continue
                    }
                    val task = run.preferredHost?.let { Domains.replaceGoal(goal, it) } ?: goal
                    val fast = if (userInstructions.isEmpty() && repeatCount == 0) {
                        AgentActionParser.tryFastPathAutopilotAction(task, obs, clickedIds, typedSearch)
                    } else null
                    val taskSnap = CoreBridge.bumpRevision(runId)
                    val parsed = if (fast != null) {
                        updateSessionTelemetry(tabId, AiCallTelemetry("Aksi cepat", "0 ms", stage = "Langsung"))
                        fast
                    } else {
                        val reply = supervisorScope {
                            val pending = async {
                                askNextAutopilotAction(tabId, task, lang, obs, logs,
                                    userInstructions + listOfNotNull(run.hint().takeIf { it.isNotBlank() }), repeatCount)
                            }
                            inference = pending
                            try {
                                pending.await()
                            } catch (e: Exception) {
                                if (run.revision != revision) "" else throw e
                            } finally {
                                inference = null
                            }
                        }
                        if (run.revision != revision || epoch != tab.navigationEpoch || tab.loadProblem != null || _state.value.sessions[tabId]?.isPaused == true) continue
                        if (taskSnap != null && !CoreBridge.commitResult(runId, taskSnap.first, taskSnap.second, step = step)) continue
                        val p = AgentActionParser.parseAction(reply)
                        if (p == null) {
                            if (++invalidReplies >= 2) {
                                pauseForUser(tabId, "Model tidak memberi aksi yang valid. Beri arahan atau lanjutkan manual.")
                                consumeReply(awaitResume(tabId))
                                invalidReplies = 0
                            }
                            continue
                        }
                        invalidReplies = 0
                        p
                    }
                    checkpointStore.save(profile, runId)

                    if (tab.url != observedUrl || epoch != tab.navigationEpoch || revision != run.revision || tab.loadProblem != null || _state.value.sessions[tabId]?.isPaused == true) continue
                    if (fast == null) {
                        val editing = evalDom(tab, "editing", JSONObject()) ?: continue
                        if (tab.url != observedUrl || epoch != tab.navigationEpoch || revision != run.revision ||
                            tab.loadProblem != null || _state.value.sessions[tabId]?.isPaused == true) continue
                        if (editing.optBoolean("editing")) {
                            pause("Anda sedang mengetik. Selesaikan ketikan, ketuk di luar kolom lalu lanjutkan.")
                            continue
                        }
                    }
                    val link = when (parsed) {
                        is ParsedAgentAction.Navigate -> parsed.url
                        is ParsedAgentAction.Click -> obs.optJSONArray("elements")?.objects()
                            ?.find { it.optInt("id") == parsed.id }?.optString("href")?.takeIf { it.isNotBlank() }
                        else -> null
                    }
                    if (link != null && !run.allows(link)) {
                        repeatCount++
                        if (run.rejectAgain()) {
                            consumeReply(pause("Agen mengusulkan domain yang sudah ditolak. Beri alamat baru atau lanjutkan di sini."))
                            run.resume()
                        }
                        continue
                    }
                    val sig = NavigationSignature.of(parsed, obs, observedUrl)
                    if (sig == lastSig) repeatCount++ else { repeatCount = 0; lastSig = sig }
                    if (!run.checkpoint(sig)) {
                        consumeReply(pause("Tidak ada kemajuan. Ketik alamat baru untuk melanjutkan tugas yang sama."))
                        run.resume()
                        repeatCount = 0
                        continue
                    }
                    run.accepted()

                    when (parsed) {
                        is ParsedAgentAction.Navigate -> {
                            if (!BrowserController.isSafeWebUrl(parsed.url) || Uri.parse(parsed.url).userInfo != null) continue
                            val lbl = "Membuka ${Uri.parse(parsed.url).host}"
                            updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, lbl, step, maxSteps)
                            logs.add(AgentStepLog(step, parsed.thought, lbl))
                            browser.loadUrlInTab(tab, parsed.url)
                            awaitDomInteractive(tab, 4000)
                        }
                        is ParsedAgentAction.Click -> {
                            clickedIds.add(parsed.id)
                            val lbl = "Klik ${parsed.label.ifBlank { "#${parsed.id}" }}"
                            updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, lbl, step, maxSteps)
                            logs.add(AgentStepLog(step, parsed.thought, lbl))
                            perform(JSONObject().put("type", "click").put("id", parsed.id).put("sameTab", true))
                            if (browser.downloadStore.pending.value != null) {
                                val file = browser.downloadStore.pending.value?.fileName.orEmpty()
                                updateAssistantMessage(assistantId, "Berhasil! Tautan unduhan **$file** siap dikonfirmasi di layar.", listOf(tab.url), working = false)
                                postAiDone("Unduhan ditemukan: $file")
                                break
                            }
                        }
                        is ParsedAgentAction.TypeText -> {
                            typedSearch = true
                            val lbl = "Mengetik pada kolom #${parsed.id}"
                            updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, lbl, step, maxSteps)
                            logs.add(AgentStepLog(step, parsed.thought, lbl))
                            perform(JSONObject().put("type", "type").put("id", parsed.id).put("text", parsed.text).put("submit", parsed.submit))
                        }
                        is ParsedAgentAction.SelectOption -> {
                            perform(JSONObject().put("type", "select").put("id", parsed.id).put("value", parsed.value))
                        }
                        is ParsedAgentAction.Scroll -> {
                            perform(JSONObject().put("type", "scroll").put("direction", parsed.direction))
                        }
                        is ParsedAgentAction.GoBack -> {
                            tab.webView?.goBack()
                            delay(100)
                            awaitDomInteractive(tab, 2500)
                        }
                        is ParsedAgentAction.Wait -> delay(parsed.ms.coerceAtMost(2000L))
                        is ParsedAgentAction.SpawnTabs -> {
                            clearSession(tabId)
                            runParallelResearchTargets(goal, lang, parsed.tabs, assistantId)
                            return@launch
                        }
                        is ParsedAgentAction.Extract -> {
                            val ext = evalDom(tab, "extract", JSONObject())
                            logs.add(AgentStepLog(step, parsed.thought, "extract ${ext?.optString("title")}"))
                        }
                        is ParsedAgentAction.AskUser -> {
                            pauseForUser(tabId, parsed.reason)
                            consumeReply(awaitResume(tabId))
                        }
                        is ParsedAgentAction.Done -> {
                            evalDom(tab, "clear_visuals", JSONObject())
                            updateAssistantMessage(assistantId, parsed.summary, listOf(tab.url), working = false)
                            addReport(AgentReport(UUID.randomUUID().toString(), goal.take(40), parsed.summary, listOf(tab.url)))
                            browser.showToast(parsed.summary.take(80))
                            postAiDone("Tugas selesai: ${goal.take(36)}")
                            break
                        }
                    }
                    updateAssistantMessage(assistantId, logs.takeLast(3).joinToString("\n") { "• ${it.actionLabel}" }, listOf(tab.url), working = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val err = "Autopilot berhenti: ${e.message ?: "kesalahan jaringan"}"
                updateAssistantMessage(assistantId, err, tab.url.takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList(), working = false)
                browser.showToast(err)
            } finally {
                if (jobs[tabId] === coroutineContext[Job] || jobs[tabId] == null) {
                    tab.suppressHistory = false
                    tab.navigationAllowed = null
                    corrections.remove(tabId)
                }
                CoreBridge.finishTask(runId, if (_state.value.chatMessages.any { it.id == assistantId && !it.isWorking }) 1 else 0, 1)
                checkpointStore.remove(profile, runId)
                refreshCheckpoints()
                run.close()
                if (_state.value.chatMessages.any { it.id == assistantId && it.isWorking }) {
                    updateAssistantMessage(assistantId, "Navigasi berhenti sebelum tujuan terverifikasi.", emptyList(), working = false)
                }
                if (jobs[tabId] === coroutineContext[Job]) {
                    runCatching { evalDom(tab, "clear_visuals", JSONObject()) }
                    if (jobs[tabId] === coroutineContext[Job]) clearSession(tabId)
                }
            }
        }
        jobs[tabId] = job
        job.start()
    }

    fun startMultiTabResearch(goal: String) {
        val lang = learnUserLanguage(goal)
        val count = browser.state.value.settings.maxConcurrentAgents.coerceIn(2, 5)
        appendUserMessage(goal, AgentTaskKind.MULTI_RESEARCH)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.MULTI_RESEARCH, "Menyiapkan $count tab riset paralel…")
        val enc = Uri.encode(goal)
        val defaultTargets = listOf(
            SpawnTabSpec("Google Scholar", "https://scholar.google.com/scholar?q=$enc", goal),
            SpawnTabSpec("Semantic Scholar", "https://www.semanticscholar.org/search?q=$enc", goal),
            SpawnTabSpec("arXiv", "https://arxiv.org/search/?query=$enc&searchtype=all", goal),
            SpawnTabSpec("DOAJ", "https://doaj.org/search/articles?source=%7B%22query%22%3A%7B%22query_string%22%3A%7B%22query%22%3A%22$enc%22%7D%7D%7D", goal),
            SpawnTabSpec("Garuda", "https://garuda.kemdikbud.go.id/documents?q=$enc", goal)
        ).take(count)
        // Jump straight to parallel tabs in 0ms instead of stalling on an extra planning call!
        runParallelResearchTargets(goal, lang, defaultTargets, assistantId)
    }

    private fun runParallelResearchTargets(goal: String, lang: String, targets: List<SpawnTabSpec>, assistantId: String) {
        val watch = browser.state.value.settings.watchAgent
        val workerTabs = targets.mapIndexed { idx, spec ->
            val tab = browser.addTab(spec.url, group = "Riset AI", select = watch && idx == 0)
            updateSession(tab.id, spec.title, AgentTaskKind.MULTI_RESEARCH, "Membuka ${spec.title}…", 1, 3)
            tab to spec
        }

        scope.launch {
            val findings = workerTabs.map { (tab, spec) ->
                async {
                    try {
                        awaitDomInteractive(tab, 5000)
                        delay(450)
                        updateSession(tab.id, spec.title, AgentTaskKind.MULTI_RESEARCH, "Mengekstrak referensi…", 2, 3)
                        val obs = evalDom(tab, "observe", JSONObject())
                        val ext = evalDom(tab, "extract", JSONObject())
                        val text = ext?.optString("text", "").orEmpty().take(4000)
                        val linksText = obs?.optJSONArray("elements")?.let { els ->
                            (0 until els.length()).mapNotNull { i ->
                                val e = els.optJSONObject(i) ?: return@mapNotNull null
                                val h = e.optString("href")
                                val t = e.optString("text")
                                if (h.startsWith("https://") && t.length > 18 && !h.contains("accounts.google")) "- [$t]($h)" else null
                            }.distinct().take(6).joinToString("\n")
                        }.orEmpty()
                        Triple(spec.title, tab.url, "Sumber: ${tab.url}\nTautan:\n$linksText\nCuplikan:\n${text.take(2200)}")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Triple(spec.title, tab.url, "Gagal membaca ${spec.title}: ${e.message}")
                    } finally {
                        clearSession(tab.id)
                    }
                }
            }.awaitAll()

            val combined = findings.joinToString("\n\n---\n\n") { it.third }
            val candidates = browser.modelStore.candidatesForRole(browser.state.value.settings, 1)
            val isOffline = candidates.firstOrNull()?.let { LocalModelCatalog.isLocalModelId(it.id) } == true
            val synthesized = runCatching {
                browser.modelStore.chatCompletion(
                    candidates,
                    listOf(
                        ChatMessage("system", AgentWorkflows.researchSynthesisSystemPrompt(lang, isOffline)),
                        ChatMessage("user", "Topik: $goal\n\nData ${findings.size} tab:\n${combined.take(if (isOffline) 3200 else 14000)}")
                    ),
                    temperature = 0.2,
                    maxOutputTokens = 448,
                    allowThinking = false
                )
            }.getOrElse { "## Referensi dari ${findings.size} tab\n\n$combined" }

            updateAssistantMessage(assistantId, synthesized, findings.map { it.second }, working = false)
            val report = AgentReport(UUID.randomUUID().toString(), "Riset · ${goal.take(36)}", synthesized, findings.map { it.second })
            addReport(report)
            postAiDone("Riset paralel selesai (${findings.size} tab)")
            browser.showToast("Riset selesai! Ketuk Chat & Hasil AI.")
        }
    }

    private suspend fun resolveTargetUrlSilently(goal: String): String? {
        Domains.preferred(goal)?.let { return it }
        return AgentActionParser.pickBestSilentTarget(goal, discover(goal))
    }

    private suspend fun discover(goal: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val query = goal.replace(Regex("""(?i)\b(buka|download|unduh|di web|tolong|saya|aku)\b"""), " ").trim()
        val searchResult = runCatching {
            val endpoint = "https://html.duckduckgo.com/html/?q=${Uri.encode(query.ifBlank { goal })}"
            val conn = (java.net.URL(endpoint).openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                connectTimeout = 3_500
                readTimeout = 3_500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                        val sb = StringBuilder()
                        val buf = CharArray(8192)
                        while (sb.length < 220_000) {
                            val n = r.read(buf)
                            if (n <= 0) break
                            sb.append(buf, 0, n)
                        }
                        sb.toString()
                    }
                    AgentActionParser.extractDuckDuckGoTargets(html)
                } else emptyList()
            } finally {
                conn.disconnect()
            }
        }
        searchResult.getOrDefault(emptyList())
    }

    private fun buildFastInitialUrl(goal: String): String {
        val urlMatch = Regex("https://\\S+").find(goal)
        if (urlMatch != null) return urlMatch.value.trimEnd('.', ',')
        val lower = goal.lowercase(Locale.ROOT)
        if (lower.contains("otakudesu")) {
            val cleaned = goal.replace(Regex("(?i)\\b(download|unduh|di web|di|web|anime)\\b"), " ").trim()
            return browser.state.value.settings.buildSearchUrl("otakudesu $cleaned")
        }
        return browser.state.value.settings.buildSearchUrl(goal)
    }

    private suspend fun askNextAutopilotAction(
        tabId: Int,
        goal: String,
        lang: String,
        obs: JSONObject,
        logs: List<AgentStepLog>,
        userInstructions: List<String>,
        repeatCount: Int
    ): String {
        val candidates = browser.modelStore.candidatesForRole(browser.state.value.settings, 0)
        val isOffline = candidates.firstOrNull()?.let { LocalModelCatalog.isLocalModelId(it.id) } == true
        val histText = logs.takeLast(if (isOffline) 3 else 5).joinToString("; ") { "${it.step}:${it.actionLabel.take(28)}" }
        val userFollowUp = if (userInstructions.isNotEmpty()) {
            "\nUser reply: " + userInstructions.takeLast(2).joinToString(" | ") { it.take(120) }
        } else ""
        val warn = if (repeatCount > 0) "\nWARN: last action repeated $repeatCount x, pick another ID." else ""
        val sys = AgentWorkflows.autopilotSystemPrompt(lang, isOffline)
        val rawCompactDom = AgentActionParser.buildCompactDomContext(goal, obs, isOffline)
        val sanitizedDom = CoreBridge.sanitizeUntrusted(rawCompactDom).text
        val budgeted = CoreBridge.budgetContext(
            system = sys,
            goal = goal,
            history = histText,
            body = sanitizedDom + userFollowUp + warn,
            maxContextTokens = if (isOffline) 1600 else 4500,
            reserveOutputTokens = 160,
            preserveTailChars = 220
        )
        return browser.modelStore.chatCompletion(
            candidates,
            listOf(ChatMessage("system", sys), ChatMessage("user", budgeted.prompt)),
            temperature = 0.05,
            maxOutputTokens = 140,
            allowThinking = false,
            onTelemetry = { tel -> updateSessionTelemetry(tabId, tel) }
        )
    }

    private fun salvageAnswers(raw: String): JSONArray {
        val out = JSONArray()
        Regex("""\{[^{}]*"id"\s*:\s*\d+[^{}]*\}""").findAll(raw).forEach { m ->
            runCatching { out.put(JSONObject(m.value)) }
        }
        return out
    }

    /** Event-driven DOM readiness wait backed by WebViewClient.onPageFinished + bounded timeout. */
    private suspend fun awaitDomInteractive(tab: BrowserTab, maxWaitMs: Long) {
        if (!tab.alive || tab.loadProblem != null || (!tab.isLoading && tab.progress >= 75)) return
        val finished = CompletableDeferred<Unit>()
        val listener: (Int, String) -> Unit = { id, _ ->
            if (id == tab.id) finished.complete(Unit)
        }
        browser.onPageFinishedListeners.add(listener)
        try {
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < maxWaitMs && tab.alive) {
                if (tab.loadProblem != null || (!tab.isLoading && tab.progress >= 75) || finished.isCompleted) return
                if (tab.progress >= 45) {
                    val state = evalDom(tab, "ready", JSONObject())?.optString("state")
                    if (state == "interactive" || state == "complete") return
                }
                withTimeoutOrNull(250L) { finished.await() }
            }
        } finally {
            browser.onPageFinishedListeners.remove(listener)
        }
    }

    fun togglePause(tabId: Int) {
        val current = _state.value.sessions[tabId] ?: return
        if (current.isPaused) {
            val waiting = resumeSignals.remove(tabId)
            _state.update { it.copy(sessions = it.sessions + (tabId to current.copy(isPaused = false, pausedReason = null, status = "Melanjutkan…"))) }
            browser.updateTabAgentBadge(tabId, TabAgentBadge(true, false, current.kind, "Berjalan"))
            waiting?.complete(null)
        } else {
            _state.update { it.copy(sessions = it.sessions + (tabId to current.copy(isPaused = true, pausedReason = "Dijeda. Ketuk Lanjutkan atau balas instruksi di bawah.", status = "Dijeda"))) }
            browser.updateTabAgentBadge(tabId, TabAgentBadge(true, true, current.kind, "Dijeda"))
        }
        syncForegroundNotification()
    }

    /** Credentials stay on the site, never in an agent reply. */
    fun resumeWithUserReply(tabId: Int, reply: String) {
        val clean = reply.trim()
        if (clean.isEmpty()) {
            togglePause(tabId)
            return
        }
        val current = _state.value.sessions[tabId] ?: return
        if ((current.pausedReason?.contains("login", ignoreCase = true) == true && Domains.preferred(clean) == null) ||
            Regex("""(?i)\b(pw|password|sandi|pass|otp|pin|nim|cvv)\b""").containsMatchIn(clean)) {
            browser.showToast("Masuk langsung di halaman lalu ketuk Lanjutkan.")
            return
        }
        appendUserMessage(clean, current.kind)
        _state.update {
            it.copy(
                sessions = it.sessions + (tabId to current.copy(isPaused = false, pausedReason = null, status = "Menjalankan arahan Anda…"))
            )
        }
        browser.updateTabAgentBadge(tabId, TabAgentBadge(true, false, current.kind, "Berjalan"))
        val signal = resumeSignals.remove(tabId)
        val correction = corrections[tabId]
        if (correction != null) {
            correction(clean)
            signal?.complete(null)
        } else signal?.complete(clean)
        syncForegroundNotification()
    }

    fun stopTab(tabId: Int, silent: Boolean = false) {
        resumeSignals.remove(tabId)?.cancel()
        jobs.remove(tabId)?.cancel()
        corrections.remove(tabId)
        browser.getTabById(tabId)?.let { it.navigationAllowed = null; it.suppressHistory = false }
        clearSession(tabId)
        browser.getTabById(tabId)?.let { tab ->
            scope.launch { evalDom(tab, "clear_visuals", JSONObject()) }
        }
        if (!silent) browser.showToast("Tugas agen dihentikan.")
    }

    fun stopAll() {
        jobs.keys.toList().forEach { stopTab(it, silent = true) }
        browser.showToast("Semua tugas agen dihentikan.")
    }

    private fun pauseForUser(tabId: Int, reason: String) {
        val cur = _state.value.sessions[tabId] ?: return
        activeRunIds[tabId]?.let { rid ->
            CoreBridge.transitionTask(rid, TaskStatus.NEEDS_USER, reason = reason)
            checkpointStore.save(browser.state.value.profile, rid)
            refreshCheckpoints()
        }
        // Auto-expand HUD whenever human input is required (CAPTCHA/login/payment)
        _state.update { it.copy(hudMode = AgentHudMode.EXPANDED, sessions = it.sessions + (tabId to cur.copy(isPaused = true, taskStatus = TaskStatus.NEEDS_USER, pausedReason = reason, status = "Menunggu Anda"))) }
        browser.updateTabAgentBadge(tabId, TabAgentBadge(true, true, cur.kind, "Tunggu Anda"))
        syncForegroundNotification()
    }

    private suspend fun awaitResume(tabId: Int): String? {
        val sig = CompletableDeferred<String?>()
        resumeSignals[tabId] = sig
        return sig.await()
    }

    private suspend fun evalDom(tab: BrowserTab, action: String, payload: JSONObject): JSONObject? =
        withContext(Dispatchers.Main.immediate) {
            if (!tab.alive) return@withContext null
            val wv: WebView = tab.webView ?: return@withContext null
            val code = "($domScript)(${JSONObject.quote(action)}, $payload)"
            withTimeoutOrNull(3500L) {
                suspendCancellableCoroutine<JSONObject?> { cont ->
                    val done = java.util.concurrent.atomic.AtomicBoolean(false)
                    try {
                        wv.evaluateJavascript(code) { raw ->
                            if (done.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(if (raw == null || raw == "null") null else runCatching { JSONObject(raw) }.getOrNull())
                            }
                        }
                    } catch (_: Throwable) {
                        if (done.compareAndSet(false, true) && cont.isActive) cont.resume(null)
                    }
                }
            }
        }

    private fun updateSession(
        tabId: Int,
        title: String,
        kind: AgentTaskKind,
        status: String,
        step: Int,
        maxSteps: Int,
        runId: String = activeRunIds[tabId].orEmpty()
    ) {
        _state.update { st ->
            val prev = st.sessions[tabId]
            val taskStatus = if (prev?.isPaused == true) TaskStatus.PAUSED else TaskStatus.RUNNING
            st.copy(
                sessions = st.sessions + (tabId to TabAgentSessionState(
                    tabId = tabId, title = title.ifBlank { kind.label }, kind = kind,
                    status = status, runId = runId, taskStatus = taskStatus,
                    pausedReason = prev?.pausedReason, isPaused = prev?.isPaused == true,
                    stepCount = step, maxSteps = maxSteps,
                    verifiedCount = prev?.verifiedCount ?: 0,
                    targetCount = prev?.targetCount ?: 0,
                    activeModelName = prev?.activeModelName.orEmpty(),
                    roleTag = prev?.roleTag.orEmpty(),
                    tokensPerSec = prev?.tokensPerSec ?: 0.0,
                    generatedTokens = prev?.generatedTokens ?: 0,
                    elapsedMs = prev?.elapsedMs ?: 0L,
                    logs = prev?.logs ?: emptyList()
                ))
            )
        }
        browser.updateTabAgentBadge(tabId, TabAgentBadge(true, false, kind, status.take(28)))
        syncForegroundNotification()
    }

    private fun updateSessionTelemetry(tabId: Int, tel: AiCallTelemetry) {
        _state.update { st ->
            val cur = st.sessions[tabId] ?: return@update st
            st.copy(
                sessions = st.sessions + (tabId to cur.copy(
                    status = if (tel.stage.isNotBlank() && !cur.isPaused) tel.stage else cur.status,
                    activeModelName = tel.modelName,
                    roleTag = tel.roleTag,
                    tokensPerSec = tel.tokensPerSec,
                    generatedTokens = tel.tokensGenerated,
                    elapsedMs = tel.elapsedMs
                ))
            )
        }
    }

    private fun clearSession(tabId: Int) {
        jobs.remove(tabId)
        activeRunIds.remove(tabId)?.let { CoreBridge.cancelTask(it) }
        resumeSignals.remove(tabId)
        _state.update { it.copy(sessions = it.sessions - tabId) }
        browser.updateTabAgentBadge(tabId, TabAgentBadge())
        syncForegroundNotification()
    }

    private fun syncForegroundNotification() {
        val sessions = _state.value.sessions.values
        if (sessions.isEmpty()) {
            BrowticForegroundService.updateAiStatus(context, active = false)
            return
        }
        val first = sessions.first()
        val pct = if (first.maxSteps > 0 && first.stepCount > 0) ((first.stepCount * 100) / first.maxSteps).coerceIn(0, 100) else -1
        val title = if (sessions.size == 1) "Browtic AI · ${first.kind.label}" else "Browtic AI · ${sessions.size} tab aktif"
        BrowticForegroundService.updateAiStatus(context, active = true, title = title, detail = first.status, progressPercent = pct)
    }

    private fun appendUserMessage(text: String, kind: AgentTaskKind) {
        _state.update {
            it.copy(chatMessages = it.chatMessages + AiChatMessage(role = ChatRole.USER, text = text, kind = kind))
        }
    }

    private fun appendAssistantPlaceholder(kind: AgentTaskKind, initialText: String): String {
        val id = UUID.randomUUID().toString()
        _state.update {
            it.copy(chatMessages = it.chatMessages + AiChatMessage(id = id, role = ChatRole.ASSISTANT, text = initialText, kind = kind, isWorking = true))
        }
        return id
    }

    private fun updateAssistantMessage(id: String, text: String, sources: List<String>, working: Boolean) {
        _state.update { st ->
            st.copy(
                chatMessages = st.chatMessages.map {
                    if (it.id == id) it.copy(text = text, sourceUrls = sources, isWorking = working) else it
                }
            )
        }
    }

    private fun addReport(report: AgentReport) {
        _state.update { it.copy(reports = (listOf(report) + it.reports).take(40)) }
    }

    private fun roleFor(kind: AgentTaskKind): Int = when (kind) {
        AgentTaskKind.AUTOPILOT, AgentTaskKind.MULTI_RESEARCH -> 0
        AgentTaskKind.SUMMARIZE, AgentTaskKind.CHAT -> 1
        AgentTaskKind.SOLVE_QUIZ -> 2
    }

    private fun postAiDone(message: String) {
        if (!browser.state.value.settings.notifyOnDone || browser.isIncognito) return
        BrowticForegroundService.postDoneNotification(context, "Browtic AI selesai", message, openResults = true, notifId = 501)
    }

    fun shutdown() {
        stopAll()
        BrowticForegroundService.onStopAiRequested = null
        scope.cancel()
    }
}
