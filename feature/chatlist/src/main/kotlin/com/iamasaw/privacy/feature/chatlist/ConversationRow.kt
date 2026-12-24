package com.iamasaw.privacy.feature.chatlist

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Badge
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.ui.Avatar
import java.time.Instant
import com.iamasaw.privacy.core.ui.R as CoreUiR

private const val MAX_UNREAD_COUNT = 99

/** Shows a chat's latest preview or rejection placeholder, timestamp, and unread count. */
@Composable
internal fun ConversationRow(
    conversation: Conversation,
    now: Instant,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = {
            Text(
                conversation.peer.displayName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                if (conversation.lastMessageUndecryptable) {
                    stringResource(CoreUiR.string.chat_message_undecryptable)
                } else {
                    conversation.lastMessagePreview ?: stringResource(R.string.chatlist_no_messages)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = { Avatar(conversation.peer.displayName) },
        trailingContent = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                conversation.lastMessageAt?.let { timestamp ->
                    val age = now.toEpochMilli() - timestamp.toEpochMilli()
                    val label =
                        if (age < DateUtils.MINUTE_IN_MILLIS) {
                            stringResource(R.string.chatlist_now)
                        } else {
                            DateUtils
                                .getRelativeTimeSpanString(
                                    timestamp.toEpochMilli(),
                                    now.toEpochMilli(),
                                    DateUtils.MINUTE_IN_MILLIS,
                                    DateUtils.FORMAT_ABBREV_RELATIVE,
                                ).toString()
                        }
                    Text(label, style = MaterialTheme.typography.labelSmall)
                }

                if (conversation.unreadCount > 0) {
                    val description =
                        pluralStringResource(
                            R.plurals.chatlist_unread,
                            conversation.unreadCount,
                            conversation.unreadCount,
                        )
                    Badge(
                        modifier =
                            Modifier.clearAndSetSemantics {
                                contentDescription = description
                            },
                    ) {
                        Text(
                            if (conversation.unreadCount > MAX_UNREAD_COUNT) {
                                stringResource(R.string.chatlist_many_unread)
                            } else {
                                conversation.unreadCount.toString()
                            },
                        )
                    }
                }
            }
        },
    )
}
