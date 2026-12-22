package com.ultron.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class UltronAccessibility : AccessibilityService() {
    companion object {
        @Volatile var instance: UltronAccessibility? = null
    }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun back(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun recents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun clickByDescription(words: List<String>): Boolean {
        val root = rootInActiveWindow ?: return false
        return findAndClick(root, words)
    }

    private fun findAndClick(node: AccessibilityNodeInfo, words: List<String>): Boolean {
        val label = (node.contentDescription?.toString().orEmpty() + " " + node.text?.toString().orEmpty())
            .trim().lowercase()
        if (label.isNotEmpty() && words.contains(label)) {
            var target: AccessibilityNodeInfo? = node
            while (target != null && !target.isClickable) target = target.parent
            if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findAndClick(child, words)) return true
        }
        return false
    }

    private val scrollHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var autoScroll = false
    private val scrollTick = object : Runnable {
        override fun run() {
            if (!autoScroll) return
            swipeUp()
            scrollHandler.postDelayed(this, 4000)
        }
    }

    fun startAutoScroll() {
        if (autoScroll) return
        autoScroll = true
        scrollHandler.post(scrollTick)
    }

    fun stopAutoScroll() {
        autoScroll = false
        scrollHandler.removeCallbacks(scrollTick)
    }

    fun swipeUp() {
        val dm = resources.displayMetrics
        val x = dm.widthPixels / 2f
        val path = Path().apply {
            moveTo(x, dm.heightPixels * 0.75f)
            lineTo(x, dm.heightPixels * 0.25f)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 250)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
