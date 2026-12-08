package com.yass.agent

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

data class UiElement(
    val text: String,
    val description: String,
    val viewId: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val bounds: String
)

data class ScreenSnapshot(
    val packageName: String,
    val elements: List<UiElement>,
    val timestamp: Long
)

object ScreenReader {

    @Volatile
    var latest: ScreenSnapshot? = null

    private const val MAX_ELEMENTS = 150
    private const val MAX_DEPTH = 30

    fun read(root: AccessibilityNodeInfo): ScreenSnapshot {
        val out = ArrayList<UiElement>()
        walk(root, 0, out)
        return ScreenSnapshot(
            packageName = root.packageName?.toString() ?: "?",
            elements = out,
            timestamp = System.currentTimeMillis()
        )
    }

    private fun walk(node: AccessibilityNodeInfo?, depth: Int, out: MutableList<UiElement>) {
        if (node == null || depth > MAX_DEPTH || out.size >= MAX_ELEMENTS) return
        if (!node.isVisibleToUser) return
        // Jamais de lecture des champs de mot de passe.
        if (node.isPassword) return

        val editable = node.isEditable
        val text = if (editable) "" else node.text?.toString().orEmpty()
        val description = node.contentDescription?.toString().orEmpty()

        if (text.isNotBlank() || description.isNotBlank() || node.isClickable || editable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            out.add(
                UiElement(
                    text = text.take(80),
                    description = description.take(80),
                    viewId = node.viewIdResourceName.orEmpty(),
                    className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                    clickable = node.isClickable,
                    editable = editable,
                    bounds = rect.toShortString()
                )
            )
        }

        for (i in 0 until node.childCount) {
            walk(node.getChild(i), depth + 1, out)
        }
    }
}
