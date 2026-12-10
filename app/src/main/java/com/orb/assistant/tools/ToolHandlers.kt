package com.orb.assistant.tools

import android.content.Context
import android.content.Intent
import com.orb.assistant.accessibility.ScreenAccessibilityService
import com.orb.assistant.dispatcher.CommandDispatcher
import com.orb.assistant.dispatcher.ToolOutcome
import com.orb.assistant.memory.MemoryManager
import com.orb.assistant.security.SecurityContext

/**
 * Binds the built-in tools to Android. The dispatcher has already checked the feature gate
 * (and the app policy of the foreground app) before any handler here runs; the accessibility
 * service checks again, so neither layer trusts the other.
 */
object ToolHandlers {

    fun register(
        dispatcher: CommandDispatcher,
        context: Context,
        security: SecurityContext,
        memory: MemoryManager
    ) {
        dispatcher.register("screen_read") {
            val svc = ScreenAccessibilityService.instance
                ?: return@register ToolOutcome.Failure("Accessibility service is not running")
            when (val r = svc.readScreen()) {
                is ScreenAccessibilityService.ScreenResult.Ok ->
                    ToolOutcome.Success(r.text, mapOf("alert" to r.alert))
                is ScreenAccessibilityService.ScreenResult.Denied -> ToolOutcome.Blocked(r.reason)
            }
        }

        dispatcher.register("tap") { call ->
            val svc = ScreenAccessibilityService.instance
                ?: return@register ToolOutcome.Failure("Accessibility service is not running")
            val x = (call.arguments["x"] as? Number)?.toFloat()
            val y = (call.arguments["y"] as? Number)?.toFloat()
            if (x == null || y == null) {
                return@register ToolOutcome.Failure("tap needs numeric x and y")
            }
            val refusal = svc.tap(x, y)
            if (refusal == null) ToolOutcome.Success("Tap sent at ($x, $y)") else ToolOutcome.Blocked(refusal)
        }

        dispatcher.register("type_text") { call ->
            val svc = ScreenAccessibilityService.instance
                ?: return@register ToolOutcome.Failure("Accessibility service is not running")
            val text = call.arguments["text"] as? String
                ?: return@register ToolOutcome.Failure("type_text needs 'text'")
            val refusal = svc.typeIntoFocused(text)
            if (refusal == null) ToolOutcome.Success("Typed ${text.length} characters") else ToolOutcome.Blocked(refusal)
        }

        dispatcher.register("launch_app") { call ->
            val pkg = call.arguments["package_name"] as? String
                ?: return@register ToolOutcome.Failure("launch_app needs 'package_name'")
            // The TARGET app's policy applies too (blocked apps cannot be opened by Orb).
            security.denyReason(pkg, "app.launch")?.let { return@register ToolOutcome.Blocked(it) }
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                ?: return@register ToolOutcome.Failure("No launchable app with package $pkg")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolOutcome.Success("Launched $pkg")
        }

        dispatcher.register("remember") { call ->
            val key = call.arguments["key"] as? String
            val value = call.arguments["value"] as? String
            if (key.isNullOrBlank() || value.isNullOrBlank()) {
                return@register ToolOutcome.Failure("remember needs 'key' and 'value'")
            }
            // Saved as an unverified note: model-written memory can never become an instruction.
            memory.rememberFromModel(key, security.sanitizeEgress(value))
            ToolOutcome.Success("Saved")
        }

        dispatcher.register("recall") { call ->
            val q = call.arguments["query"] as? String
                ?: return@register ToolOutcome.Failure("recall needs 'query'")
            val hits = memory.search(q, limit = 8)
            ToolOutcome.Success(if (hits.isEmpty()) "Nothing found" else hits.joinToString("\n") { "${it.key}: ${it.content}" })
        }

        // web_search has no provider yet. Registered so the model gets a clear answer
        // instead of "Unknown tool", and so nothing pretends to search.
        dispatcher.register("web_search") {
            ToolOutcome.Failure("Web search is not configured in this build")
        }
    }
}
