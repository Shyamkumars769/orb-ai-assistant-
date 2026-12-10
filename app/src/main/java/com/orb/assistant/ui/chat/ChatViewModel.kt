package com.orb.assistant.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orb.assistant.accessibility.ScreenAccessibilityService
import com.orb.assistant.agent.AgentLoop
import com.orb.assistant.brain.ChatMessage
import com.orb.assistant.dispatcher.ToolCall
import com.orb.assistant.security.SecurityContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val agent: AgentLoop,
    val security: SecurityContext
) : ViewModel() {

    data class UiMessage(val fromUser: Boolean, val text: String)

    class PendingConfirm(val call: ToolCall, val why: String, val answer: CompletableDeferred<Boolean>)

    val messages = mutableStateListOf<UiMessage>()
    var busy by mutableStateOf(false)
        private set
    var pending by mutableStateOf<PendingConfirm?>(null)
        private set

    // Only plain user/assistant turns are replayed; tool traffic never grows the context.
    private var history: List<ChatMessage> = emptyList()

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || busy) return
        messages += UiMessage(true, trimmed)
        busy = true
        viewModelScope.launch {
            try {
                val result = agent.run(
                    history = history,
                    userText = trimmed,
                    foregroundPackage = { ScreenAccessibilityService.instance?.currentPackageName() },
                    confirm = { call, why -> askUser(call, why) }
                )
                history = result.conversation
                    .filter { it.role == "user" || (it.role == "assistant" && it.toolCalls.isEmpty() && it.content.isNotBlank()) }
                    .takeLast(30)
                messages += UiMessage(false, result.reply.ifBlank { "(no reply)" })
            } catch (e: Exception) {
                messages += UiMessage(false, "Error: ${e.message ?: e::class.simpleName}")
            } finally {
                busy = false
            }
        }
    }

    fun resolveConfirmation(approved: Boolean) {
        pending?.answer?.complete(approved)
    }

    private suspend fun askUser(call: ToolCall, why: String): Boolean {
        val answer = CompletableDeferred<Boolean>()
        pending = PendingConfirm(call, why, answer)
        return try { answer.await() } finally { pending = null }
    }
}
