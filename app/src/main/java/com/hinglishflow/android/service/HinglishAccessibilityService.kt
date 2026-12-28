package com.hinglishflow.android.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.hinglishflow.android.HinglishFlowApp
import com.hinglishflow.android.data.Prompts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class InPlaceResult {
    data class Success(val provider: String, val usedFallback: Boolean, val method: String) : InPlaceResult()
    data class Error(val message: String) : InPlaceResult()
}

/**
 * Strictly opt-in Accessibility Service that reads and replaces the focused editable
 * message field ONLY when the user explicitly taps the floating Hinglish Flow pill.
 *
 * Uses a 3-tier node lookup so Instagram DMs, WhatsApp, Discord, Telegram, Gmail,
 * and Chrome contenteditable fields all work reliably. Never logs typing and never
 * reads password fields.
 */
class HinglishAccessibilityService : AccessibilityService() {

    private var lastFocusedPackage: String? = null
    private var lastFocusedViewId: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        _lastStatus.value = "Connected and ready"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // Only remember the identity (package + viewId) of the last focused editable field —
        // NEVER read, record, or transmit typed text in the background.
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED
        ) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isEmpty() || pkg == packageName) return
            val src = event.source ?: return
            if (isEditableInput(src)) {
                lastFocusedPackage = pkg
                lastFocusedViewId = src.viewIdResourceName
            }
        }
    }

    override fun onInterrupt() {
        // No background state to interrupt.
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _isConnected.value = false
            _lastStatus.value = "Disconnected"
        }
    }

    suspend fun translateActiveInputField(): InPlaceResult {
        val app = application as? HinglishFlowApp
            ?: return fail("App not initialized")

        if (!app.currentConfig.value.hasAnyApiKey) {
            return fail("Add a Gemini or Groq API key in Settings first.")
        }

        val targetNode = findTargetEditableNode()
            ?: return fail("Could not find an active message box. Tap inside the chat box first.")

        if (targetNode.isPassword) {
            return fail("Skipped: password field is protected.")
        }

        val sourceText = getRealNodeText(targetNode)
        if (sourceText.isBlank()) {
            return fail("Message box is empty. Type Hinglish text first.")
        }

        val originalPackage = targetNode.packageName?.toString().orEmpty()
        val originalViewId = targetNode.viewIdResourceName
        val tone = app.currentConfig.value.defaultTone

        val targetLang = app.currentConfig.value.targetLanguage
        _lastStatus.value = "Translating (${targetLang.shortCode}) in ${originalPackage.substringAfterLast('.')}…"

        val result = try {
            app.translationEngine.translate(sourceText, tone, targetLang)
        } catch (e: Exception) {
            return fail(e.message ?: "Translation failed.")
        }

        // Re-acquire and verify target before replacing so we never paste into a different app/password field
        targetNode.refresh()
        val verifyNode = findTargetEditableNode(preferPackage = originalPackage, preferViewId = originalViewId)
            ?: targetNode

        if (verifyNode.isPassword || !isEditableInput(verifyNode)) {
            return fail("Target field changed — original text kept.")
        }
        val currentPackage = verifyNode.packageName?.toString().orEmpty()
        if (originalPackage.isNotEmpty() && currentPackage.isNotEmpty() && originalPackage != currentPackage) {
            return fail("Switched app — original text kept.")
        }

        // Strategy 1: Direct ACTION_SET_TEXT (fastest & cleanest)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, result.text)
        }
        val replacedDirect = verifyNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (replacedDirect) {
            // Confirm text actually changed (some React Native/Meta inputs return true without updating)
            delay(60)
            verifyNode.refresh()
            val afterText = getRealNodeText(verifyNode)
            if (afterText.isBlank() || afterText != sourceText) {
                moveCursorToEnd(verifyNode, result.text.length)
                _lastStatus.value = "Translated via ${result.provider} (direct)"
                return InPlaceResult.Success(result.provider, result.usedFallback, "direct")
            }
        }

        // Strategy 2: Clipboard Select-All + Paste fallback (works in Instagram/React Native/WebView!)
        val pasted = replaceViaClipboardPaste(verifyNode, sourceText, result.text)
        if (pasted) {
            _lastStatus.value = "Translated via ${result.provider} (paste)"
            return InPlaceResult.Success(result.provider, result.usedFallback, "paste")
        }

        return fail("App blocked replacement. Highlight text → tap 'Translate (HF)' instead.")
    }

    private suspend fun replaceViaClipboardPaste(
        node: AccessibilityNodeInfo,
        sourceText: String,
        translatedText: String
    ): Boolean {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val originalClip: ClipData? = try {
            clipboard.primaryClip
        } catch (_: Exception) {
            null
        }

        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val selAll = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, sourceText.length)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selAll)
            delay(40)

            clipboard.setPrimaryClip(ClipData.newPlainText("Hinglish Flow", translatedText))
            delay(40)

            val ok = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            delay(350)

            // Restore original clipboard only if our temporary clip wasn't replaced by the user
            try {
                val currentLabel = clipboard.primaryClipDescription?.label?.toString()
                if (currentLabel == "Hinglish Flow") {
                    if (originalClip != null) {
                        clipboard.setPrimaryClip(originalClip)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    }
                }
            } catch (_: Exception) {
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Reads the last visible incoming message inside the active chat app ONLY when
     * the user explicitly triggers "Read Message" from the pill long-press menu.
     * Prefers foreign-script messages (Chinese, Japanese, Korean, Arabic, Russian, etc.)
     * and skips password fields, editable composer boxes, and short UI labels/timestamps.
     */
    fun readLastIncomingMessage(): String? {
        val appRoots = collectApplicationRoots()
        if (appRoots.isEmpty()) return null

        val editableBottom = run {
            val editCandidates = mutableListOf<AccessibilityNodeInfo>()
            for (root in appRoots) {
                collectEditableNodes(root, editCandidates, depth = 0, maxDepth = 18)
            }
            val focused = editCandidates.maxByOrNull { n ->
                val r = Rect()
                n.getBoundsInScreen(r)
                r.top
            }
            if (focused != null) {
                val r = Rect()
                focused.getBoundsInScreen(r)
                r.top
            } else {
                resources.displayMetrics.heightPixels
            }
        }

        val textCandidates = mutableListOf<Pair<String, Int>>() // text to bottomY
        val skipWords = setOf(
            "seen", "delivered", "sent", "typing...", "typing…", "online", "active now",
            "message...", "message…", "message", "type a message", "send", "camera", "reply",
            "yesterday", "today"
        )
        val timeRegex = Regex("^\\d{1,2}:\\d{2}(\\s*[apAP][mM])?$")

        for (root in appRoots) {
            collectIncomingTextNodes(root, textCandidates, editableBottom, skipWords, timeRegex, 0, 22)
        }
        if (textCandidates.isEmpty()) return null

        // Prefer the bottom-most message containing a foreign script (e.g. Chinese!)
        val foreign = textCandidates
            .filter { Prompts.detectForeignScript(it.first) != null }
            .maxByOrNull { it.second }
        if (foreign != null) return foreign.first

        // Otherwise return the bottom-most chat message above the input box
        return textCandidates.maxByOrNull { it.second }?.first
    }

    private fun collectIncomingTextNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<Pair<String, Int>>,
        editableTopY: Int,
        skipWords: Set<String>,
        timeRegex: Regex,
        depth: Int,
        maxDepth: Int
    ) {
        if (depth > maxDepth) return
        if (node.isPassword) return
        if (node.packageName?.toString() == packageName) return

        val editable = isEditableInput(node)
        if (!editable && node.isVisibleToUser) {
            val raw = getRealNodeText(node).trim()
            if (raw.length >= 2) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val low = raw.lowercase()
                val looksLikeMessage = rect.bottom in 140..editableTopY &&
                    raw !in skipWords &&
                    low !in skipWords &&
                    !timeRegex.matches(raw) &&
                    node.className?.toString()?.contains("Button", ignoreCase = true) != true
                if (looksLikeMessage) {
                    out.add(raw to rect.bottom)
                }
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            collectIncomingTextNodes(child, out, editableTopY, skipWords, timeRegex, depth + 1, maxDepth)
        }
    }

    private fun moveCursorToEnd(node: AccessibilityNodeInfo, length: Int) {
        val selArgs = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, length)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, length)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
    }

    private fun findTargetEditableNode(
        preferPackage: String? = null,
        preferViewId: String? = null
    ): AccessibilityNodeInfo? {
        val appRoots = collectApplicationRoots()

        // Tier 1: Exact focused editable input inside an application window
        for (root in appRoots) {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && isSafeTarget(focused, preferPackage)) {
                if (preferViewId == null || focused.viewIdResourceName == preferViewId) {
                    return focused
                }
            }
        }

        // Tier 2: Last focused editable viewId remembered before tapping the floating pill
        val viewIdToTry = preferViewId ?: lastFocusedViewId
        val pkgToTry = preferPackage ?: lastFocusedPackage
        if (!viewIdToTry.isNullOrBlank()) {
            for (root in appRoots) {
                val rootPkg = root.packageName?.toString().orEmpty()
                if (!pkgToTry.isNullOrEmpty() && rootPkg.isNotEmpty() && rootPkg != pkgToTry) continue
                val matches = root.findAccessibilityNodeInfosByViewId(viewIdToTry).orEmpty()
                val match = matches.firstOrNull { isSafeTarget(it, pkgToTry) && getRealNodeText(it).isNotBlank() }
                    ?: matches.firstOrNull { isSafeTarget(it, pkgToTry) }
                if (match != null) return match
            }
        }

        // Tier 3: Walk application window tree for editable non-password nodes with real text
        // (prefer focused node first, otherwise the bottom-most visible chat input box!)
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        for (root in appRoots) {
            collectEditableNodes(root, candidates, depth = 0, maxDepth = 18)
        }

        val filtered = candidates.filter { isSafeTarget(it, preferPackage) }
        val focusedWithText = filtered.firstOrNull { it.isFocused && getRealNodeText(it).isNotBlank() }
        if (focusedWithText != null) return focusedWithText

        val withText = filtered.filter { getRealNodeText(it).isNotBlank() }
        if (withText.isNotEmpty()) {
            return withText.maxByOrNull { node ->
                val rect = Rect()
                node.getBoundsInScreen(rect)
                rect.bottom
            }
        }

        return filtered.firstOrNull { it.isFocused } ?: filtered.firstOrNull()
    }

    private fun collectApplicationRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val seen = mutableSetOf<Int>()

        // Prefer active APPLICATION windows (skip soft keyboard IME, status bar, and our own overlay!)
        val allWindows = windows.orEmpty()
        val ordered = allWindows.sortedByDescending { win ->
            when {
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION && win.isActive -> 3
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION && win.isFocused -> 2
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION -> 1
                else -> 0
            }
        }
        for (win in ordered) {
            if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = win.root ?: continue
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg == packageName) continue
            if (seen.add(root.hashCode())) {
                roots.add(root)
            }
        }

        // Fallback to rootInActiveWindow if interactive windows list was empty
        rootInActiveWindow?.let { root ->
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg != packageName && seen.add(root.hashCode())) {
                roots.add(root)
            }
        }
        return roots
    }

    private fun collectEditableNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
        depth: Int,
        maxDepth: Int
    ) {
        if (depth > maxDepth) return
        if (!node.isPassword && isEditableInput(node)) {
            out.add(node)
        }
        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            collectEditableNodes(child, out, depth + 1, maxDepth)
        }
    }

    private fun isSafeTarget(node: AccessibilityNodeInfo, preferPackage: String?): Boolean {
        val pkg = node.packageName?.toString().orEmpty()
        if (pkg == packageName) return false
        if (!preferPackage.isNullOrEmpty() && pkg.isNotEmpty() && pkg != preferPackage) return false
        return !node.isPassword && isEditableInput(node) && node.isVisibleToUser
    }

    private fun isEditableInput(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return false
        if (node.isEditable) return true
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("EditText", ignoreCase = true) || cls.contains("AutoComplete", ignoreCase = true)) {
            return true
        }
        return node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
    }

    private fun getRealNodeText(node: AccessibilityNodeInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText) return ""
        return node.text?.toString().orEmpty()
    }

    private fun fail(message: String): InPlaceResult.Error {
        _lastStatus.value = message
        return InPlaceResult.Error(message)
    }

    companion object {
        @Volatile
        var instance: HinglishAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _lastStatus = MutableStateFlow("Not enabled yet")
        val lastStatus: StateFlow<String> = _lastStatus.asStateFlow()
    }
}
