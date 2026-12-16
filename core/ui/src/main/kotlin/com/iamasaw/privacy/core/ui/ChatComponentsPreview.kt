package com.iamasaw.privacy.core.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.iamasaw.privacy.core.designsystem.theme.MessengerTheme
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageContent
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UserId
import java.time.Instant

/**
 * Previews the chat components in light and dark themes with an editable draft
 * and examples of every outgoing message status.
 */
@Preview(name = "Light", widthDp = 360, showBackground = true)
@Preview(name = "Dark", widthDp = 360, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ChatComponentsPreview() {
    val draft = remember { mutableStateOf("Hello!") }
    MessengerTheme {
        Surface {
            Column(modifier = Modifier.padding(8.dp)) {
                Avatar(displayName = "Alice Baker")
                DayHeader(label = "29 Nov 2026")
                MessageBubble(previewMessage(MessageStatus.SENT), false, "14:40")
                MessageStatus.entries.forEach { status ->
                    MessageBubble(previewMessage(status), true, "14:31", onRetry = {})
                }
                ComposerBar(draft.value, { draft.value = it }, { draft.value = "" })
            }
        }
    }
}

/** Creates a sample [Message] with [status] for the chat component preview. */
private fun previewMessage(status: MessageStatus) =
    Message(
        id = MessageId(status.name),
        status = status,
        content = MessageContent.Text("Hello!"),
        senderId = UserId("preview-user"),
        conversationId = ConversationId("preview-conversation"),
        localCreatedAt = Instant.EPOCH,
        serverCreatedAt = null,
    )
