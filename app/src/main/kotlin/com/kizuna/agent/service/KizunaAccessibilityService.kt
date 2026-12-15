package com.kizuna.agent.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Optional user-enabled Accessibility Service allowing KIZUNA's Hands plugin
 * to inspect active screen text and perform explicit tap gestures when requested.
 */
class KizunaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive listener: snapshots are pulled strictly on demand by AccessibilityHandsPlugin.
    }

    override fun onInterrupt() {
        // No continuous actions to interrupt.
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun snapshotActiveWindowText(maxNodes: Int = 60): String {
        val root = rootInActiveWindow ?: return "No active window root available."
        val sb = StringBuilder()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || visited >= maxNodes) return
            visited++
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.isNotEmpty() || desc.isNotEmpty()) {
                sb.append(node.className ?: "Node")
                    .append(": ")
                    .append(if (text.isNotEmpty()) text else desc)
                    .append('\n')
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }
        walk(root)
        return sb.toString().ifBlank { "Active window has no readable text nodes." }
    }

    fun dispatchTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile
        var instance: KizunaAccessibilityService? = null
            private set
    }
}
