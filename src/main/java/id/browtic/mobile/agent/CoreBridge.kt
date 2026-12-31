package id.browtic.mobile.agent

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

data class CoreResolution(
    val resolved: Boolean,
    val kind: String = "",
    val url: String = "",
    val fallbackUrl: String = "",
    val expectedHost: String = "",
    val expectedTokens: List<String> = emptyList(),
    val expectedVersion: String = ""
)

data class CoreBudgetResult(
    val prompt: String,
    val estimatedTokens: Int,
    val truncated: Boolean,
    val budgetRemaining: Int
)

data class CoreSanitizeResult(
    val text: String,
    val flagged: Boolean,
    val flags: List<String>
)

data class CoreVerifyResult(
    val verified: Boolean,
    val reason: String = ""
)

data class CoreQuarantineResult(
    val quarantined: Boolean,
    val requiresManual: Boolean = false,
    val failureClass: String = ""
)

data class CoreQuizValidationResult(
    val valid: List<JSONObject>,
    val skippedIds: Set<Int>,
    val rejectedReasons: List<Pair<Int, String>>
)

data class CoreTaskSnapshot(
    val runId: String,
    val tabId: Int,
    val profileId: String,
    val goal: String,
    val intent: String,
    val status: TaskStatus,
    val step: Int,
    val maxSteps: Int,
    val docRevision: Long,
    val cancelGeneration: Long,
    val verifiedCount: Int,
    val targetCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val requiresReobserve: Boolean
)

/**
 * Typed Kotlin facade over the batched ByteArray JNI bridge (`NativePolicy.dispatch`).
 * Single source of truth: task state machine, context budgeting, prompt-injection hygiene,
 * deterministic navigation resolution/verification, route caching, host quarantine, and validation.
 */
internal object CoreBridge {
    fun call(command: String, payload: JSONObject = JSONObject()): JSONObject {
        val raw = NativePolicy.dispatch(
            command.toByteArray(StandardCharsets.UTF_8),
            payload.toString().toByteArray(StandardCharsets.UTF_8)
        )
        return runCatching { JSONObject(String(raw, StandardCharsets.UTF_8)) }
            .getOrElse { JSONObject().put("ok", false).put("error", "bridge_decode") }
    }

    fun coreInfo(): JSONObject = call("core_info")

    // ---------- Task state machine & single-writer lock ----------
    private fun parseTask(obj: JSONObject?): CoreTaskSnapshot? {
        obj ?: return null
        return CoreTaskSnapshot(
            runId = obj.optString("run_id"),
            tabId = obj.optInt("tab_id"),
            profileId = obj.optString("profile_id"),
            goal = obj.optString("goal"),
            intent = obj.optString("intent"),
            status = TaskStatus.fromWire(obj.optString("status")),
            step = obj.optInt("step"),
            maxSteps = obj.optInt("max_steps", 15),
            docRevision = obj.optLong("doc_revision"),
            cancelGeneration = obj.optLong("cancel_generation"),
            verifiedCount = obj.optInt("verified_count"),
            targetCount = obj.optInt("target_count"),
            skippedCount = obj.optInt("skipped_count"),
            failedCount = obj.optInt("failed_count"),
            requiresReobserve = obj.optBoolean("requires_reobserve")
        )
    }

    fun startTask(
        runId: String,
        tabId: Int,
        profileId: String,
        goal: String,
        intent: String,
        mode: String,
        maxSteps: Int = 15,
        targetCount: Int = 0,
        incognito: Boolean = false,
        completionCriteria: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): Result<CoreTaskSnapshot> {
        val res = call(
            "task_start",
            JSONObject()
                .put("run_id", runId)
                .put("tab_id", tabId)
                .put("profile_id", profileId)
                .put("goal", goal)
                .put("intent", intent)
                .put("mode", mode)
                .put("max_steps", maxSteps)
                .put("target_count", targetCount)
                .put("incognito", incognito)
                .put("completion_criteria", completionCriteria)
                .put("now_ms", nowMs)
        )
        return if (res.optBoolean("ok")) {
            val snap = parseTask(res.optJSONObject("task"))
            if (snap != null) Result.success(snap) else Result.failure(IllegalStateException("empty_task"))
        } else {
            Result.failure(IllegalStateException(res.optString("error", "task_start_failed")))
        }
    }

    fun transitionTask(
        runId: String,
        status: TaskStatus,
        step: Int? = null,
        reason: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): CoreTaskSnapshot? {
        val payload = JSONObject()
            .put("run_id", runId)
            .put("status", status.name)
            .put("now_ms", nowMs)
        if (step != null) payload.put("step", step)
        if (reason.isNotBlank()) payload.put("reason", reason)
        val res = call("task_transition", payload)
        return if (res.optBoolean("ok")) parseTask(res.optJSONObject("task")) else null
    }

    fun correctTask(runId: String, newGoal: String? = null, nowMs: Long = System.currentTimeMillis()): CoreTaskSnapshot? {
        val payload = JSONObject().put("run_id", runId).put("now_ms", nowMs)
        if (!newGoal.isNullOrBlank()) payload.put("goal", newGoal)
        val res = call("task_correct", payload)
        return if (res.optBoolean("ok")) parseTask(res.optJSONObject("task")) else null
    }

    fun bumpRevision(runId: String, nowMs: Long = System.currentTimeMillis()): Pair<Long, Long>? {
        val res = call("task_bump_revision", JSONObject().put("run_id", runId).put("now_ms", nowMs))
        return if (res.optBoolean("ok")) res.optLong("doc_revision") to res.optLong("cancel_generation") else null
    }

    fun commitResult(
        runId: String,
        expectedDocRevision: Long,
        expectedCancelGeneration: Long,
        step: Int? = null,
        verifiedCount: Int? = null,
        targetCount: Int? = null,
        skippedCount: Int? = null,
        failedCount: Int? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val payload = JSONObject()
            .put("run_id", runId)
            .put("expected_doc_revision", expectedDocRevision)
            .put("expected_cancel_generation", expectedCancelGeneration)
            .put("now_ms", nowMs)
        if (step != null) payload.put("step", step)
        if (verifiedCount != null) payload.put("verified_count", verifiedCount)
        if (targetCount != null) payload.put("target_count", targetCount)
        if (skippedCount != null) payload.put("skipped_count", skippedCount)
        if (failedCount != null) payload.put("failed_count", failedCount)
        return call("task_commit", payload).optBoolean("ok")
    }

    fun finishTask(
        runId: String,
        verifiedCount: Int,
        targetCount: Int,
        skippedCount: Int = 0,
        failedCount: Int = 0,
        reason: String = "",
        failed: Boolean = false,
        cancelled: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): CoreTaskSnapshot? {
        val res = call(
            "task_finish",
            JSONObject()
                .put("run_id", runId)
                .put("verified_count", verifiedCount)
                .put("target_count", targetCount)
                .put("skipped_count", skippedCount)
                .put("failed_count", failedCount)
                .put("reason", reason)
                .put("failed", failed)
                .put("cancelled", cancelled)
                .put("now_ms", nowMs)
        )
        return if (res.optBoolean("ok")) parseTask(res.optJSONObject("task")) else null
    }

    fun cancelTask(runId: String, nowMs: Long = System.currentTimeMillis()): CoreTaskSnapshot? {
        val res = call("task_cancel", JSONObject().put("run_id", runId).put("now_ms", nowMs))
        return if (res.optBoolean("ok")) parseTask(res.optJSONObject("task")) else null
    }

    fun exportCheckpoint(runId: String): JSONObject? {
        val res = call("task_export_checkpoint", JSONObject().put("run_id", runId))
        return if (res.optBoolean("ok")) res.optJSONObject("checkpoint") else null
    }

    fun importCheckpoint(checkpoint: JSONObject): CoreTaskSnapshot? {
        val res = call("task_import_checkpoint", JSONObject().put("checkpoint", checkpoint))
        return if (res.optBoolean("ok")) parseTask(res.optJSONObject("task")) else null
    }

    // ---------- Context budgeting & prompt-injection sanitizer ----------
    fun estimateTokens(text: String): Int =
        call("estimate_tokens", JSONObject().put("text", text)).optInt("tokens", (text.length + 3) / 4)

    fun budgetContext(
        system: String,
        goal: String,
        body: String,
        history: String = "",
        maxContextTokens: Int = 1700,
        reserveOutputTokens: Int = 256,
        preserveTailChars: Int = 220
    ): CoreBudgetResult {
        val res = call(
            "budget_context",
            JSONObject()
                .put("system", system)
                .put("goal", goal)
                .put("history", history)
                .put("body", body)
                .put("max_context_tokens", maxContextTokens)
                .put("reserve_output_tokens", reserveOutputTokens)
                .put("preserve_tail_chars", preserveTailChars)
        )
        return CoreBudgetResult(
            prompt = res.optString("prompt", body),
            estimatedTokens = res.optInt("estimated_tokens"),
            truncated = res.optBoolean("truncated"),
            budgetRemaining = res.optInt("budget_remaining")
        )
    }

    fun sanitizeUntrusted(text: String): CoreSanitizeResult {
        val res = call("sanitize_untrusted", JSONObject().put("text", text))
        val flagsArr = res.optJSONArray("flags") ?: JSONArray()
        val flags = (0 until flagsArr.length()).map { flagsArr.optString(it) }
        return CoreSanitizeResult(
            text = res.optString("text", text),
            flagged = res.optBoolean("flagged"),
            flags = flags
        )
    }

    // ---------- Deterministic navigation, route cache & host quarantine ----------
    fun resolveGoal(goal: String): CoreResolution {
        val res = call("resolve_goal", JSONObject().put("goal", goal))
        if (!res.optBoolean("resolved")) return CoreResolution(resolved = false)
        val verify = res.optJSONObject("verify")
        val tokensArr = verify?.optJSONArray("path_tokens") ?: JSONArray()
        val tokens = (0 until tokensArr.length()).map { tokensArr.optString(it) }
        return CoreResolution(
            resolved = true,
            kind = res.optString("kind"),
            url = res.optString("url"),
            fallbackUrl = res.optString("fallback_url"),
            expectedHost = verify?.optString("host").orEmpty(),
            expectedTokens = tokens,
            expectedVersion = verify?.optString("version").orEmpty()
        )
    }

    fun verifyDestination(
        url: String,
        title: String,
        text: String,
        expectedHost: String,
        expectedTokens: List<String> = emptyList(),
        expectedVersion: String = ""
    ): CoreVerifyResult {
        val res = call(
            "verify_destination",
            JSONObject()
                .put("url", url)
                .put("title", title)
                .put("text", text)
                .put("expected_host", expectedHost)
                .put("expected_tokens", JSONArray(expectedTokens))
                .put("expected_version", expectedVersion)
        )
        return CoreVerifyResult(
            verified = res.optBoolean("verified"),
            reason = res.optString("reason")
        )
    }

    fun cacheRoute(
        profileId: String,
        originHost: String,
        goal: String,
        url: String,
        ttlMs: Long = 86_400_000L,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = call(
        "route_cache_put",
        JSONObject()
            .put("profile_id", profileId)
            .put("origin_host", originHost)
            .put("goal", goal)
            .put("url", url)
            .put("ttl_ms", ttlMs)
            .put("now_ms", nowMs)
    ).optBoolean("ok")

    fun lookupRoute(
        profileId: String,
        originHost: String,
        goal: String,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        val res = call(
            "route_cache_get",
            JSONObject()
                .put("profile_id", profileId)
                .put("origin_host", originHost)
                .put("goal", goal)
                .put("now_ms", nowMs)
        )
        return if (res.optBoolean("hit")) res.optString("url").takeIf { it.isNotBlank() } else null
    }

    fun invalidateRoute(profileId: String, host: String): Int = call(
        "route_cache_invalidate",
        JSONObject().put("profile_id", profileId).put("host", host)
    ).optInt("removed")

    fun markHostFailure(
        profileId: String,
        host: String,
        failureClass: String,
        ttlMs: Long = 600_000L,
        nowMs: Long = System.currentTimeMillis()
    ): CoreQuarantineResult {
        val res = call(
            "host_quarantine_mark",
            JSONObject()
                .put("profile_id", profileId)
                .put("host", host)
                .put("failure_class", failureClass)
                .put("ttl_ms", ttlMs)
                .put("now_ms", nowMs)
        )
        return CoreQuarantineResult(
            quarantined = res.optBoolean("quarantined"),
            requiresManual = res.optBoolean("requires_manual"),
            failureClass = res.optString("failure_class")
        )
    }

    fun isHostQuarantined(
        profileId: String,
        host: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = call(
        "host_quarantine_check",
        JSONObject().put("profile_id", profileId).put("host", host).put("now_ms", nowMs)
    ).optBoolean("quarantined")

    // ---------- Validation ----------
    fun validateQuizAnswers(batch: List<JSONObject>, answers: JSONArray? = null, rawOutput: String? = null): CoreQuizValidationResult {
        val payload = JSONObject().put("questions", JSONArray(batch))
        if (answers != null) payload.put("answers", answers)
        if (rawOutput != null) payload.put("raw_output", rawOutput)
        val res = call("validate_quiz_answers", payload)
        val valid = res.optJSONArray("valid")?.objects().orEmpty()
        val skippedArr = res.optJSONArray("skipped_ids") ?: JSONArray()
        val skipped = (0 until skippedArr.length()).map { skippedArr.optInt(it) }.toSet()
        val rejected = res.optJSONArray("rejected")?.objects().orEmpty()
            .map { it.optInt("id") to it.optString("reason") }
        return CoreQuizValidationResult(valid, skipped, rejected)
    }

    fun validateAgentAction(rawOutput: String): JSONObject? {
        val res = call("validate_agent_action", JSONObject().put("raw_output", rawOutput))
        return if (res.optBoolean("ok")) res.optJSONObject("parsed") else null
    }
}
