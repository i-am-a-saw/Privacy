package com.iamasaw.privacy.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iamasaw.privacy.core.model.MessageStatus

/**
 * Displays [status] as an icon with a localized accessibility label.
 * Uses [tint] by default, the theme's primary color for read, and the error color for failed.
 */
@Composable
internal fun MessageStatusIcon(
    status: MessageStatus,
    tint: Color,
) {
    val (drawable, description) =
        when (status) {
            MessageStatus.PENDING -> R.drawable.chat_status_pending to R.string.chat_status_pending
            MessageStatus.SENT -> R.drawable.chat_status_sent to R.string.chat_status_sent
            MessageStatus.DELIVERED -> R.drawable.chat_status_delivered to R.string.chat_status_delivered
            MessageStatus.READ -> R.drawable.chat_status_delivered to R.string.chat_status_read
            MessageStatus.FAILED -> R.drawable.chat_status_failed to R.string.chat_status_failed
        }
    val statusTint =
        when (status) {
            MessageStatus.READ -> MaterialTheme.colorScheme.primary
            MessageStatus.FAILED -> MaterialTheme.colorScheme.error
            else -> tint
        }

    Icon(
        painter = painterResource(drawable),
        contentDescription = stringResource(description),
        modifier = Modifier.size(16.dp),
        tint = statusTint,
    )
}
