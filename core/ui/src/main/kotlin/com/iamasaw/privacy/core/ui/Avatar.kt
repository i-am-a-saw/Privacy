package com.iamasaw.privacy.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Displays a circular avatar with up to two initials from [displayName].
 * Uses [description] as the accessibility label when provided.
 */
@Composable
fun Avatar(
    displayName: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    description: String? = null,
) {
    val initials =
        displayName
            .trim()
            .split(Regex("\\s+"))
            .filter(String::isNotEmpty)
            .take(2)
            .joinToString(". ", "", ".") { String(Character.toChars(it.codePointAt(0))) }
            .uppercase(Locale.ROOT)
            .ifEmpty { "?" }

    Surface(
        modifier =
            modifier.size(size).clearAndSetSemantics {
                description?.let { contentDescription = it }
            },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(initials, style = MaterialTheme.typography.titleSmall)
        }
    }
}
