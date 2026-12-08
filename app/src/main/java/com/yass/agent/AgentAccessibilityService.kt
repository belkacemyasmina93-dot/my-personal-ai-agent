package com.yass.agent

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AgentAccessibilityService : AccessibilityService() {

    private var lastRead = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        try {
            when (event.eventType) {
                AccessibilityEvent.TYPE_VIEW_CLICKED -> handleClick(event)
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                    handleScreenChange(event)
                    readScreen()
                }
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> readScreen()
            }
        } catch (e: Exception) {
            // Une erreur ne doit jamais faire planter le service.
        }
    }

    private fun handleScreenChange(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        val cls = event.className?.toString()?.substringAfterLast('.').orEmpty()
        Recorder.addScreenChange(pkg, cls)
    }

    private fun handleClick(event: AccessibilityEvent) {
        if (!Recorder.isRecording) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val node: AccessibilityNodeInfo? = event.source
        if (node != null && node.isPassword) return

        var label = ""
        var viewId = ""
        var className = event.className?.toString()?.substringAfterLast('.').orEmpty()
        var bounds = ""

        if (node != null) {
            viewId = node.viewIdResourceName.orEmpty()
            className = node.className?.toString()?.substringAfterLast('.').orEmpty()
            val rect = Rect()
            node.getBoundsInScreen(rect)
            bounds = rect.toShortString()
            if (!node.isEditable) {
                label = node.text?.toString().orEmpty()
                if (label.isBlank()) label = node.contentDescription?.toString().orEmpty()
                if (label.isBlank()) label = firstChildLabel(node)
            }
        }
        Recorder.add("CLIC", pkg, label.take(80), viewId, className, bounds)
    }

    private fun firstChildLabel(node: AccessibilityNodeInfo): String {
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (child.isPassword || child.isEditable) continue
            val t = child.text?.toString().orEmpty()
            if (t.isNotBlank()) return t
            val d = child.contentDescription?.toString().orEmpty()
            if (d.isNotBlank()) return d
        }
        return ""
    }

    private fun readScreen() {
        val now = System.currentTimeMillis()
        if (now - lastRead < 500) return
        lastRead = now
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() == packageName) return
        ScreenReader.latest = ScreenReader.read(root)
    }

    override fun onInterrupt() {
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isConnected = false
        Recorder.stop()
        ScreenReader.latest = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isConnected = false
        Recorder.stop()
        ScreenReader.latest = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
    }
}
