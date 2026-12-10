package com.orb.assistant.skill

import java.util.UUID

/**
 * Generates new skill definitions from a natural-language request.
 *
 * This is the practical form of "self-upgrade":
 * Orb creates a skill that can be loaded immediately (LOCAL / HTTP)
 * or marks it as GENERATED so a rebuild is required for deeper changes.
 */
class SkillGenerator(
    private val loader: SkillLoader
) {

    data class GenerationRequest(
        val userRequest: String,
        val preferredRuntime: SkillRuntime = SkillRuntime.LOCAL,
        val risk: SkillRisk = SkillRisk.MEDIUM,
        val tags: Set<String> = emptySet()
    )

    data class GenerationResult(
        val skill: Skill,
        val needsRebuild: Boolean,
        val explanation: String
    )

    /**
     * Create a skill skeleton from the user's request.
     * The implementation body is intentionally a clear placeholder;
     * the Brain / CodeGenerator can fill richer logic later.
     */
    fun generate(request: GenerationRequest): GenerationResult {
        val id = "skill." + UUID.randomUUID().toString().take(8)
        val name = deriveName(request.userRequest)
        val description = request.userRequest.trim().take(300)

        val needsRebuild = request.preferredRuntime == SkillRuntime.GENERATED ||
                request.risk == SkillRisk.CRITICAL

        val implementation = when (request.preferredRuntime) {
            SkillRuntime.LOCAL ->
                """// Local skill placeholder
// Request: ${request.userRequest}
// Replace this with real logic or let CodeGenerator expand it.
return "Skill '$name' executed (placeholder)."
"""
            SkillRuntime.HTTP ->
                """// HTTP skill placeholder
// Configure URL and method in a later edit.
// Request: ${request.userRequest}
"""
            SkillRuntime.SHELL ->
                """// Shell skill — CRITICAL, gated
// Request: ${request.userRequest}
// Will not run without explicit feature gate + confirmation.
"""
            SkillRuntime.GENERATED ->
                """// Generated skill — requires rebuild via GitHub Actions
// Request: ${request.userRequest}
// Source will be produced by CodeGenerator and included in next build.
"""
        }

        val skill = Skill(
            id = id,
            name = name,
            description = description,
            risk = request.risk,
            runtime = request.preferredRuntime,
            parameters = listOf(
                SkillParam(
                    name = "input",
                    type = "string",
                    description = "Primary input for this skill",
                    required = false
                )
            ),
            implementation = implementation,
            version = "1.0.0",
            author = "orb-generator",
            enabled = !needsRebuild,      // generated/critical skills stay disabled until rebuild/review
            tags = request.tags + setOf("generated")
        )

        loader.register(skill)

        val explanation = if (needsRebuild) {
            "Created skill '$name' ($id). Because it is marked GENERATED or CRITICAL it is disabled until you approve a rebuild."
        } else {
            "Created and registered skill '$name' ($id). It is available immediately as a ${request.preferredRuntime} skill."
        }

        return GenerationResult(
            skill = skill,
            needsRebuild = needsRebuild,
            explanation = explanation
        )
    }

    private fun deriveName(request: String): String {
        val cleaned = request.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 2 }
            .take(4)
            .joinToString(" ")
            .trim()
            .replaceFirstChar { it.uppercase() }
        return cleaned.ifBlank { "Custom Skill" }.take(48)
    }
}
