package com.hinglishflow.android.service

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.hinglishflow.android.HinglishFlowApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class InPlaceResult {
    data class Success(val provider: String, val usedFallback: Boolean) : InPlaceResult()
    data class Error(val message: String) : InPlaceResult()
}

/**
 * Strictly opt-in Accessibility Service that reads and replaces the focused editable
 * message field ONLY when the user explicitly taps the floating Hinglish Flow pill.
 * Never logs keystrokes or continuously inspects screen content.
 */
class HinglishAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: we NEVER passively inspect or record screen/typing events.
    }

    override fun onInterrupt() {
        // No background state to interrupt.
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    suspend fun translateActiveInputField(): InPlaceResult {
        val app = application as? HinglishFlowApp
            ?: return InPlaceResult.Error("App not initialized")

        if (!app.currentConfig.value.hasAnyApiKey) {
            return InPlaceResult.Error("Add a Gemini or Groq API key in Settings first.")
        }

        val focusedNode = findFocusedEditableNode()
            ?: return InPlaceResult.Error("Tap inside a message box first.")

        if (focusedNode.isPassword) {
            return InPlaceResult.Error("Skipped: password field is protected.")
        }
        if (!focusedNode.isEditable) {
            return InPlaceResult.Error("Active field is not editable.")
        }

        val sourceText = focusedNode.text?.toString().orEmpty()
        if (sourceText.isBlank()) {
            return InPlaceResult.Error("Type a Hinglish message first.")
        }

        val originalPackage = focusedNode.packageName?.toString().orEmpty()
        val tone = app.currentConfig.value.defaultTone

        val result = try {
            app.translationEngine.translate(sourceText, tone)
        } catch (e: Exception) {
            return InPlaceResult.Error(e.message ?: "Translation failed.")
        }

        // Re-verify the user hasn't switched apps or moved into a password field before replacing
        val verifyNode = findFocusedEditableNode()
            ?: return InPlaceResult.Error("Focus changed — original text kept.")
        if (verifyNode.isPassword || !verifyNode.isEditable) {
            return InPlaceResult.Error("Target field changed — original text kept.")
        }
        val currentPackage = verifyNode.packageName?.toString().orEmpty()
        if (originalPackage.isNotEmpty() && currentPackage.isNotEmpty() && originalPackage != currentPackage) {
            return InPlaceResult.Error("Switched app — original text kept.")
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, result.text)
        }
        val replaced = verifyNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (replaced) {
            // Move cursor cleanly to end without pressing Send/Enter
            val selArgs = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, result.text.length)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, result.text.length)
            }
            verifyNode.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
            InPlaceResult.Success(result.provider, result.usedFallback)
        } else {
            InPlaceResult.Error("This app blocked direct replacement. Use text selection instead.")
        }
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val direct = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (direct != null && direct.isEditable) return direct

        // Fallback search across interactive windows (e.g., split-screen or floating keyboards)
        for (window in windows.orEmpty()) {
            val wRoot = window.root ?: continue
            val focused = wRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && focused.isEditable) return focused
        }
        return null
    }

    companion object {
        @Volatile
        var instance: HinglishAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
