package com.hinglishflow.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.ui.theme.FlowTheme

@Composable
fun ProviderBadge(
    label: String,
    isFallback: Boolean = false,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = FlowTheme.tokens
    val dotColor = when {
        isError -> tokens.errorAccent
        isFallback -> tokens.fallbackAccent
        else -> tokens.accent
    }
    val bgColor = when {
        isError -> tokens.errorContainer
        isFallback -> tokens.fallbackContainer
        else -> tokens.surface
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, if (isError || isFallback) dotColor.copy(alpha = 0.35f) else tokens.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isError || isFallback) dotColor else tokens.textPrimary,
                maxLines = 1
            )
        }
    }
}
