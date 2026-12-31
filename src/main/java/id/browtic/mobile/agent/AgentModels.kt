package id.browtic.mobile.agent

import java.util.UUID

enum class AgentTaskKind(val label: String) {
    AUTOPILOT("Autopilot"),
    SUMMARIZE("Ringkas Halaman"),
    SOLVE_QUIZ("Kerjakan Soal"),
    MULTI_RESEARCH("Riset Multitask"),
    CHAT("Chat AI")
}

enum class ChatRole { USER, ASSISTANT }

enum class AgentHudMode { EXPANDED, MINIMIZED_ORB, HIDDEN }

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val kind: AgentTaskKind? = null,
    val sourceUrls: List<String> = emptyList(),
    val isWorking: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class AgentStepLog(
    val step: Int,
    val thought: String,
    val actionLabel: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class TabAgentSessionState(
    val tabId: Int,
    val title: String,
    val kind: AgentTaskKind,
    val status: String,
    val pausedReason: String? = null,
    val isPaused: Boolean = false,
    val stepCount: Int = 0,
    val maxSteps: Int = 15,
    val activeModelName: String = "",
    val roleTag: String = "",
    val tokensPerSec: Double = 0.0,
    val generatedTokens: Int = 0,
    val elapsedMs: Long = 0L,
    val logs: List<AgentStepLog> = emptyList()
)

data class AgentReport(
    val id: String,
    val title: String,
    val markdownBody: String,
    val sourceUrls: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class PendingAutopilotApproval(
    val prompt: String,
    val summary: String,
    val kind: AgentTaskKind,
    val onApprove: () -> Unit
)

data class AgentUiState(
    val sessions: Map<Int, TabAgentSessionState> = emptyMap(),
    val hudMode: AgentHudMode = AgentHudMode.EXPANDED,
    val chatMessages: List<AiChatMessage> = emptyList(),
    val reports: List<AgentReport> = emptyList(),
    val detectedLanguageHint: String = "Indonesia",
    val activeSummarySheet: AgentReport? = null,
    val pendingApproval: PendingAutopilotApproval? = null
) {
    val activeAgentCount: Int get() = sessions.size
    val isAnyBusy: Boolean get() = sessions.isNotEmpty()
    val hasMultitasking: Boolean get() = sessions.size > 1
}
