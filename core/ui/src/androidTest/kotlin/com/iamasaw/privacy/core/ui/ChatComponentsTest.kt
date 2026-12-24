package com.iamasaw.privacy.core.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.designsystem.theme.MessengerTheme
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageContent
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UndecryptableReason
import com.iamasaw.privacy.core.model.UserId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ChatComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val sendLabel get() = context.getString(R.string.chat_send)
    private val inputLabel get() = context.getString(R.string.chat_message_label)

    @Test
    fun blankAndDisabledComposerCannotSend() {
        val text = mutableStateOf("   ")
        val enabled = mutableStateOf(true)
        compose.setContent {
            MessengerTheme {
                ComposerBar(text.value, { text.value = it }, {}, enabled = enabled.value)
            }
        }

        compose.onNodeWithText(sendLabel).assertIsNotEnabled()
        compose.runOnIdle {
            text.value = "Hello"
            enabled.value = false
        }
        compose.onNodeWithText(sendLabel).assertIsNotEnabled()
        compose.onNodeWithText(inputLabel).assertIsNotEnabled()
    }

    @Test
    fun sendButtonUsesCurrentTextAndDoesNotClearIt() {
        val text = mutableStateOf("")
        val sent = mutableListOf<String>()
        compose.setContent {
            MessengerTheme {
                ComposerBar(text.value, { text.value = it }, { sent.add(text.value) })
            }
        }

        compose.onNodeWithText(inputLabel).performTextInput("Hello")
        compose.onNodeWithText(sendLabel).performClick()
        compose.runOnIdle { assertEquals(listOf("Hello"), sent) }
        compose.onNodeWithText(inputLabel).assertTextContains("Hello")
    }

    @Test
    fun keyboardSendInvokesCallbackOnce() {
        var sends = 0
        compose.setContent {
            MessengerTheme {
                ComposerBar("Hello", {}, { sends++ })
            }
        }

        compose.onNodeWithText(inputLabel).performImeAction()
        compose.runOnIdle { assertEquals(1, sends) }
    }

    @Test
    fun failedOutgoingMessageCanRetry() {
        var retries = 0
        compose.setContent {
            MessengerTheme {
                MessageBubble(message(MessageStatus.FAILED), true, "12:00", onRetry = { retries++ })
            }
        }

        compose.onNode(hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun incomingMessageHasNoStatusOrRetryAction() {
        compose.setContent {
            MessengerTheme {
                MessageBubble(message(MessageStatus.FAILED), false, "12:00", onRetry = {})
            }
        }

        compose.onNodeWithText("Hello").assertExists()
        compose.onNode(hasClickAction()).assertDoesNotExist()
        compose
            .onNodeWithContentDescription(context.getString(R.string.chat_status_failed))
            .assertDoesNotExist()
    }

    /** Shows a localized placeholder and keeps the timestamp when message content is rejected. */
    @Test
    fun undecryptableMessageShowsPlaceholderAndTimestamp() {
        val reason = mutableStateOf(UndecryptableReason.INVALID_SIGNATURE)
        compose.setContent {
            MessengerTheme {
                MessageBubble(
                    message = message(MessageStatus.SENT).copy(content = MessageContent.Undecryptable(reason.value)),
                    isOutgoing = false,
                    timeLabel = "12:00",
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.chat_message_undecryptable)).assertExists()
        compose.onNodeWithText("12:00").assertExists()
        compose.onNodeWithText("Hello").assertDoesNotExist()

        compose.runOnIdle { reason.value = UndecryptableReason.UNSUPPORTED_SUITE }
        compose.onNodeWithText(context.getString(R.string.chat_message_unsupported)).assertExists()
    }

    @Test
    fun outgoingStatusesHaveAccessibleDescriptions() {
        val status = mutableStateOf(MessageStatus.PENDING)
        val labels =
            listOf(
                MessageStatus.PENDING to R.string.chat_status_pending,
                MessageStatus.SENT to R.string.chat_status_sent,
                MessageStatus.DELIVERED to R.string.chat_status_delivered,
                MessageStatus.READ to R.string.chat_status_read,
                MessageStatus.FAILED to R.string.chat_status_failed,
            )
        compose.setContent {
            MessengerTheme {
                MessageBubble(message(status.value), true, "12:00")
            }
        }

        labels.forEach { (value, label) ->
            compose.runOnIdle { status.value = value }
            compose
                .onNodeWithContentDescription(context.getString(label), useUnmergedTree = true)
                .assertExists()
        }
    }

    private fun message(status: MessageStatus) =
        Message(
            id = MessageId("message"),
            status = status,
            content = MessageContent.Text("Hello"),
            senderId = UserId("sender"),
            conversationId = ConversationId("conversation"),
            localCreatedAt = Instant.EPOCH,
            serverCreatedAt = null,
        )
}
