package com.hinglishflow.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.PreferredProvider
import com.hinglishflow.android.data.ThemeMode
import com.hinglishflow.android.ui.TranslateUiState
import com.hinglishflow.android.ui.components.GlassCard
import com.hinglishflow.android.ui.components.HairlineDivider
import com.hinglishflow.android.ui.components.LanguageSelector
import com.hinglishflow.android.ui.components.PulseDots
import com.hinglishflow.android.ui.components.SectionLabel
import com.hinglishflow.android.ui.components.ToneSelector
import com.hinglishflow.android.ui.components.springClickable
import com.hinglishflow.android.ui.theme.FlowTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentConfig: AppConfig,
    uiState: TranslateUiState,
    onSave: (AppConfig) -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onClearCache: () -> Unit,
    onTestConnection: (AppConfig) -> Unit,
    onRefreshModels: (AppConfig) -> Unit
) {
    val tokens = FlowTheme.tokens
    var geminiKey by remember { mutableStateOf(currentConfig.geminiApiKey) }
    var groqKey by remember { mutableStateOf(currentConfig.groqApiKey) }
    var geminiModel by remember { mutableStateOf(currentConfig.geminiModel) }
    var groqModel by remember { mutableStateOf(currentConfig.groqModel) }
    var defaultTone by remember { mutableStateOf(currentConfig.defaultTone) }
    var targetLanguage by remember { mutableStateOf(currentConfig.targetLanguage) }
    var preferredProvider by remember { mutableStateOf(currentConfig.preferredProvider) }
    var cacheEnabled by remember { mutableStateOf(currentConfig.cacheEnabled) }
    var themeMode by remember { mutableStateOf(currentConfig.themeMode) }
    var timeoutSec by remember { mutableFloatStateOf(currentConfig.apiTimeoutSeconds.toFloat()) }
    var cooldownSec by remember { mutableFloatStateOf(currentConfig.geminiCooldownSeconds.toFloat()) }
    var autoCopy by remember { mutableStateOf(currentConfig.autoCopyResult) }
    var haptics by remember { mutableStateOf(currentConfig.hapticsEnabled) }

    var showGemKey by remember { mutableStateOf(false) }
    var showGroqKey by remember { mutableStateOf(false) }
    var gemDropdownExpanded by remember { mutableStateOf(false) }
    var groqDropdownExpanded by remember { mutableStateOf(false) }
    var keysHydrated by remember { mutableStateOf(false) }

    LaunchedEffect(currentConfig.themeMode) {
        themeMode = currentConfig.themeMode
    }
    LaunchedEffect(currentConfig.targetLanguage) {
        targetLanguage = currentConfig.targetLanguage
    }
    LaunchedEffect(currentConfig.geminiApiKey, currentConfig.groqApiKey) {
        if (!keysHydrated && (currentConfig.geminiApiKey.isNotEmpty() || currentConfig.groqApiKey.isNotEmpty())) {
            geminiKey = currentConfig.geminiApiKey
            groqKey = currentConfig.groqApiKey
            keysHydrated = true
        }
    }

    fun draftConfig() = currentConfig.copy(
        geminiApiKey = geminiKey.trim(),
        groqApiKey = groqKey.trim(),
        geminiModel = geminiModel.trim().ifEmpty { AppConfig.DEFAULT_GEMINI_MODEL },
        groqModel = groqModel.trim().ifEmpty { AppConfig.DEFAULT_GROQ_MODEL },
        defaultTone = defaultTone,
        targetLanguage = targetLanguage,
        preferredProvider = preferredProvider,
        cacheEnabled = cacheEnabled,
        themeMode = themeMode,
        apiTimeoutSeconds = timeoutSec.roundToInt().coerceIn(10, 60),
        geminiCooldownSeconds = cooldownSec.roundToInt().coerceIn(60, 1800),
        autoCopyResult = autoCopy,
        hapticsEnabled = haptics
    )

    val hasChanges by remember {
        derivedStateOf {
            geminiKey.trim() != currentConfig.geminiApiKey ||
                groqKey.trim() != currentConfig.groqApiKey ||
                geminiModel.trim() != currentConfig.geminiModel ||
                groqModel.trim() != currentConfig.groqModel ||
                defaultTone != currentConfig.defaultTone ||
                targetLanguage != currentConfig.targetLanguage ||
                preferredProvider != currentConfig.preferredProvider ||
                cacheEnabled != currentConfig.cacheEnabled ||
                timeoutSec.roundToInt() != currentConfig.apiTimeoutSeconds ||
                cooldownSec.roundToInt() != currentConfig.geminiCooldownSeconds ||
                autoCopy != currentConfig.autoCopyResult ||
                haptics != currentConfig.hapticsEnabled
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accent,
        unfocusedBorderColor = tokens.border,
        focusedContainerColor = tokens.surfaceElevated.copy(alpha = 0.55f),
        unfocusedContainerColor = tokens.surfaceElevated.copy(alpha = 0.35f),
        focusedLabelColor = tokens.accent,
        unfocusedLabelColor = tokens.textSecondary,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        cursorColor = tokens.accent
    )

    val stats = uiState.usageSnapshot

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.displaySmall,
                color = tokens.textPrimary
            )
            Text(
                text = "Compact prompts + local cache keep free API usage minimal.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }

        // Section: Today's Token Savings
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("TODAY'S SAVINGS")
            GlassCard(contentPadding = 16.dp, accentBorder = stats.cacheHits + stats.skippedCalls > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatCell("API CALLS", "${stats.apiCalls}", Modifier.weight(1f))
                    StatCell("CACHE HITS", "${stats.cacheHits}", Modifier.weight(1f))
                    StatCell("SKIPPED", "${stats.skippedCalls}", Modifier.weight(1f))
                    StatCell("~SAVED", "${stats.estTokensSaved}", Modifier.weight(1f), highlight = true)
                }
                Spacer(Modifier.height(10.dp))
                HairlineDivider()
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Gemini: ${stats.geminiCalls}  ·  Groq: ${stats.groqCalls}  ·  Cache: ${uiState.cacheEntries}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                    Surface(
                        modifier = Modifier.springClickable(pressedScale = 0.92f) { onClearCache() },
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, tokens.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear cache",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text("Clear", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                        }
                    }
                }
            }
        }

        // Section: AI Engine
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("AI ENGINE")
            GlassCard(contentPadding = 16.dp) {
                Text("Preferred Primary Provider", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceElevated, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PreferredProvider.entries.forEach { p ->
                        val selected = preferredProvider == p
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .springClickable(pressedScale = 0.94f) { preferredProvider = p },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) tokens.inkButtonBg else tokens.surfaceElevated
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${p.label} First",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) tokens.inkButtonFg else tokens.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Gemini API Key") },
                    placeholder = { Text("AIza…") },
                    singleLine = true,
                    colors = fieldColors,
                    visualTransformation = if (showGemKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showGemKey = !showGemKey }) {
                            Icon(
                                if (showGemKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle visibility",
                                tint = tokens.textSecondary
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(Modifier.height(10.dp))

                ExposedDropdownMenuBox(
                    expanded = gemDropdownExpanded,
                    onExpandedChange = { gemDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = geminiModel,
                        onValueChange = { geminiModel = it },
                        label = { Text("Gemini Model") },
                        singleLine = true,
                        colors = fieldColors,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = gemDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable),
                        shape = RoundedCornerShape(14.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = gemDropdownExpanded,
                        onDismissRequest = { gemDropdownExpanded = false }
                    ) {
                        uiState.geminiModels.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = {
                                    geminiModel = model
                                    gemDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HairlineDivider()
                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = groqKey,
                    onValueChange = { groqKey = it },
                    label = { Text("Groq Fallback Key") },
                    placeholder = { Text("gsk_…") },
                    singleLine = true,
                    colors = fieldColors,
                    visualTransformation = if (showGroqKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showGroqKey = !showGroqKey }) {
                            Icon(
                                if (showGroqKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle visibility",
                                tint = tokens.textSecondary
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(Modifier.height(10.dp))

                ExposedDropdownMenuBox(
                    expanded = groqDropdownExpanded,
                    onExpandedChange = { groqDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = groqModel,
                        onValueChange = { groqModel = it },
                        label = { Text("Groq Model") },
                        singleLine = true,
                        colors = fieldColors,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = groqDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable),
                        shape = RoundedCornerShape(14.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = groqDropdownExpanded,
                        onDismissRequest = { groqDropdownExpanded = false }
                    ) {
                        uiState.groqModels.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = {
                                    groqModel = model
                                    groqDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .springClickable(
                                enabled = !uiState.isTestingConnection && !uiState.isRefreshingModels,
                                pressedScale = 0.95f
                            ) { onTestConnection(draftConfig()) },
                        shape = RoundedCornerShape(13.dp),
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, tokens.border)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (uiState.isTestingConnection) {
                                PulseDots(color = tokens.accent, dotSize = 5.dp, spacing = 4.dp)
                            } else {
                                Icon(
                                    Icons.Rounded.WifiTethering,
                                    contentDescription = null,
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Test Keys", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .springClickable(
                                enabled = !uiState.isTestingConnection && !uiState.isRefreshingModels,
                                pressedScale = 0.95f
                            ) { onRefreshModels(draftConfig()) },
                        shape = RoundedCornerShape(13.dp),
                        color = tokens.surfaceElevated,
                        border = BorderStroke(1.dp, tokens.border)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (uiState.isRefreshingModels) {
                                PulseDots(color = tokens.accent, dotSize = 5.dp, spacing = 4.dp)
                            } else {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Models", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.testResults.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .background(tokens.surfaceElevated.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.testResults.forEach { (provider, status) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(
                                            if (status.ok) tokens.accent else tokens.errorAccent,
                                            CircleShape
                                        )
                                )
                                Text(
                                    text = provider.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.ok) tokens.accent else tokens.errorAccent,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Appearance & Feel
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("APPEARANCE & DEFAULTS")
            GlassCard(contentPadding = 16.dp) {
                Text("Theme", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceElevated, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = themeMode == mode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .springClickable(pressedScale = 0.94f) {
                                    themeMode = mode
                                    onThemeSelected(mode)
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) tokens.inkButtonBg else tokens.surfaceElevated
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) tokens.inkButtonFg else tokens.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("Default Output Language", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Spacer(Modifier.height(8.dp))
                LanguageSelector(selected = targetLanguage, onSelect = { targetLanguage = it })

                Spacer(Modifier.height(16.dp))
                Text("Default Vibe", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Spacer(Modifier.height(8.dp))
                ToneSelector(selected = defaultTone, onSelect = { defaultTone = it })
                Spacer(Modifier.height(4.dp))
                Text(
                    text = defaultTone.shortHint,
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Normal),
                    color = tokens.textSecondary
                )

                Spacer(Modifier.height(14.dp))
                HairlineDivider()
                Spacer(Modifier.height(12.dp))

                ToggleRow(
                    title = "Local phrase cache",
                    subtitle = "Reuses repeated messages instantly (0 tokens)",
                    checked = cacheEnabled,
                    onCheckedChange = { cacheEnabled = it }
                )
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    title = "Auto-copy output",
                    subtitle = "Copies output straight to clipboard",
                    checked = autoCopy,
                    onCheckedChange = { autoCopy = it }
                )
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    title = "Haptic feedback",
                    subtitle = "Tactile click on mode switch & actions",
                    checked = haptics,
                    onCheckedChange = { haptics = it }
                )
            }
        }

        // Section: Limits
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("ENGINE LIMITS")
            GlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("API Timeout", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                    Text(
                        "${timeoutSec.roundToInt()}s (min 10s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                }
                Slider(
                    value = timeoutSec,
                    onValueChange = { timeoutSec = it },
                    valueRange = 10f..60f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = tokens.accent,
                        activeTrackColor = tokens.accent
                    )
                )

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Gemini Cooldown", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                    Text(
                        "${cooldownSec.roundToInt()}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                }
                Slider(
                    value = cooldownSec,
                    onValueChange = { cooldownSec = it },
                    valueRange = 60f..1800f,
                    steps = 28,
                    colors = SliderDefaults.colors(
                        thumbColor = tokens.accent,
                        activeTrackColor = tokens.accent
                    )
                )
            }
        }

        // Save Action Button
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .springClickable(pressedScale = 0.96f) { onSave(draftConfig()) },
            shape = RoundedCornerShape(16.dp),
            color = if (hasChanges) tokens.accent else tokens.inkButtonBg
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (hasChanges) tokens.onAccent else tokens.inkButtonFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasChanges) "Save Changes" else "Settings Saved",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (hasChanges) tokens.onAccent else tokens.inkButtonFg
                )
            }
        }

        // Compact Privacy Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Rounded.Security,
                contentDescription = null,
                tint = tokens.textTertiary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Zero keylogging, zero chat history, password fields skipped. API keys are encrypted locally in Android Keystore.",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = tokens.textTertiary
            )
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val tokens = FlowTheme.tokens
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) tokens.accent else tokens.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = tokens.textTertiary,
            maxLines = 1
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = FlowTheme.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = tokens.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tokens.onAccent,
                checkedTrackColor = tokens.accent
            )
        )
    }
}
