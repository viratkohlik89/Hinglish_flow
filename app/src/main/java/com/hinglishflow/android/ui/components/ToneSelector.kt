package com.hinglishflow.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.ui.theme.FlowTheme

/**
 * Clean floating Mode Rail with spring press feedback and minimal active dot indicator.
 */
@Composable
fun ToneSelector(
    selected: ToneMode,
    onSelect: (ToneMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = FlowTheme.tokens

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToneMode.entries.forEach { tone ->
            val isSelected = tone == selected
            Surface(
                modifier = Modifier.springClickable(pressedScale = 0.93f) { onSelect(tone) },
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) tokens.inkButtonBg else tokens.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) tokens.inkButtonBg else tokens.border
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(tokens.accent, CircleShape)
                        )
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(
                        text = tone.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) tokens.inkButtonFg else tokens.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
