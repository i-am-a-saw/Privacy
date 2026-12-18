package com.iamasaw.privacy.feature.chatlist

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.iamasaw.privacy.core.designsystem.theme.MessengerTheme
import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId
import java.time.Instant

@Preview(name = "Light", widthDp = 360, showBackground = true)
@Preview(
    name = "Dark",
    widthDp = 360,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ChatListPreview() {
    val now = Instant.parse("2026-12-03T12:00:00Z")
    val bob = User(UserId("bob"), "bob", "Bob Baker", null)
    val carol = User(UserId("carol"), "carol", "Carol", null)
    val rows =
        listOf(
            Conversation(
                ConversationId("one"),
                bob,
                "Hello from Bob!",
                now.minusSeconds(120),
                2,
            ),
            Conversation(ConversationId("two"), carol),
        )

    MessengerTheme {
        Surface {
            ChatListScreen(
                state = ChatListUiState(loading = false, conversations = rows),
                now = now,
                onOpenConversation = {},
                onNewChat = {},
                onManageContacts = {},
                onOpenPrivacy = {},
                onRetry = {},
            )
        }
    }
}
