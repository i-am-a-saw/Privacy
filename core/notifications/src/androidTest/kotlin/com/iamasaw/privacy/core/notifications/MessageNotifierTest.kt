package com.iamasaw.privacy.core.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.model.ConversationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessageNotifierTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val notifier = MessageNotifier(context)
    private val conversation =
        ConversationNotification(
            ConversationId("4f4ec5b8-0477-4ecc-a1df-297251c8b267"),
            listOf(
                NotificationMessage("Bob", "Later", 2_000L),
                NotificationMessage("Bob", "Earlier", 1_000L),
            ),
        )

    @Test
    fun registersBothChannels() {
        NotificationChannels.register(context)

        val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
        val messagesChannel = manager.getNotificationChannel(NotificationChannels.MESSAGES)
        val otherChannel = manager.getNotificationChannel(NotificationChannels.OTHER)
        assertEquals(context.getString(R.string.notifications_channel_messages), messagesChannel?.name?.toString())
        assertEquals(context.getString(R.string.notifications_channel_other), otherChannel?.name?.toString())
    }

    @Test
    fun visiblePreviewUsesChronologicalMessagingStyle() {
        val notification = notifier.buildConversationNotification(conversation, hideMessageContent = false)
        val style = requireNotNull(NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification))

        assertEquals(listOf("Earlier", "Later"), style.messages.map { it.text.toString() })
        assertEquals(
            "Bob",
            style.messages
                .last()
                .person
                ?.name
                ?.toString(),
        )
        assertFalse(style.isGroupConversation)
    }

    @Test
    fun hiddenPreviewUsesGenericContentThroughout() {
        val notification = notifier.buildConversationNotification(conversation, hideMessageContent = true)
        val style = requireNotNull(NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification))
        val appName = context.getString(R.string.notifications_title)
        val genericText = context.getString(R.string.notifications_new_message)
        val preview = style.messages.single()

        assertEquals(appName, preview.person?.name?.toString())
        assertEquals(genericText, preview.text.toString())
        assertEquals(appName, notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(genericText, notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    @Test
    fun publicVersionIsRedactedEvenWhenPreviewIsVisible() {
        val notification = notifier.buildConversationNotification(conversation, hideMessageContent = false)
        val publicVersion = requireNotNull(notification.publicVersion)

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(
            context.getString(R.string.notifications_title),
            publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        assertEquals(
            context.getString(R.string.notifications_new_message),
            publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        )
        assertNull(NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(publicVersion))
    }

    @Test
    fun summarySharesGroupAndIsMarkedAsSummary() {
        val child = notifier.buildConversationNotification(conversation, hideMessageContent = true)
        val summary = notifier.buildSummaryNotification()

        assertNotNull(child.group)
        assertEquals(child.group, summary.group)
        assertTrue(summary.flags and Notification.FLAG_GROUP_SUMMARY != 0)
        assertFalse(child.flags and Notification.FLAG_GROUP_SUMMARY != 0)
    }

    @Test
    fun twoChatsHaveDistinctTapIntents() {
        val launcher =
            Intent(Intent.ACTION_MAIN)
                .setClassName(context.packageName, "example.TestLauncher")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val firstId = conversation.conversationId
        val secondId = ConversationId("23f784e4-6e7b-4750-b536-80ca04e9288c")
        val first = NotificationTap.chatIntent(launcher, firstId)
        val second = NotificationTap.chatIntent(launcher, secondId)
        val expectedFlags =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

        assertEquals(firstId.value, first.getStringExtra(NotificationTap.EXTRA_CONVERSATION_ID))
        assertEquals(secondId.value, second.getStringExtra(NotificationTap.EXTRA_CONVERSATION_ID))
        assertEquals(launcher.component, first.component)
        assertEquals(launcher.component, second.component)
        assertEquals(expectedFlags, first.flags)
        assertFalse(first.filterEquals(second))
        assertNull(launcher.data)
        assertFalse(launcher.hasExtra(NotificationTap.EXTRA_CONVERSATION_ID))
    }
}
