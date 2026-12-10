package com.orb.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.orb.assistant.security.SecurityContext
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Reads the screen and performs gestures. Every public capability checks the feature gate
 * AND the per-app policy of the app that is actually in front, and fails closed when the
 * foreground app cannot be determined. Screen text is sanitized before it leaves this class.
 */
@AndroidEntryPoint
class ScreenAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var security: SecurityContext

    sealed class ScreenResult {
        data class Ok(val text: String, val alert: Boolean) : ScreenResult()
        data class Denied(val reason: String) : ScreenResult()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Only window changes are subscribed to (see accessibility_service_config.xml).
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** Foreground package, or null if unknown. */
    fun currentPackageName(): String? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString()
        recycleCompat(root)
        return pkg
    }

    /** Gated + sanitized read of the visible text. Password fields are skipped. */
    fun readScreen(): ScreenResult {
        val pkg = currentPackageName()
            ?: return ScreenResult.Denied("Cannot tell which app is in front, so screen reading is refused")
        security.denyReason(pkg, "screen.read")?.let { return ScreenResult.Denied(it) }

        val root = rootInActiveWindow ?: return ScreenResult.Denied("No active window")
        val sb = StringBuilder()
        collectText(root, sb, depth = 0)
        recycleCompat(root)
        val result = security.sanitizeForModel(sb.toString().trim(), pkg)
        return ScreenResult.Ok(result.sanitizedText, result.hadAlert)
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder, depth: Int) {
        if (node == null || depth > MAX_DEPTH || out.length > MAX_CHARS) return
        if (!node.isPassword) {
            val piece = node.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
                ?: node.contentDescription?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
            if (piece != null) {
                if (out.isNotEmpty()) out.append(' ')
                out.append(piece)
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            collectText(child, out, depth + 1)
            recycleCompat(child)
        }
    }

    /** Gated tap. Returns a refusal reason, or null when the gesture was dispatched. */
    fun tap(x: Float, y: Float, onCompleted: ((Boolean) -> Unit)? = null): String? {
        denyAction("tap.execute")?.let { return it }
        val path = Path().apply { moveTo(x, y) }
        dispatch(GestureDescription.StrokeDescription(path, 0, 50), onCompleted)
        return null
    }

    /** Gated swipe. Returns a refusal reason, or null when the gesture was dispatched. */
    fun swipe(
        startX: Float, startY: Float, endX: Float, endY: Float,
        durationMs: Long = 300, onCompleted: ((Boolean) -> Unit)? = null
    ): String? {
        denyAction("tap.execute")?.let { return it }
        val path = Path().apply { moveTo(startX, startY); lineTo(endX, endY) }
        dispatch(GestureDescription.StrokeDescription(path, 0, durationMs), onCompleted)
        return null
    }

    /** Gated typing into the focused field. Never types into password fields. */
    fun typeIntoFocused(text: String): String? {
        denyAction("text.input")?.let { return it }
        val root = rootInActiveWindow ?: return "No active window"
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val refusal = when {
            focused == null -> "No text field is focused"
            focused.isPassword -> "Refusing to type into a password field"
            else -> {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) null else "The field rejected the text"
            }
        }
        focused?.let { recycleCompat(it) }
        recycleCompat(root)
        return refusal
    }

    private fun denyAction(featureId: String): String? {
        val pkg = currentPackageName() ?: return "Cannot tell which app is in front, so the action is refused"
        return security.denyReason(pkg, featureId)
    }

    private fun dispatch(stroke: GestureDescription.StrokeDescription, onCompleted: ((Boolean) -> Unit)?) {
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { onCompleted?.invoke(true) }
            override fun onCancelled(gestureDescription: GestureDescription?) { onCompleted?.invoke(false) }
        }, null)
    }

    @Suppress("DEPRECATION")
    private fun recycleCompat(node: AccessibilityNodeInfo?) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) node?.recycle()
    }

    companion object {
        private const val MAX_DEPTH = 40
        private const val MAX_CHARS = 20_000

        @Volatile
        var instance: ScreenAccessibilityService? = null
            private set

        fun isRunning(): Boolean = instance != null
    }
}
