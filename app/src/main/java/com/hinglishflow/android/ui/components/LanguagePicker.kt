package com.hinglishflow.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.ui.theme.FlowTheme

@Composable
fun LanguageSelector(
    selected: TargetLanguage,
    onSelect: (TargetLanguage) -> Unit,
    modifier: Modifier = Modifier,
    languages: List<TargetLanguage> = TargetLanguage.entries
) {
    val tokens = FlowTheme.tokens
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        languages.forEach { lang ->
            val isSelected = lang == selected
            Surface(
                modifier = Modifier.springClickable(pressedScale = 0.93f) { onSelect(lang) },
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) tokens.accentContainer else tokens.surface,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) tokens.accent else tokens.border
                )
            ) {
                Text(
                    text = lang.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) tokens.accent else tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    maxLines = 1
                )
            }
        }
    }
}
