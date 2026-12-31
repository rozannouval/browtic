package id.browtic.mobile.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import id.browtic.mobile.agent.AiChatMessage
import id.browtic.mobile.agent.SavedCheckpointSummary
import id.browtic.mobile.ui.flutter.BrowserPane

@Composable
fun AiChatScreen(
    messages: List<AiChatMessage>,
    checkpoints: List<SavedCheckpointSummary> = emptyList(),
    detectedLanguage: String,
    hasOpenPage: Boolean,
    onBack: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onSummarizeCurrent: () -> Unit,
    onSolveCurrent: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onResumeCheckpoint: (String) -> Unit = {},
    onDismissCheckpoint: (String) -> Unit = {},
    onClearAll: () -> Unit,
    onCopied: () -> Unit
) {
    val data = remember(messages, checkpoints, detectedLanguage, hasOpenPage) {
        mapOf(
            "page" to "chat",
            "lang" to detectedLanguage,
            "hasPage" to hasOpenPage,
            "checkpoints" to checkpoints.map { cp ->
                mapOf(
                    "runId" to cp.runId,
                    "goal" to cp.goal.ifBlank { cp.intent },
                    "step" to cp.step
                )
            },
            "items" to messages.map { m ->
                mapOf(
                    "id" to m.id,
                    "role" to m.role.name,
                    "text" to m.text,
                    "working" to m.isWorking,
                    "sources" to m.sourceUrls
                )
            }
        )
    }
    BrowserPane(data, emptyMap()) { action, value ->
        when (action) {
            "back" -> onBack()
            "sendPrompt" -> if (value.isNotBlank()) onSendPrompt(value)
            "summarize" -> onSummarizeCurrent()
            "solveQuiz" -> onSolveCurrent()
            "openUrl" -> if (value.startsWith("https://")) onOpenUrl(value)
            "resumeCheckpoint" -> if (value.isNotBlank()) onResumeCheckpoint(value)
            "dismissCheckpoint" -> if (value.isNotBlank()) onDismissCheckpoint(value)
            "clearChat" -> onClearAll()
            "copied" -> onCopied()
        }
    }
}
