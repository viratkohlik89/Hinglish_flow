package com.hinglishflow.android.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.ui.TranslateUiState
import com.hinglishflow.android.ui.components.GlassCard
import com.hinglishflow.android.ui.components.HairlineDivider
import com.hinglishflow.android.ui.components.LanguageSelector
import com.hinglishflow.android.ui.components.ProviderBadge
import com.hinglishflow.android.ui.components.PulseDots
import com.hinglishflow.android.ui.components.ToneSelector
import com.hinglishflow.android.ui.components.springClickable
import com.hinglishflow.android.ui.theme.FlowTheme

private val STARTER_PROMPTS = listOf(
    "ye meko smjh nhi aara ye kya kru m",
    "hlo bhai kese ho",
    "你好，最近怎么样？",
    "bhai abhi thoda busy hu baad me baat krte h"
)

private val QUICK_CONVERT_LANGS = listOf(
    TargetLanguage.CHINESE,
    TargetLanguage.HINDI,
    TargetLanguage.JAPANESE,
    TargetLanguage.KOREAN,
    TargetLanguage.SPANISH,
    TargetLanguage.ENGLISH
)

@Composable
fun TranslateScreen(
    uiState: TranslateUiState,
    maxInputLength: Int,
    hapticsEnabled: Boolean,
    hasAnyApiKey: Boolean,
    onInputChange: (String) -> Unit,
    onToneSelected: (ToneMode) -> Unit,
    onTargetLanguageSelected: (TargetLanguage) -> Unit,
    onExplainLanguageToggle: (Boolean) -> Unit,
    onConvertOutputTo: (TargetLanguage) -> Unit,
    onToggleTheme: () -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onTranslate: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = FlowTheme.tokens
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val foreignLang = uiState.detectedForeignLanguage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal Editorial Header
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
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProviderBadge(
                    label = uiState.activeProviderLabel,
                    isFallback = uiState.isFallbackActive,
                    isError = !hasAnyApiKey,
                    modifier = if (!hasAnyApiKey) {
                        Modifier.springClickable { onOpenSettings() }
                    } else {
                        Modifier
                    }
                )

                Surface(
                    modifier = Modifier
                        .size(34.dp)
                        .springClickable(pressedScale = 0.88f) {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTheme()
                        },
                    shape = CircleShape,
                    color = tokens.surface,
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (tokens.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle theme",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Setup prompt if keys missing
        if (!hasAnyApiKey) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .springClickable { onOpenSettings() },
                shape = RoundedCornerShape(18.dp),
                color = tokens.accentContainer,
                border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Connect Gemini or Groq API key to begin →",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.accent
                    )
                }
            }
        }

        // Clean Studio Input Surface
        GlassCard(contentPadding = 18.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (foreignLang != null) "READ · ${foreignLang.uppercase()}" else "MESSAGE",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (foreignLang != null) tokens.accent else tokens.textTertiary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${uiState.inputText.length}/$maxInputLength",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textTertiary
                    )
                    Surface(
                        modifier = Modifier
                            .size(30.dp)
                            .springClickable(pressedScale = 0.88f) {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPaste()
                            },
                        shape = RoundedCornerShape(9.dp),
                        color = tokens.surfaceElevated
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = "Paste",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    if (uiState.inputText.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .size(30.dp)
                                .springClickable(pressedScale = 0.88f) { onClear() },
                            shape = RoundedCornerShape(9.dp),
                            color = tokens.surfaceElevated
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 104.dp, max = 220.dp)
            ) {
                if (uiState.inputText.isEmpty()) {
                    Text(
                        text = "type messy hinglish or paste chinese / any message…",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
                        color = tokens.textTertiary
                    )
                }
                BasicTextField(
                    value = uiState.inputText,
                    onValueChange = { if (it.length <= maxInputLength) onInputChange(it) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = 26.sp,
                        color = tokens.textPrimary
                    ),
                    cursorBrush = SolidColor(tokens.accent)
                )
            }

            Spacer(Modifier.height(12.dp))
            HairlineDivider()
            Spacer(Modifier.height(12.dp))

            // Bottom Action Bar inside composer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (foreignLang != null) {
                    // Instant English / Hinglish toggle when incoming foreign script is detected
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniToggleChip(
                            label = "English",
                            selected = !uiState.explainInHinglish,
                            onClick = { onExplainLanguageToggle(false) }
                        )
                        MiniToggleChip(
                            label = "Hinglish",
                            selected = uiState.explainInHinglish,
                            onClick = { onExplainLanguageToggle(true) }
                        )
                    }
                } else {
                    Text(
                        text = uiState.selectedTone.shortHint,
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 0.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    modifier = Modifier
                        .height(44.dp)
                        .springClickable(
                            enabled = !uiState.isTranslating,
                            pressedScale = 0.94f
                        ) {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTranslate()
                        },
                    shape = RoundedCornerShape(999.dp),
                    color = if (uiState.isTranslating) tokens.surfaceElevated else tokens.inkButtonBg
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = uiState.isTranslating,
                            transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(100)) },
                            label = "cta_state"
                        ) { busy ->
                            if (busy) {
                                PulseDots(color = tokens.accent)
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (foreignLang != null) "Read" else "Rewrite",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.inkButtonFg
                                    )
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Output Language Rail (only in outgoing mode)
        AnimatedVisibility(visible = foreignLang == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SEND IN",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textTertiary,
                    modifier = Modifier.padding(start = 4.dp)
                )
                LanguageSelector(
                    selected = uiState.selectedTargetLanguage,
                    onSelect = { lang ->
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTargetLanguageSelected(lang)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Floating Mode Rail
        AnimatedVisibility(visible = foreignLang == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "VIBE",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textTertiary,
                    modifier = Modifier.padding(start = 4.dp)
                )
                ToneSelector(
                    selected = uiState.selectedTone,
                    onSelect = { tone ->
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToneSelected(tone)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Starter Chips (only when empty)
        AnimatedVisibility(
            visible = uiState.inputText.isBlank(),
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "TRY ONE",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textTertiary,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STARTER_PROMPTS.forEach { sample ->
                        Surface(
                            modifier = Modifier.springClickable(pressedScale = 0.94f) {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onInputChange(sample)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.surface,
                            border = BorderStroke(1.dp, tokens.border)
                        ) {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Error Banner
        AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn(tween(150)) + slideInVertically { it / 4 },
            exit = fadeOut(tween(100))
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = tokens.errorContainer,
                border = BorderStroke(1.dp, tokens.errorAccent.copy(alpha = 0.35f))
            ) {
                Text(
                    text = uiState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.errorAccent,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }

        // Crisp Result Card + 2-Step Convert Bar (English -> Chinese!)
        AnimatedVisibility(
            visible = uiState.result != null,
            enter = fadeIn(tween(200)) + slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it / 3 },
            exit = fadeOut(tween(120))
        ) {
            val res = uiState.result
            if (res != null) {
                val badgeText = when {
                    res.fromCache -> "CACHE · 0 TOK"
                    res.skipped -> "LOCAL · 0 TOK"
                    else -> "${res.provider.uppercase()} · ${res.durationMs}ms"
                }
                GlassCard(contentPadding = 18.dp, accentBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        if (res.usedFallback) tokens.fallbackAccent else tokens.accent,
                                        CircleShape
                                    )
                            )
                            Text(
                                text = "OUTPUT · ${uiState.resultLanguage.shortCode}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textTertiary
                            )
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (res.usedFallback) tokens.fallbackAccent else tokens.accent
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    if (uiState.isConvertingOutput) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PulseDots(color = tokens.accent)
                            Text(
                                text = "Converting…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    } else {
                        Text(
                            text = res.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 19.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = tokens.textPrimary
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // 2-step conversion strip: convert English output straight to Chinese / etc.!
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "→",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textTertiary,
                            modifier = Modifier.padding(end = 2.dp)
                        )
                        QUICK_CONVERT_LANGS
                            .filter { it != uiState.resultLanguage }
                            .forEach { lang ->
                                Surface(
                                    modifier = Modifier.springClickable(
                                        enabled = !uiState.isConvertingOutput,
                                        pressedScale = 0.93f
                                    ) {
                                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onConvertOutputTo(lang)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(1.dp, tokens.border)
                                ) {
                                    Text(
                                        text = lang.label,
                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                                        color = tokens.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                    }

                    Spacer(Modifier.height(14.dp))
                    HairlineDivider()
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .springClickable(pressedScale = 0.94f) {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCopy()
                                },
                            shape = RoundedCornerShape(13.dp),
                            color = if (uiState.copiedFlag) tokens.accentContainer else tokens.surfaceElevated
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (uiState.copiedFlag) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = if (uiState.copiedFlag) tokens.accent else tokens.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.copiedFlag) "Copied" else "Copy",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (uiState.copiedFlag) tokens.accent else tokens.textPrimary
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .springClickable(pressedScale = 0.94f) { onShare() },
                            shape = RoundedCornerShape(13.dp),
                            color = tokens.surfaceElevated
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Share,
                                    contentDescription = null,
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Share",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tokens.textPrimary
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(42.dp)
                                .springClickable(pressedScale = 0.90f) {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTranslate()
                                },
                            shape = RoundedCornerShape(13.dp),
                            color = tokens.surfaceElevated
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Regenerate",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val tokens = FlowTheme.tokens
    Surface(
        modifier = Modifier.springClickable(pressedScale = 0.92f, onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) tokens.accentContainer else tokens.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) tokens.accent else tokens.border)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
            color = if (selected) tokens.accent else tokens.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
