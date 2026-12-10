package com.orb.assistant.dispatcher

/**
 * A tool invocation requested by the model or by the user.
 */
data class ToolCall(
    val id: String,
    val name: String,
    val arguments: Map<String, Any?>,
    val requestedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Outcome of a tool execution.
 */
sealed class ToolOutcome {
    data class Success(val output: String, val data: Map<String, Any?> = emptyMap()) : ToolOutcome()
    data class Failure(val error: String) : ToolOutcome()
    data class Blocked(val reason: String) : ToolOutcome()
    data class NeedsConfirmation(val message: String) : ToolOutcome()
}
