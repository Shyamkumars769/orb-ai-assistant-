package com.orb.assistant.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Reads notifications for triage.
 * Gated by the notification.read feature in the dispatcher layer.
 */
class NotificationListenerService : NotificationListenerService() {

    data class OrbNotification(
        val key: String,
        val packageName: String,
        val title: String,
        val text: String,
        val postTime: Long
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val parsed = parse(sbn) ?: return
        listeners.forEach { it.onNotification(parsed) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Optional: track dismissals later
    }

    fun activeNotificationsSnapshot(): List<OrbNotification> {
        return try {
            activeNotifications?.mapNotNull { parse(it) } ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun parse(sbn: StatusBarNotification): OrbNotification? {
        val extras = sbn.notification?.extras ?: return null
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        return OrbNotification(
            key = sbn.key ?: return null,
            packageName = sbn.packageName ?: "",
            title = title,
            text = text,
            postTime = sbn.postTime
        )
    }

    fun interface Listener {
        fun onNotification(notification: OrbNotification)
    }

    companion object {
        @Volatile
        var instance: NotificationListenerService? = null
            private set

        private val listeners = CopyOnWriteArrayList<Listener>()

        fun addListener(listener: Listener) {
            listeners.addIfAbsent(listener)
        }

        fun removeListener(listener: Listener) {
            listeners.remove(listener)
        }

        fun isRunning(): Boolean = instance != null
    }
}
