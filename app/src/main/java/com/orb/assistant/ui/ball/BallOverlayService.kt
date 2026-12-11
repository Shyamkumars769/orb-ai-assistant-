package com.orb.assistant.ui.ball

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.orb.assistant.MainActivity
import com.orb.assistant.R
import com.orb.assistant.ui.theme.OrbPrimaryEnd
import com.orb.assistant.ui.theme.OrbPrimaryMid
import com.orb.assistant.ui.theme.OrbPrimaryStart
import com.orb.assistant.ui.theme.OrbTheme

/**
 * Floating Siri-style orb.
 * States: Idle → Listening → Thinking → Speaking
 */
class BallOverlayService : LifecycleService(), SavedStateRegistryOwner, ViewModelStoreOwner {

    enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING }

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    private var orbState by mutableStateOf(OrbState.IDLE)

    // Compose inside a Service window needs lifecycle, saved-state and ViewModelStore owners.
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        showOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SET_STATE -> {
                val stateName = intent.getStringExtra(EXTRA_STATE) ?: OrbState.IDLE.name
                orbState = runCatching { OrbState.valueOf(stateName) }.getOrDefault(OrbState.IDLE)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        removeOverlay()
        store.clear()
        super.onDestroy()
    }

    private fun showOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 120
        }
        overlayParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@BallOverlayService)
            setViewTreeSavedStateRegistryOwner(this@BallOverlayService)
            setViewTreeViewModelStoreOwner(this@BallOverlayService)
            setContent {
                OrbTheme {
                    OrbBall(
                        state = orbState,
                        onTap = { onOrbTapped() },
                        onDrag = { dx, dy ->
                            overlayParams?.let { lp ->
                                lp.x += dx.toInt()
                                lp.y -= dy.toInt()
                                windowManager?.updateViewLayout(this@apply, lp)
                            }
                        }
                    )
                }
            }
        }
        overlayView = view
        windowManager?.addView(view, params)
    }

    private fun removeOverlay() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
    }

    /** Tapping the orb opens the chat. (Voice capture is not implemented yet; see README status.) */
    private fun onOrbTapped() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    private fun buildNotification(): Notification {
        val channelId = "orb_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.notification_channel_orb),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        val pending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_orb_running))
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.orb.assistant.STOP_ORB"
        const val ACTION_SET_STATE = "com.orb.assistant.SET_ORB_STATE"
        const val EXTRA_STATE = "state"
    }
}

@Composable
private fun OrbBall(
    state: BallOverlayService.OrbState,
    onTap: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = when (state) {
                BallOverlayService.OrbState.IDLE -> 2200
                BallOverlayService.OrbState.LISTENING -> 900
                BallOverlayService.OrbState.THINKING -> 700
                BallOverlayService.OrbState.SPEAKING -> 1100
            }),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .size(64.dp)
            .scale(pulse)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(OrbPrimaryStart, OrbPrimaryMid, OrbPrimaryEnd)
                )
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .clickable { onTap() }
    )
}
