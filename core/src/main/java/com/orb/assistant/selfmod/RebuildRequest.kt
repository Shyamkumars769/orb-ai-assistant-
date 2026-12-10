package com.orb.assistant.selfmod

import java.util.UUID

/**
 * A package of proposed changes that must go through a rebuild
 * (GitHub Actions or local Gradle) before they take effect.
 */
data class RebuildRequest(
    val id: String = UUID.randomUUID().toString(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val title: String,
    val summary: String,
    val changes: List<CodeGenerator.CodeChange>,
    val status: Status = Status.PENDING,
    val notes: String = ""
) {
    enum class Status {
        PENDING,      // waiting for user approval
        APPROVED,     // user approved — ready to push / build
        BUILDING,     // CI running
        COMPLETED,    // new APK available
        REJECTED,     // user rejected
        FAILED
    }
}

/**
 * Simple in-memory queue of rebuild requests.
 * Android layer can persist and surface these in Settings → Self-upgrade.
 */
class RebuildRequestQueue {

    private val requests = mutableMapOf<String, RebuildRequest>()

    fun submit(request: RebuildRequest): RebuildRequest {
        requests[request.id] = request
        return request
    }

    fun get(id: String): RebuildRequest? = requests[id]

    fun list(): List<RebuildRequest> =
        requests.values.sortedByDescending { it.createdAtMillis }

    fun updateStatus(id: String, status: RebuildRequest.Status, notes: String = ""): RebuildRequest? {
        val existing = requests[id] ?: return null
        val updated = existing.copy(status = status, notes = notes.ifBlank { existing.notes })
        requests[id] = updated
        return updated
    }

    fun approve(id: String): RebuildRequest? =
        updateStatus(id, RebuildRequest.Status.APPROVED, "Approved by user")

    fun reject(id: String, reason: String = ""): RebuildRequest? =
        updateStatus(id, RebuildRequest.Status.REJECTED, reason)

    /**
     * Helper: create a rebuild request from one or more code changes.
     */
    fun createFromChanges(
        title: String,
        summary: String,
        changes: List<CodeGenerator.CodeChange>
    ): RebuildRequest {
        val request = RebuildRequest(
            title = title,
            summary = summary,
            changes = changes
        )
        return submit(request)
    }
}
