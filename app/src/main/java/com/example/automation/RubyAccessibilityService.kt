package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-enabled AccessibilityService allowing Ruby AI to trigger Back, Home, Recents,
 * and smooth vertical scroll gestures ONLY after explicit user permission and request.
 */
class RubyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.d(TAG, "Ruby Accessibility Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally minimal — Ruby does not passively scrape or log user screen content.
    }

    override fun onInterrupt() {
        Log.w(TAG, "Ruby Accessibility Service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    fun performNavigationAction(actionType: String): Boolean {
        return when (actionType.uppercase()) {
            "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "RECENTS" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "SCROLL_DOWN" -> performVerticalScroll(scrollDown = true)
            "SCROLL_UP" -> performVerticalScroll(scrollDown = false)
            else -> false
        }
    }

    private fun performVerticalScroll(scrollDown: Boolean): Boolean {
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.5f
        val startY = if (scrollDown) dm.heightPixels * 0.72f else dm.heightPixels * 0.30f
        val endY = if (scrollDown) dm.heightPixels * 0.28f else dm.heightPixels * 0.74f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 380L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        private const val TAG = "RubyAccessibility"
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var instance: RubyAccessibilityService? = null

        fun executeAction(actionType: String): Boolean {
            return instance?.performNavigationAction(actionType) ?: false
        }
    }
}
