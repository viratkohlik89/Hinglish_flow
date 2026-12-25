package com.hinglishflow.android.ui.components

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.ui.theme.AmberFallback
import com.hinglishflow.android.ui.theme.RoseError
import com.hinglishflow.android.ui.theme.TealPrimary

@Composable
fun ProviderBadge(
    label: String,
    isFallback: Boolean = false,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val dotColor: Color
    val containerColor: Color
    when {
        isError -> {
            dotColor = RoseError
            containerColor = RoseError.copy(alpha = 0.14f)
        }
        isFallback -> {
            dotColor = AmberFallback
            containerColor = AmberFallback.copy(alpha = 0.16f)
        }
        else -> {
            dotColor = TealPrimary
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
