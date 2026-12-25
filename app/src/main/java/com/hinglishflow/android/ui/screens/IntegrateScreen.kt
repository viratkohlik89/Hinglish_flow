package com.hinglishflow.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hinglishflow.android.service.FloatingBubbleService
import com.hinglishflow.android.service.HinglishAccessibilityService
import com.hinglishflow.android.ui.components.GlassCard
import com.hinglishflow.android.ui.components.ProviderBadge

@Composable
fun IntegrateScreen(
    onToggleBubble: (Boolean) -> Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val accessibilityConnected by HinglishAccessibilityService.isConnected.collectAsState()
    val accessibilityStatus by HinglishAccessibilityService.lastStatus.collectAsState()
    val bubbleRunning by FloatingBubbleService.isRunning.collectAsState()

    // Re-check overlay permission when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canOverlay = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Use Everywhere",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Translate directly inside WhatsApp, Instagram, Discord, Telegram, Gmail & Chrome.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. Floating Selection Menu (Built-in, zero permissions!)
        IntegrationCard(
            icon = Icons.Rounded.TextFields,
            title = "Text Selection Menu",
            badgeLabel = "Ready",
            isOk = true,
            description = "Select any Hinglish text in any app → tap 'Translate (HF)' in the popup bar. In editable fields, tap 'Replace' to swap it instantly."
        )

        // 2. Android Share Sheet (Built-in)
        IntegrationCard(
            icon = Icons.Rounded.Share,
            title = "Share Sheet",
            badgeLabel = "Ready",
            isOk = true,
            description = "Share any Hinglish message directly to Hinglish Flow to open the quick bottom-sheet translator."
        )

        // 3. Draggable Floating Pill (Overlay)
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BubbleChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Floating Translate Pill", style = MaterialTheme.typography.titleMedium)
                        ProviderBadge(
                            label = if (bubbleRunning) "Active" else if (canOverlay) "Ready" else "Permission needed",
                            isFallback = !canOverlay && !bubbleRunning,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                Switch(
                    checked = bubbleRunning,
                    onCheckedChange = { enable ->
                        val ok = onToggleBubble(enable)
                        if (!ok && enable) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        }
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Shows a sleek edge-snapping 'HF' pill over apps. Tap it anytime inside a chat box to translate in place (never presses Send).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!canOverlay) {
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Grant Overlay Permission")
                }
            }
        }

        // 4. Opt-in Accessibility Service for In-Place Replacement
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("In-Place Replacement", style = MaterialTheme.typography.titleMedium)
                    ProviderBadge(
                        label = if (accessibilityConnected) "Connected" else "Optional",
                        isFallback = !accessibilityConnected,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Lets the floating 'HF' pill read & replace the active message box directly. Strictly opt-in: never logs typing, ignores passwords, and only activates when you tap the pill.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Status: $accessibilityStatus",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (accessibilityConnected) "Manage Accessibility" else "Enable in Accessibility Settings")
            }
        }

        // 5. Quick Settings Shade Tile
        IntegrationCard(
            icon = Icons.Rounded.Tune,
            title = "Quick Settings Tile",
            badgeLabel = "Built-in",
            isOk = true,
            description = "Swipe down your notification shade → tap Edit (pencil icon) → drag the 'Hinglish Flow' tile in for instant 1-tap popup access."
        )

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun IntegrationCard(
    icon: ImageVector,
    title: String,
    badgeLabel: String,
    isOk: Boolean,
    description: String
) {
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                ProviderBadge(
                    label = badgeLabel,
                    isFallback = !isOk,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
