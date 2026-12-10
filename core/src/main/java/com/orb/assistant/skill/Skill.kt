package com.orb.assistant.skill

/**
 * Risk level of a skill (aligned with feature risk).
 */
enum class SkillRisk {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

/**
 * How the skill is executed.
 */
enum class SkillRuntime {
    /** Pure logic / data transformation inside the app. */
    LOCAL,

    /** Calls an external HTTP API. */
    HTTP,

    /** Invokes a shell/command (heavily gated). */
    SHELL,

    /** Generated code that will be included in the next rebuild. */
    GENERATED
}

/**
 * Parameter definition for a skill.
 */
data class SkillParam(
    val name: String,
    val type: String,              // "string", "number", "boolean", "object", "array"
    val description: String,
    val required: Boolean = true,
    val defaultValue: String? = null
)

/**
 * A dynamic skill that Orb can load and call at runtime.
 * Skills are the primary extension point for "add this capability".
 */
data class Skill(
    val id: String,
    val name: String,
    val description: String,
    val risk: SkillRisk = SkillRisk.MEDIUM,
    val runtime: SkillRuntime = SkillRuntime.LOCAL,
    val parameters: List<SkillParam> = emptyList(),
    /** Opaque payload: script, HTTP template, or generated source reference. */
    val implementation: String = "",
    val version: String = "1.0.0",
    val author: String = "user",
    val enabled: Boolean = true,
    val requiresFeature: String? = null,   // optional feature gate id
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val tags: Set<String> = emptySet()
)

/**
 * Result of executing a skill.
 */
sealed class SkillResult {
    data class Success(val output: String, val data: Map<String, Any?> = emptyMap()) : SkillResult()
    data class Failure(val error: String) : SkillResult()
    data class NeedsConfirmation(val message: String, val skillId: String) : SkillResult()
    data class NeedsRebuild(val message: String, val rebuildRequestId: String) : SkillResult()
}
