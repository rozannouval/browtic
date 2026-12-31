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
    private val resumeSignals = ConcurrentHashMap<Int, CompletableDeferred<String?>>()
    private val domScript by lazy { browser.readAsset("agent_dom.js") }

    private val _state = MutableStateFlow(
        AgentUiState(
            detectedLanguageHint = browser.state.value.settings.preferredLanguage.ifBlank { "Indonesia" }
        )
    )
    val state: StateFlow<AgentUiState> = _state.asStateFlow()

    init {
        browser.onAgentForgetTab = { tabId -> stopTab(tabId, silent = true) }
        BrowticForegroundService.onStopAiRequested = { stopAll() }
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

    fun submitPrompt(prompt: String, targetTabId: Int = browser.state.value.activeTabId) {
        if (browser.isIncognito) {
            browser.showToast("Mode AI dinonaktifkan di tab samaran.")
            return
        }
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        learnUserLanguage(clean)

        val tab = browser.getTabById(targetTabId) ?: return
        val direct = AgentActionParser.directAddress(clean)
        if (direct != null && BrowserController.isSafeWebUrl(direct)) {
            browser.loadUrlInTab(tab, direct)
            return
        }
        val cls = AgentActionParser.routePrompt(clean, tab.url.isNotEmpty(), browser.state.value.settings.autopilotMode.id == "TURBO")
        val isDemo = cls.kind != AgentTaskKind.AUTOPILOT && cls.kind != AgentTaskKind.MULTI_RESEARCH && tab.url.startsWith("https://demo.invalid/")
        val role = roleFor(cls.kind)

        if (!isDemo && !browser.modelStore.hasModelForRole(browser.state.value.settings, role)) {
            browser.showToast("Tambahkan model & API key terlebih dahulu.")
            onRequestOpenSettingsAgent()
            return
        }

        val runner: () -> Unit = {
            when (cls.kind) {
                AgentTaskKind.AUTOPILOT -> startAutopilot(tab.id, clean)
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
                val text = doc?.optString("text", "").orEmpty().trim()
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
                    browser.modelStore.chatCompletion(
                        candidates,
                        listOf(
                            ChatMessage("system", AgentWorkflows.summarizeSystemPrompt(lang, isOffline)),
                            ChatMessage("user", "Instruksi: $instruction\nJudul: ${tab.title}\nURL: ${tab.url}\n\nIsi:\n${text.take(if (isOffline) 3200 else 14000)}")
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
        return if (LocalModelCatalog.isLocalModelId(config.id)) "Lokal" else "Cloud · ${config.name}"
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
        appendUserMessage(instruction, AgentTaskKind.SOLVE_QUIZ)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.SOLVE_QUIZ, "Memindai semua soal di halaman…")
        val settings = browser.state.value.settings

        val candidates = browser.modelStore.candidatesForRole(settings, 2).take(1)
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
                val prompt = AgentWorkflows.quizSolverSystemPrompt(lang, batch.any { it.optBoolean("hasCode") }, local)
                val data = batch.map { item ->
                    JSONObject().apply {
                        for (field in listOf("id", "question", "type", "options")) put(field, item.get(field))
                    }
                }
                val messages = mutableListOf(
                    ChatMessage("system", prompt),
                    ChatMessage("user", "$instruction\n${JSONArray(data)}")
                )
                if (q.optBoolean("hasMedia")) {
                    if (local) throw QuizReview("Gambar memerlukan model visual")
                    val images = dom("question_media", JSONObject().put("id", q.getInt("id")))
                        ?.optJSONArray("images")?.objects().orEmpty()
                    if (images.isEmpty() || images.size != q.getJSONArray("media").length()) throw QuizReview("Gambar belum terbaca")
                    images.forEach { img ->
                        messages.add(ChatMessage("user", "${q.getInt("id")} · ${img.getString("owner")}", img.getString("jpeg")))
                    }
                }
                if (local && messages.sumOf { it.content.length } > 3000) {
                    throw QuizReview("Soal terlalu panjang untuk anggaran lokal")
                }
                val raw = browser.modelStore.chatCompletion(
                    candidates, messages, temperature = 0.0, maxOutputTokens = if (local) 256 else 1500,
                    onTelemetry = { updateSessionTelemetry(tabId, it) }
                )
                return AgentActionParser.parseQuizAnswers(raw)
            }
            val run = QuizRun(options, settings.maxQuizPages, settings.autoFillQuiz, local, ::dom, ::solve) { status, page ->
                updateSession(tabId, tab.title, AgentTaskKind.SOLVE_QUIZ, status, page, settings.maxQuizPages)
            }
            try {
                val reason = try {
                    withTimeoutOrNull(600_000L) { run.execute() } ?: "Batas waktu tercapai."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    "Sesi atau halaman berubah. Periksa isian."
                }
                val summary = run.summary()
                val detail = "$reason\n${run.report()}\nTinjau sebelum mengirim sendiri."
                updateAssistantMessage(assistantId, "$summary\n$detail", emptyList(), working = false)
                addReport(AgentReport(UUID.randomUUID().toString(), summary, detail, emptyList()))
                browser.showToast("$summary · $reason")
                postAiDone(summary)
            } catch (e: CancellationException) {
                updateAssistantMessage(assistantId, "Dihentikan · ${run.summary()}", emptyList(), working = false)
                throw e
            } finally {
                if (jobs[tabId] === coroutineContext[Job]) clearSession(tabId)
            }
        }
        jobs[tabId] = job
        job.start()
    }

    fun startAutopilot(tabId: Int, goal: String) {
        val tab = browser.getTabById(tabId) ?: return
        if (browser.isIncognito || jobs[tabId]?.isActive == true) return
        val lang = learnUserLanguage(goal)
        stopTab(tabId, silent = true)
        appendUserMessage(goal, AgentTaskKind.AUTOPILOT)
        val assistantId = appendAssistantPlaceholder(AgentTaskKind.AUTOPILOT, "Memulai autopilot…")
        val settings = browser.state.value.settings
        val maxSteps = settings.maxAgentSteps

        val job = scope.launch(start = CoroutineStart.LAZY) {
            val logs = mutableListOf<AgentStepLog>()
            val userInstructions = mutableListOf<String>()
            val clickedIds = mutableSetOf<Int>()
            var typedSearch = false
            var invalidReplies = 0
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

            suspend fun consumeReply(reply: String?) {
                val cleanReply = reply?.trim().orEmpty()
                if (cleanReply.isEmpty()) return
                userInstructions.add(cleanReply)
                logs.add(AgentStepLog(logs.size, "Arahan pengguna", cleanReply.take(80)))
                // If user gave a direct HTTPS URL, jump straight there immediately!
                val urlMatch = Regex("https://\\S+").find(cleanReply)
                if (urlMatch != null) {
                    val targetUrl = urlMatch.value.trimEnd('.', ',', ')')
                    if (BrowserController.isSafeWebUrl(targetUrl)) {
                        updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, "Membuka ${Uri.parse(targetUrl).host}…", logs.size, maxSteps)
                        browser.loadUrlInTab(tab, targetUrl)
                        awaitDomInteractive(tab, 4000)
                    }
                }
            }

            try {
                // Keep agentic navigation silent in browser history!
                tab.suppressHistory = true

                // Silent target discovery when launched from Home: NO visible search tab, NO history entry!
                if (tab.url.isEmpty()) {
                    updateSession(tabId, goal.take(28), AgentTaskKind.AUTOPILOT, "Menemukan situs tujuan…", 0, maxSteps)
                    val resolved = resolveTargetUrlSilently(goal)
                    val startUrl = resolved ?: buildFastInitialUrl(goal)
                    val hostLabel = runCatching { Uri.parse(startUrl).host }.getOrNull() ?: startUrl.take(36)
                    updateSession(tabId, goal.take(28), AgentTaskKind.AUTOPILOT, "Membuka $hostLabel…", 0, maxSteps)
                    logs.add(AgentStepLog(0, if (resolved != null) "Temukan situs senyap" else "Mulai cepat", "navigate $startUrl"))
                    browser.loadUrlInTab(tab, startUrl)
                    awaitDomInteractive(tab, 4000)
                }

                for (step in 1..maxSteps) {
                    if (!tab.alive) break
                    if (_state.value.sessions[tabId]?.isPaused == true) {
                        consumeReply(awaitResume(tabId))
                    }
                    awaitDomInteractive(tab, 3200)

                    updateSession(tabId, tab.title, AgentTaskKind.AUTOPILOT, "Langkah $step · Menganalisis…", step, maxSteps)
                    val observedUrl = tab.url
                    val obs = evalDom(tab, "observe", JSONObject())
                    if (obs == null) {
                        delay(400)
                        continue
                    }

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

                    val fast = if (userInstructions.isEmpty() && repeatCount == 0) {
                        AgentActionParser.tryFastPathAutopilotAction(goal, obs, clickedIds, typedSearch)
                    } else null
                    val parsed = if (fast != null) {
                        updateSessionTelemetry(tabId, AiCallTelemetry("Aksi cepat", "0 ms", stage = "Langsung"))
                        fast
                    } else {
                        val reply = askNextAutopilotAction(tabId, goal, lang, obs, logs, userInstructions, repeatCount)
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

                    if (tab.url != observedUrl || _state.value.sessions[tabId]?.isPaused == true) continue
                    val sig = when (parsed) {
                        is ParsedAgentAction.Click -> "click:${parsed.id}:${tab.url}"
                        is ParsedAgentAction.TypeText -> "type:${parsed.id}:${parsed.text}"
                        is ParsedAgentAction.Navigate -> "nav:${parsed.url}"
                        is ParsedAgentAction.Scroll -> "scroll:${parsed.direction}:${obs.optInt("scrollY")}"
                        else -> "${parsed::class.simpleName}:$step"
                    }
                    if (sig == lastSig) repeatCount++ else { repeatCount = 0; lastSig = sig }
                    if (repeatCount >= 3) {
                        pauseForUser(tabId, "Agen mengulangi langkah yang sama. Berikan arahan lanjutan atau ketuk Lanjutkan.")
                        consumeReply(awaitResume(tabId))
                        repeatCount = 0
                        continue
                    }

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
                tab.suppressHistory = false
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

    /** Silently discovers the best target HTTPS URL over HTTP without opening a search tab or recording history. */
    private suspend fun resolveTargetUrlSilently(goal: String): String? = withContext(Dispatchers.IO) {
        val urlMatch = Regex("https://\\S+").find(goal)
        if (urlMatch != null) return@withContext urlMatch.value.trimEnd('.', ',', ')')

        val bareDomain = Regex("\\b([a-z0-9-]+\\.(?:com|id|org|net|io|tv|cloud|me|gg|ac\\.id|co\\.id))\\b", RegexOption.IGNORE_CASE).find(goal)
        if (bareDomain != null) return@withContext "https://${bareDomain.value}"
        val query = if (goal.contains("otakudesu", ignoreCase = true)) {
            val cleaned = goal.replace(Regex("(?i)\\b(download|unduh|di web|di|web|anime)\\b"), " ").trim()
            "otakudesu $cleaned"
        } else {
            goal.replace(Regex("(?i)\\b(buka|download|unduh|di web|tolong|saya|aku)\\b"), " ").replace(Regex("\\s+"), " ").trim()
        }

        val searchResult = runCatching {
            val endpoint = "https://html.duckduckgo.com/html/?q=${Uri.encode(query.ifBlank { goal })}"
            val conn = (java.net.URL(endpoint).openConnection() as javax.net.ssl.HttpsURLConnection).apply {
                connectTimeout = 7_000
                readTimeout = 7_000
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
                    val targets = AgentActionParser.extractDuckDuckGoTargets(html)
                    AgentActionParser.pickBestSilentTarget(goal, targets)
                } else null
            } finally {
                runCatching { conn.disconnect() }
            }
        }.getOrNull()

        if (searchResult != null && BrowserController.isSafeWebUrl(searchResult)) return@withContext searchResult
        null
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
        val compactDom = AgentActionParser.buildCompactDomContext(goal, obs, isOffline)
        val header = "Goal: $goal$userFollowUp\nPrev: $histText$warn\n"
        val user = header + if (isOffline) compactDom.take((2100 - header.length).coerceAtLeast(0)) else compactDom
        return browser.modelStore.chatCompletion(
            candidates,
            listOf(ChatMessage("system", sys), ChatMessage("user", user)),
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

    /** Fast DOM readiness polling (max ~3.5s instead of stalling 12s on slow ad trackers!). */
    private suspend fun awaitDomInteractive(tab: BrowserTab, maxWaitMs: Long) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < maxWaitMs && tab.alive) {
            if (!tab.isLoading && tab.progress >= 75) return
            if (tab.progress >= 45) {
                val state = evalDom(tab, "ready", JSONObject())?.optString("state")
                if (state == "interactive" || state == "complete") return
            }
            delay(250)
        }
    }

    fun togglePause(tabId: Int) {
        val current = _state.value.sessions[tabId] ?: return
        if (current.isPaused) {
            resumeSignals.remove(tabId)?.complete(null)
            _state.update { it.copy(sessions = it.sessions + (tabId to current.copy(isPaused = false, pausedReason = null, status = "Melanjutkan…"))) }
            browser.updateTabAgentBadge(tabId, TabAgentBadge(true, false, current.kind, "Berjalan"))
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
        if (current.pausedReason?.contains("login", ignoreCase = true) == true ||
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
        resumeSignals.remove(tabId)?.complete(clean)
        syncForegroundNotification()
    }

    fun stopTab(tabId: Int, silent: Boolean = false) {
        resumeSignals.remove(tabId)?.cancel()
        jobs.remove(tabId)?.cancel()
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
        // Auto-expand HUD whenever human input is required (CAPTCHA/login/payment)
        _state.update { it.copy(hudMode = AgentHudMode.EXPANDED, sessions = it.sessions + (tabId to cur.copy(isPaused = true, pausedReason = reason, status = "Menunggu Anda"))) }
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

    private fun updateSession(tabId: Int, title: String, kind: AgentTaskKind, status: String, step: Int, maxSteps: Int) {
        _state.update { st ->
            val prev = st.sessions[tabId]
            st.copy(
                sessions = st.sessions + (tabId to TabAgentSessionState(
                    tabId = tabId, title = title.ifBlank { kind.label }, kind = kind,
                    status = status, pausedReason = prev?.pausedReason, isPaused = prev?.isPaused == true,
                    stepCount = step, maxSteps = maxSteps,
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
