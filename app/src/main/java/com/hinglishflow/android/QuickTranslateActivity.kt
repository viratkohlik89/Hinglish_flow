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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.engine.TranslationResult
import com.hinglishflow.android.service.HinglishAccessibilityService
import com.hinglishflow.android.ui.components.ProviderBadge
import com.hinglishflow.android.ui.components.ToneSelector
import com.hinglishflow.android.ui.theme.HinglishFlowTheme
import kotlinx.coroutines.launch

/**
 * Translucent bottom-sheet translator triggered by:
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
            val config by app.currentConfig.collectAsState()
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
    val scope = rememberCoroutineScope()
    val accessibilityOn = HinglishAccessibilityService.isConnected.collectAsState().value
    var selectedTone by remember { mutableStateOf(initialTone) }
    var isLoading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TranslationResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun runTranslate(tone: ToneMode) {
        if (sourceText.isBlank()) {
            errorMsg = if (!accessibilityOn) {
                "In-Place Replace (Accessibility) is OFF and clipboard is empty. Enable Accessibility so the HF pill can read chat boxes directly."
            } else {
                "No text found to translate. Select or copy Hinglish text first."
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
            .imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* consume touches inside sheet */ },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Hinglish Flow",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = sourceText.take(64).let { if (sourceText.length > 64) "$it…" else it }
                                .ifBlank { "Quick Translate" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                ToneSelector(
                    selected = selectedTone,
                    onSelect = { tone ->
                        if (tone != selectedTone) {
                            selectedTone = tone
                            runTranslate(tone)
                        }
                    }
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        when {
                            isLoading -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.2.dp)
                                Text("Translating…", style = MaterialTheme.typography.bodyMedium)
                            }

                            errorMsg != null -> Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )

                            result != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = result!!.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                ProviderBadge(
                                    label = "${result!!.provider} • ${result!!.durationMs}ms",
                                    isFallback = result!!.usedFallback
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            result?.text?.let {
                                onCopy(it)
                                copied = true
                            }
                        },
                        enabled = result != null && !isLoading,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (copied) "Copied!" else "Copy")
                    }

                    if (canReplace) {
                        Button(
                            onClick = { result?.text?.let(onReplace) },
                            enabled = result != null && !isLoading,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Replace")
                        }
                    } else if (sourceText.isBlank() && !accessibilityOn) {
                        Button(
                            onClick = onOpenAccessibility,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Enable")
                        }
                    } else {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Done")
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
