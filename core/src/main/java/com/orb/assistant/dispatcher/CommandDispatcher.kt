package com.orb.assistant.dispatcher

import com.orb.assistant.security.SecurityContext
import com.orb.assistant.skill.SkillLoader
import com.orb.assistant.skill.SkillResult
import com.orb.assistant.skill.SkillRuntime

/**
 * Routes tool calls to the correct handler after security checks.
 * Real screen / accessibility / network actions are implemented in the app module;
 * this class enforces gates and dispatches to registered handlers or skills.
 */
class CommandDispatcher(
    private val security: SecurityContext,
    private val skillLoader: SkillLoader
) {

    fun interface ToolHandler {
        suspend fun execute(call: ToolCall): ToolOutcome
    }

    private val handlers = mutableMapOf<String, ToolHandler>()

    fun register(name: String, handler: ToolHandler) {
        handlers[name] = handler
    }

    /**
     * Execute a tool call with full security checks.
     * @param packageName current foreground app (for app-policy checks), may be null
     */
    suspend fun dispatch(call: ToolCall, packageName: String? = null): ToolOutcome {
        // Map tool name → feature id where applicable
        val featureId = featureForTool(call.name)

        if (featureId != null) {
            val reason = security.denyReason(packageName, featureId)
            if (reason != null) {
                return ToolOutcome.Blocked("Feature '$featureId' blocked: $reason")
            }
        }

        // Built-in handler?
        handlers[call.name]?.let { handler ->
            return handler.execute(call)
        }

        // Dynamic skill?
        val skill = skillLoader.get(call.name) ?: skillLoader.get("skill.${call.name}")
        if (skill != null) {
            if (!skill.enabled) {
                return ToolOutcome.Blocked("Skill '${skill.name}' is disabled")
            }
            // The runtime decides the minimum gate; a skill cannot opt out of it by leaving requiresFeature null.
            val runtimeFeature = when (skill.runtime) {
                SkillRuntime.SHELL -> "shell.execute"
                SkillRuntime.HTTP -> "api.call"
                else -> null
            }
            for (feature in listOfNotNull(runtimeFeature, skill.requiresFeature)) {
                val why = security.denyReason(packageName, feature)
                if (why != null) {
                    return ToolOutcome.Blocked("Skill '${skill.name}' needs '$feature': $why")
                }
            }
            // Skill execution is placeholder — real runtimes plug in later
            return when (val r = executeSkillPlaceholder(skill.id, call)) {
                is SkillResult.Success -> ToolOutcome.Success(r.output, r.data)
                is SkillResult.Failure -> ToolOutcome.Failure(r.error)
                is SkillResult.NeedsConfirmation -> ToolOutcome.NeedsConfirmation(r.message)
                is SkillResult.NeedsRebuild -> ToolOutcome.NeedsConfirmation(r.message)
            }
        }

        return ToolOutcome.Failure("Unknown tool: ${call.name}")
    }

    private fun featureForTool(toolName: String): String? = when (toolName) {
        "screen_read" -> "screen.read"
        "tap" -> "tap.execute"
        "type_text" -> "text.input"
        "launch_app" -> "app.launch"
        "web_search" -> "web.search"
        else -> null
    }

    private fun executeSkillPlaceholder(skillId: String, call: ToolCall): SkillResult {
        return SkillResult.Success(
            output = "Skill '$skillId' invoked with args=${call.arguments} (placeholder runtime)"
        )
    }
}
