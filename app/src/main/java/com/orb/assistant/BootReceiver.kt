package com.orb.assistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.orb.assistant.ui.ball.BallOverlayService

/**
 * Optionally restarts the floating orb after boot or app update, only if the user finished
 * onboarding, enabled auto-start and granted the overlay permission. The overlay service uses
 * the "specialUse" foreground type (no microphone), which Android allows to start from here.
 * Any failure is swallowed: a refused start must never crash the boot sequence.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val prefs = context.getSharedPreferences("orb_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("onboarding_done", false) || !prefs.getBoolean("auto_start_orb", false)) return
        if (!Settings.canDrawOverlays(context)) return

        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, BallOverlayService::class.java))
        }
    }
}
