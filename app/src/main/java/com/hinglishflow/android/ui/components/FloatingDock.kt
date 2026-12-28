package com.hinglishflow.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.ui.theme.FlowTheme

@Immutable
data class DockItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating capsule dock with a GPU-translated sliding active pill.
 */
@Composable
fun FloatingDock(
    items: List<DockItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = FlowTheme.tokens
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            shape = RoundedCornerShape(30.dp),
            color = tokens.surface.copy(alpha = if (tokens.isDark) 0.96f else 0.98f),
            border = BorderStroke(1.dp, tokens.border),
            shadowElevation = if (tokens.isDark) 18.dp else 10.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                val tabWidth = maxWidth / items.size.coerceAtLeast(1)
                val indicatorX by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "dock_indicator_x"
                )

                // Sliding active pill indicator
                Box(
                    modifier = Modifier
                        .width(tabWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = indicatorX.toPx()
                        }
                        .background(
                            color = tokens.inkButtonBg,
                            shape = RoundedCornerShape(25.dp)
                        )
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    items.forEach { item ->
                        val isSelected = item.route == selectedRoute
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) tokens.inkButtonFg else tokens.textSecondary,
                            animationSpec = tween(160),
                            label = "dock_fg"
                        )

                        Row(
                            modifier = Modifier
                                .width(tabWidth)
                                .fillMaxHeight()
                                .springClickable(pressedScale = 0.92f) { onSelect(item.route) },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = fg,
                                modifier = Modifier.size(19.dp)
                            )
                            if (isSelected) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
