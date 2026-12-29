package com.iamasaw.privacy.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageContent
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UndecryptableReason

/**
 * Displays [message] with [timeLabel] and a status icon for outgoing messages,
 * or a localized placeholder with the original timeline timestamp.
 * Tapping a failed outgoing bubble calls [onRetry] when provided.
 */
@Composable
fun MessageBubble(
    message: Message,
    isOutgoing: Boolean,
    timeLabel: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    val text =
        when (val content = message.content) {
            is MessageContent.Text -> {
                content.text
            }

            is MessageContent.Undecryptable -> {
                stringResource(
                    if (content.reason == UndecryptableReason.UNSUPPORTED_SUITE) {
                        R.string.chat_message_unsupported
                    } else {
                        R.string.chat_message_undecryptable
                    },
                )
            }

            is MessageContent.File -> {
                stringResource(R.string.chat_message_file)
            }

            is MessageContent.Image -> {
                stringResource(R.string.chat_message_image)
            }

            is MessageContent.Voice -> {
                stringResource(R.string.chat_message_voice)
            }
        }
    val colors = MaterialTheme.colorScheme
    val background = if (isOutgoing) colors.primaryContainer else colors.surfaceContainerHigh
    val foreground = if (isOutgoing) colors.onPrimaryContainer else colors.onSurface
    val canRetry = isOutgoing && message.status == MessageStatus.FAILED && onRetry != null
    val retryLabel = stringResource(R.string.chat_retry)
    val retryModifier =
        if (canRetry) {
            Modifier.clickable(role = Role.Button, onClickLabel = retryLabel) { onRetry.invoke() }
        } else {
            Modifier
        }

    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp).heightIn(min = 48.dp).then(retryModifier),
            shape = RoundedCornerShape(16.dp),
            color = background,
            contentColor = foreground,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(timeLabel, style = MaterialTheme.typography.labelSmall)
                    if (isOutgoing) {
                        MessageStatusIcon(status = message.status, tint = foreground)
                    }
                }
            }
        }
    }
}
