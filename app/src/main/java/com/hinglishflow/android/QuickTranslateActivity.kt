package com.hinglishflow.android

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hinglishflow.android.data.Prompts
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.engine.TranslationResult
import com.hinglishflow.android.service.HinglishAccessibilityService
import com.hinglishflow.android.ui.components.PulseDots
import com.hinglishflow.android.ui.components.ToneSelector
import com.hinglishflow.android.ui.components.springClickable
import com.hinglishflow.android.ui.theme.FlowTheme
import com.hinglishflow.android.ui.theme.HinglishFlowTheme
import kotlinx.coroutines.launch

/**
 * Translucent floating sheet triggered by:
 * 1. Android text selection popup menu (ACTION_PROCESS_TEXT -> "Translate (HF)")
 *    - Auto-detects foreign scripts (e.g. Chinese) -> enters Read Mode (English / Hinglish toggle!)
 *    - Editable Hinglish text -> rewrite + 1-tap "→ 中文" conversion + Replace!
 * 2. Android Share Sheet (ACTION_SEND)
 * 3. Quick Settings shade tile (uses clipboard text)
 */
class QuickTranslateActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as HinglishFlowApp
        val isReadOnly = intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true) ?: true
        val isProcessText = intent?.action == Intent.ACTION_PROCESS_TEXT

        val incomingText = when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            else -> readClipboardText()
        }

        val canReplaceInPlace = isProcessText && !isReadOnly

        setContent {
            val config by app.currentConfig.collectAsStateWithLifecycle()
            HinglishFlowTheme(themeMode = config.themeMode, adjustSystemBars = false) {
                QuickTranslateSheet(
                    app = app,
                    sourceText = incomingText,
                    initialTone = config.defaultTone,
                    initialTarget = config.targetLanguage,
                    canReplace = canReplaceInPlace,
                    onReplace = { translated ->
                        val resultIntent = Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, translated)
                        setResult(Activity.RESULT_OK, resultIntent)
                        finish()
                    },
                    onCopy = { translated ->
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Hinglish Flow Translation", translated))
                    },
                    onOpenAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    private fun readClipboardText(): String {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
    }
}

private val SHEET_CONVERT_LANGS = listOf(
    TargetLanguage.CHINESE,
    TargetLanguage.HINDI,
    TargetLanguage.JAPANESE,
    TargetLanguage.KOREAN,
    TargetLanguage.SPANISH
)

@Composable
private fun QuickTranslateSheet(
    app: HinglishFlowApp,
    sourceText: String,
    initialTone: ToneMode,
    initialTarget: TargetLanguage,
    canReplace: Boolean,
    onReplace: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenAccessibility: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = FlowTheme.tokens
    val scope = rememberCoroutineScope()
    val accessibilityOn by HinglishAccessibilityService.isConnected.collectAsStateWithLifecycle()
    val detectedForeign = remember(sourceText) { Prompts.detectForeignScript(sourceText) }

    var selectedTone by remember { mutableStateOf(initialTone) }
    var explainInHinglish by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TranslationResult?>(null) }
    var currentLang by remember { mutableStateOf(initialTarget) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun runTranslate(tone: ToneMode = selectedTone, inHinglish: Boolean = explainInHinglish) {
        if (sourceText.isBlank()) {
            errorMsg = if (!accessibilityOn) {
                "In-Place Replace (Accessibility) is off and clipboard is empty."
            } else {
                "Nothing selected or copied to rewrite."
            }
            return
        }
        isLoading = true
        errorMsg = null
        copied = false
        scope.launch {
            try {
                result = if (detectedForeign != null && !canReplace) {
                    app.translationEngine.understandForeign(sourceText, inHinglish)
                } else {
                    app.translationEngine.translate(sourceText, tone, currentLang)
                }
            } catch (e: Exception) {
                errorMsg = e.message ?: "Translation failed."
            } finally {
                isLoading = false
            }
        }
    }

    fun convertResultTo(lang: TargetLanguage) {
        val current = result?.text ?: return
        isLoading = true
        errorMsg = null
        copied = false
        scope.launch {
            try {
                result = app.translationEngine.convertToLanguage(current, lang, selectedTone)
                currentLang = lang
            } catch (e: Exception) {
                errorMsg = e.message ?: "Conversion failed."
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        runTranslate()
    }

    val readMode = detectedForeign != null && !canReplace

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onDismiss() }
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* consume touches inside sheet */ },
            shape = RoundedCornerShape(28.dp),
            color = tokens.surface,
            border = BorderStroke(1.dp, tokens.border),
            shadowElevation = 20.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Drag handle
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .background(tokens.border, CircleShape)
                    )
                }

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = tokens.textPrimary, fontWeight = FontWeight.Bold)) {
                                append("hinglish")
                            }
                            withStyle(SpanStyle(color = tokens.accent, fontWeight = FontWeight.Bold)) {
                                append(".")
                            }
                            withStyle(SpanStyle(color = tokens.textSecondary, fontWeight = FontWeight.Normal)) {
                                append(if (readMode && detectedForeign != null) "read $detectedForeign" else "flow")
                            }
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Surface(
                        modifier = Modifier
                            .size(30.dp)
                            .springClickable(pressedScale = 0.88f) { onDismiss() },
                        shape = CircleShape,
                        color = tokens.surfaceElevated
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Source quote
                if (sourceText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(tokens.border, CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = sourceText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            maxLines = 2
                        )
                    }
                }

                // Read Mode toggle OR Vibe Mode Rail
                if (readMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "English", true to "Simple Hinglish").forEach { (isHinglish, label) ->
                            val active = explainInHinglish == isHinglish
                            Surface(
                                modifier = Modifier.springClickable(pressedScale = 0.93f) {
                                    if (explainInHinglish != isHinglish) {
                                        explainInHinglish = isHinglish
                                        runTranslate(inHinglish = isHinglish)
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) tokens.accentContainer else tokens.surfaceElevated,
                                border = BorderStroke(1.dp, if (active) tokens.accent else tokens.border)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) tokens.accent else tokens.textSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                } else {
                    ToneSelector(
                        selected = selectedTone,
                        onSelect = { tone ->
                            if (tone != selectedTone) {
                                selectedTone = tone
                                runTranslate(tone = tone)
                            }
                        }
                    )
                }

                // Output Box
                val currentRes = result
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.surfaceElevated.copy(alpha = 0.7f),
                    border = BorderStroke(
                        1.dp,
                        if (currentRes != null) tokens.accent.copy(alpha = 0.35f) else tokens.border
                    )
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        when {
                            isLoading -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PulseDots(color = tokens.accent)
                                Text(
                                    if (readMode) "Reading…" else "Rewriting…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary
                                )
                            }

                            errorMsg != null -> Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.errorAccent
                            )

                            currentRes != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = currentRes.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 18.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = tokens.textPrimary
                                )
                                val tag = when {
                                    currentRes.fromCache -> "CACHE · 0 TOK"
                                    currentRes.skipped -> "LOCAL · 0 TOK"
                                    else -> "${currentRes.provider.uppercase()} · ${currentRes.durationMs}ms"
                                }
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (currentRes.usedFallback) tokens.fallbackAccent else tokens.accent
                                )
                            }
                        }
                    }
                }

                // 2-step conversion bar (English -> Chinese / etc.) when result is ready
                if (!readMode && currentRes != null && !isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("→", style = MaterialTheme.typography.labelLarge, color = tokens.textTertiary)
                        SHEET_CONVERT_LANGS
                            .filter { it != currentLang }
                            .forEach { lang ->
                                Surface(
                                    modifier = Modifier.springClickable(pressedScale = 0.93f) {
                                        convertResultTo(lang)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(1.dp, tokens.border)
                                ) {
                                    Text(
                                        text = lang.label,
                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                                        color = tokens.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                    }
                }

                // Action Capsules
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .springClickable(
                                enabled = currentRes != null && !isLoading,
                                pressedScale = 0.95f
                            ) {
                                currentRes?.text?.let {
                                    onCopy(it)
                                    copied = true
                                }
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = if (copied) tokens.accentContainer else tokens.surfaceElevated
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = if (copied) tokens.accent else tokens.textPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (copied) tokens.accent else tokens.textPrimary
                            )
                        }
                    }

                    val primaryLabel = when {
                        canReplace -> "Replace"
                        sourceText.isBlank() && !accessibilityOn -> "Enable"
                        else -> "Done"
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .springClickable(
                                enabled = !canReplace || (currentRes != null && !isLoading),
                                pressedScale = 0.95f
                            ) {
                                when {
                                    canReplace -> currentRes?.text?.let(onReplace)
                                    sourceText.isBlank() && !accessibilityOn -> onOpenAccessibility()
                                    else -> onDismiss()
                                }
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.inkButtonBg
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (canReplace) {
                                Icon(
                                    Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = primaryLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = tokens.inkButtonFg
                            )
                        }
                    }
                }
            }
        }
    }
}
