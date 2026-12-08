package com.yass.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button

class AgentAccessibilityService : AccessibilityService() {

    private var lastRead = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayButton: Button? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        instance = this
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

    // Touche une position de l'écran (dernier recours).
    fun tap(x: Float, y: Float): Boolean {
        val path = Path()
        path.moveTo(x, y)
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    // Bouton STOP rouge affiché par-dessus toutes les apps pendant un rejeu.
    fun showStopOverlay() {
        mainHandler.post {
            if (overlayButton != null) return@post
            val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val button = Button(this).apply {
                text = "■ STOP"
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.RED)
                setOnClickListener { Player.stop() }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = 24
                y = 300
            }
            try {
                manager.addView(button, params)
                overlayButton = button
            } catch (e: Exception) {
                overlayButton = null
            }
        }
    }

    fun hideStopOverlay() {
        mainHandler.post {
            val button = overlayButton ?: return@post
            try {
                val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                manager.removeView(button)
            } catch (e: Exception) {
                // Déjà retiré.
            }
            overlayButton = null
        }
    }

    override fun onInterrupt() {
        Player.stop()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Player.stop()
        hideStopOverlay()
        isConnected = false
        instance = null
        Recorder.stop()
        ScreenReader.latest = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Player.stop()
        hideStopOverlay()
        isConnected = false
        instance = null
        Recorder.stop()
        ScreenReader.latest = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false

        @Volatile
        var instance: AgentAccessibilityService? = null
    }
}
