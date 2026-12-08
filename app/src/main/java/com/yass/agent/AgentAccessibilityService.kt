package com.yass.agent

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

class AgentAccessibilityService : AccessibilityService() {

    private var lastRead = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val now = System.currentTimeMillis()
        if (now - lastRead < 500) return
        lastRead = now

        try {
            val root = rootInActiveWindow ?: return
            // On ignore notre propre app : on garde la dernière capture d'une autre app.
            if (root.packageName?.toString() == packageName) return
            ScreenReader.latest = ScreenReader.read(root)
        } catch (e: Exception) {
            // Une erreur de lecture ne doit jamais faire planter le service.
        }
    }

    override fun onInterrupt() {
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isConnected = false
        ScreenReader.latest = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isConnected = false
        ScreenReader.latest = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
    }
}
