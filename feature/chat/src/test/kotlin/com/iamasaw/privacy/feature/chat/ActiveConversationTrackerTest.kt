package com.iamasaw.privacy.feature.chat

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.notifications.ActiveConversationTracker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveConversationTrackerTest {
    private val tracker = ActiveConversationTracker()
    private val alice = UserId("alice")
    private val chat = ConversationId("chat")

    @Test
    fun activationMatchesBothAccountAndConversation() {
        tracker.activate(alice, chat)

        assertTrue(tracker.isActive(alice, chat))
        assertFalse(tracker.isActive(UserId("bob"), chat))
        assertFalse(tracker.isActive(alice, ConversationId("other-chat")))
    }

    @Test
    fun cleanupClearsTheActiveConversation() {
        val release = tracker.activate(alice, chat)

        release()

        assertFalse(tracker.isActive(alice, chat))
    }

    @Test
    fun olderCleanupCannotClearANewerActivationOfTheSameConversation() {
        val firstRelease = tracker.activate(alice, chat)
        val secondRelease = tracker.activate(alice, chat)

        firstRelease()

        assertTrue(tracker.isActive(alice, chat))

        secondRelease()

        assertFalse(tracker.isActive(alice, chat))
    }
}
