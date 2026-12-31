package id.browtic.mobile.agent

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class SavedCheckpointSummary(
    val runId: String,
    val tabId: Int,
    val goal: String,
    val intent: String,
    val step: Int,
    val maxSteps: Int,
    val verifiedCount: Int,
    val targetCount: Int,
    val updatedAtMs: Long,
    val rawCheckpoint: JSONObject
)

/**
 * Atomic, secret-redacted task checkpoint store persisted per profile.
 * Strictly disabled in incognito mode; restored tasks always enter PAUSED with requiresReobserve=true.
 */
internal class AgentCheckpointStore(
    private val baseDir: File,
    private val isIncognito: Boolean
) {
    private fun profileFile(profileId: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest((profileId.ifBlank { "default" }).toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return File(baseDir, "cp-$hash.json")
    }

    @Synchronized
    fun save(profileId: String, runId: String) {
        if (isIncognito) return
        val cp = CoreBridge.exportCheckpoint(runId) ?: return
        val current = readRawList(profileId).filterNot { it.optString("run_id") == runId }.toMutableList()
        current.add(0, cp)
        writeAtomic(profileId, current.take(10))
    }

    @Synchronized
    fun remove(profileId: String, runId: String) {
        if (isIncognito) return
        val current = readRawList(profileId)
        val filtered = current.filterNot { it.optString("run_id") == runId }
        if (filtered.size != current.size) {
            writeAtomic(profileId, filtered)
        }
    }

    @Synchronized
    fun list(profileId: String): List<SavedCheckpointSummary> {
        if (isIncognito) return emptyList()
        return readRawList(profileId).mapNotNull { cp ->
            val runId = cp.optString("run_id")
            if (runId.isBlank()) return@mapNotNull null
            SavedCheckpointSummary(
                runId = runId,
                tabId = cp.optInt("tab_id"),
                goal = cp.optString("goal"),
                intent = cp.optString("intent"),
                step = cp.optInt("step"),
                maxSteps = cp.optInt("max_steps", 15),
                verifiedCount = cp.optInt("verified_count"),
                targetCount = cp.optInt("target_count"),
                updatedAtMs = cp.optLong("updated_at_ms"),
                rawCheckpoint = cp
            )
        }
    }

    @Synchronized
    fun restore(profileId: String, runId: String): CoreTaskSnapshot? {
        if (isIncognito) return null
        val summary = list(profileId).firstOrNull { it.runId == runId } ?: return null
        return CoreBridge.importCheckpoint(summary.rawCheckpoint)
    }

    @Synchronized
    fun clearProfile(profileId: String) {
        if (isIncognito) return
        runCatching { profileFile(profileId).delete() }
    }

    private fun readRawList(profileId: String): List<JSONObject> {
        val file = profileFile(profileId)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(StandardCharsets.UTF_8))
            arr.objects()
        }.getOrDefault(emptyList())
    }

    private fun writeAtomic(profileId: String, items: List<JSONObject>) {
        runCatching {
            if (!baseDir.exists()) baseDir.mkdirs()
            val target = profileFile(profileId)
            val tmp = File(baseDir, "${target.name}.tmp")
            tmp.writeText(JSONArray(items).toString(), StandardCharsets.UTF_8)
            if (target.exists() && !tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            } else if (!target.exists()) {
                tmp.renameTo(target)
            }
        }
    }
}
