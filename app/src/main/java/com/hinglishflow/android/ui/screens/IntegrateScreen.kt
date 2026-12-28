package com.hinglishflow.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hinglishflow.android.service.FloatingBubbleService
import com.hinglishflow.android.service.HinglishAccessibilityService
import com.hinglishflow.android.ui.components.GlassCard
import com.hinglishflow.android.ui.components.HairlineDivider
import com.hinglishflow.android.ui.components.SectionLabel
import com.hinglishflow.android.ui.components.springClickable
import com.hinglishflow.android.ui.theme.FlowTheme

@Composable
fun IntegrateScreen(
    onToggleBubble: (Boolean) -> Boolean
) {
    val tokens = FlowTheme.tokens
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val accessibilityConnected by HinglishAccessibilityService.isConnected.collectAsStateWithLifecycle()
    val accessibilityStatus by HinglishAccessibilityService.lastStatus.collectAsStateWithLifecycle()
    val bubbleRunning by FloatingBubbleService.isRunning.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canOverlay = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeCount = 1 + (if (bubbleRunning) 1 else 0) + (if (accessibilityConnected) 1 else 0)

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
                text = "Apps",
                style = MaterialTheme.typography.displaySmall,
                color = tokens.textPrimary
            )
            Text(
                text = "Use Hinglish Flow seamlessly inside WhatsApp, Instagram, Discord & Telegram.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }

        // System Readiness Hero Strip
        GlassCard(contentPadding = 18.dp, accentBorder = activeCount == 3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SYSTEM READINESS",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textTertiary
                )
                Text(
                    text = "$activeCount / 3 ACTIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activeCount == 3) tokens.accent else tokens.textSecondary
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReadinessSegment(label = "Select", active = true, modifier = Modifier.weight(1f))
                ReadinessSegment(label = "Pill", active = bubbleRunning, modifier = Modifier.weight(1f))
                ReadinessSegment(label = "In-Place", active = accessibilityConnected, modifier = Modifier.weight(1f))
            }
        }

        // Grouped Controls — In-Chat Power Features
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("LIVE IN-CHAT")
            GlassCard(contentPadding = 0.dp) {
                // Floating Pill Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SquircleIcon(icon = Icons.Rounded.BubbleChart, highlighted = bubbleRunning)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Floating HF Pill",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (bubbleRunning) {
                                "Active · edge-snapping overlay"
                            } else if (canOverlay) {
                                "Ready · tap switch to show pill"
                            } else {
                                "Needs 'Display over other apps'"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (bubbleRunning) tokens.accent else tokens.textSecondary
                        )
                    }
                    Switch(
                        checked = bubbleRunning,
                        onCheckedChange = { enable ->
                            val ok = onToggleBubble(enable)
                            if (!ok && enable) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.onAccent,
                            checkedTrackColor = tokens.accent
                        )
                    )
                }

                HairlineDivider(modifier = Modifier.padding(start = 68.dp))

                // Accessibility In-Place Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .springClickable(pressedScale = 0.985f) {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SquircleIcon(icon = Icons.Rounded.AccessibilityNew, highlighted = accessibilityConnected)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "In-Place Replace",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (accessibilityConnected) accessibilityStatus else "Tap to enable in Accessibility",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (accessibilityConnected) tokens.accent else tokens.textSecondary,
                            maxLines = 2
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = tokens.textTertiary
                    )
                }
            }
        }

        // Grouped Controls — Built-in Zero-Permission Methods
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("BUILT-IN (ZERO SETUP)")
            GlassCard(contentPadding = 0.dp) {
                StaticFeatureRow(
                    icon = Icons.Rounded.TextFields,
                    title = "Text Selection Menu",
                    subtitle = "Highlight Hinglish anywhere → tap 'Translate (HF)'"
                )
                HairlineDivider(modifier = Modifier.padding(start = 68.dp))
                StaticFeatureRow(
                    icon = Icons.Rounded.Share,
                    title = "Share Sheet",
                    subtitle = "Share any text directly to Hinglish Flow"
                )
                HairlineDivider(modifier = Modifier.padding(start = 68.dp))
                StaticFeatureRow(
                    icon = Icons.Rounded.Tune,
                    title = "Quick Settings Tile",
                    subtitle = "Swipe shade → Edit → drag 'Hinglish Flow' in"
                )
            }
        }
    }
}

@Composable
private fun ReadinessSegment(label: String, active: Boolean, modifier: Modifier = Modifier) {
    val tokens = FlowTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(
                    color = if (active) tokens.accent else tokens.surfaceElevated,
                    shape = RoundedCornerShape(999.dp)
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) tokens.textPrimary else tokens.textTertiary
        )
    }
}

@Composable
private fun SquircleIcon(icon: ImageVector, highlighted: Boolean) {
    val tokens = FlowTheme.tokens
    Surface(
        modifier = Modifier.size(38.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) tokens.accentContainer else tokens.surfaceElevated,
        border = BorderStroke(
            1.dp,
            if (highlighted) tokens.accent.copy(alpha = 0.35f) else tokens.border
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) tokens.accent else tokens.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun StaticFeatureRow(icon: ImageVector, title: String, subtitle: String) {
    val tokens = FlowTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SquircleIcon(icon = icon, highlighted = true)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
        }
        Text(
            text = "ON",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.accent
        )
    }
}
