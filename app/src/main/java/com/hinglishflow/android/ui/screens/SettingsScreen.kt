package com.hinglishflow.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.ThemeMode
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.ui.TranslateUiState
import com.hinglishflow.android.ui.components.GlassCard
import com.hinglishflow.android.ui.components.ProviderBadge
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentConfig: AppConfig,
    uiState: TranslateUiState,
    onSave: (AppConfig) -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onTestConnection: (AppConfig) -> Unit,
    onRefreshModels: (AppConfig) -> Unit
) {
    var geminiKey by remember { mutableStateOf(currentConfig.geminiApiKey) }
    var groqKey by remember { mutableStateOf(currentConfig.groqApiKey) }
    var geminiModel by remember { mutableStateOf(currentConfig.geminiModel) }
    var groqModel by remember { mutableStateOf(currentConfig.groqModel) }
    var defaultTone by remember { mutableStateOf(currentConfig.defaultTone) }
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
        themeMode = themeMode,
        apiTimeoutSeconds = timeoutSec.roundToInt().coerceIn(10, 60),
        geminiCooldownSeconds = cooldownSec.roundToInt().coerceIn(60, 1800),
        autoCopyResult = autoCopy,
        hapticsEnabled = haptics
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Keys are encrypted on-device with Android Keystore.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // AI Providers Card
        GlassCard {
            Text("AI Providers & Keys", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text("Gemini API Key (Primary)") },
                placeholder = { Text("AIza…") },
                singleLine = true,
                visualTransformation = if (showGemKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGemKey = !showGemKey }) {
                        Icon(
                            if (showGemKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle visibility"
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

            OutlinedTextField(
                value = groqKey,
                onValueChange = { groqKey = it },
                label = { Text("Groq API Key (Fallback)") },
                placeholder = { Text("gsk_…") },
                singleLine = true,
                visualTransformation = if (showGroqKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGroqKey = !showGroqKey }) {
                        Icon(
                            if (showGroqKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle visibility"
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

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = { onTestConnection(draftConfig()) },
                    enabled = !uiState.isTestingConnection && !uiState.isRefreshingModels,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (uiState.isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Test")
                }
                FilledTonalButton(
                    onClick = { onRefreshModels(draftConfig()) },
                    enabled = !uiState.isTestingConnection && !uiState.isRefreshingModels,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (uiState.isRefreshingModels) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Models")
                }
            }

            if (uiState.testResults.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.testResults.forEach { (provider, status) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ProviderBadge(
                                    label = provider,
                                    isError = !status.ok
                                )
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Appearance & Behavior Card
        GlassCard {
            Text("Appearance & Defaults", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))

            Text("Theme", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = {
                            themeMode = mode
                            onThemeSelected(mode)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = ThemeMode.entries.size)
                    ) {
                        Text(mode.label)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Default Tone", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ToneMode.entries.forEachIndexed { idx, tone ->
                    SegmentedButton(
                        selected = defaultTone == tone,
                        onClick = { defaultTone = tone },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = ToneMode.entries.size)
                    ) {
                        Text(tone.label)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-copy translation", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Copies English output to clipboard immediately",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoCopy, onCheckedChange = { autoCopy = it })
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Haptic feedback", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Subtle vibration on tone switch & translate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = haptics, onCheckedChange = { haptics = it })
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "API Timeout: ${timeoutSec.roundToInt()}s (Gemini min 10s)",
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = timeoutSec,
                onValueChange = { timeoutSec = it },
                valueRange = 10f..60f,
                steps = 9
            )

            Text(
                text = "Gemini Cooldown: ${cooldownSec.roundToInt()}s",
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = cooldownSec,
                onValueChange = { cooldownSec = it },
                valueRange = 60f..1800f,
                steps = 28
            )
        }

        // Save CTA
        Button(
            onClick = { onSave(draftConfig()) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save Settings", style = MaterialTheme.typography.titleMedium)
        }

        // Privacy Info Card
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Privacy & Security", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "• Text is sent to Gemini or Groq ONLY when you explicitly trigger translation.\n" +
                    "• No keylogging, no analytics, no chat history stored.\n" +
                    "• Password fields are always skipped.\n" +
                    "• API keys are encrypted with Android Keystore AES-256-GCM.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}
