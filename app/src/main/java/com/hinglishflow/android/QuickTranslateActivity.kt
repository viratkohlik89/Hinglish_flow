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
 * Sleek translucent floating sheet triggered by:
 * 1. Android text selection popup menu (ACTION_PROCESS_TEXT -> "Translate (HF)")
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

@Composable
private fun QuickTranslateSheet(
    app: HinglishFlowApp,
    sourceText: String,
    initialTone: ToneMode,
    canReplace: Boolean,
    onReplace: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenAccessibility: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = FlowTheme.tokens
    val scope = rememberCoroutineScope()
    val accessibilityOn by HinglishAccessibilityService.isConnected.collectAsStateWithLifecycle()
    var selectedTone by remember { mutableStateOf(initialTone) }
    var isLoading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TranslationResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun runTranslate(tone: ToneMode) {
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
                result = app.translationEngine.translate(sourceText, tone)
            } catch (e: Exception) {
                errorMsg = e.message ?: "Translation failed."
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        runTranslate(selectedTone)
    }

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
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                append("flow")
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

                // Source preview quote with accent left bar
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

                // Scrollable Mode Rail
                ToneSelector(
                    selected = selectedTone,
                    onSelect = { tone ->
                        if (tone != selectedTone) {
                            selectedTone = tone
                            runTranslate(tone)
                        }
                    }
                )

                // Output Box
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.surfaceElevated.copy(alpha = 0.7f),
                    border = BorderStroke(
                        1.dp,
                        if (result != null) tokens.accent.copy(alpha = 0.35f) else tokens.border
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
                                    "Rewriting…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary
                                )
                            }

                            errorMsg != null -> Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.errorAccent
                            )

                            result != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = result!!.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 18.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "${result!!.provider.uppercase()} · ${result!!.durationMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (result!!.usedFallback) tokens.fallbackAccent else tokens.accent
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
                                enabled = result != null && !isLoading,
                                pressedScale = 0.95f
                            ) {
                                result?.text?.let {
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
                                enabled = !canReplace || (result != null && !isLoading),
                                pressedScale = 0.95f
                            ) {
                                when {
                                    canReplace -> result?.text?.let(onReplace)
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
