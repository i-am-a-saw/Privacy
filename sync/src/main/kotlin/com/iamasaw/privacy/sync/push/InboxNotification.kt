package com.iamasaw.privacy.sync.push

import com.iamasaw.privacy.core.data.repository.PrivacySettingsRepository
import com.iamasaw.privacy.core.database.dao.ConversationDao
import com.iamasaw.privacy.core.database.dao.MessageDao
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.notifications.ActiveConversationTracker
import com.iamasaw.privacy.core.notifications.ConversationNotification
import com.iamasaw.privacy.core.notifications.MessageNotifier
import com.iamasaw.privacy.core.notifications.NotificationMessage
import com.iamasaw.privacy.sync.SyncSession
import kotlinx.coroutines.flow.first
import javax.inject.Inject

fun interface InboxNotification {
    suspend fun showIfEligible(
        owner: UserId,
        conversationId: ConversationId,
        messageId: MessageId,
    )
}

/** Posts eligible incoming messages using the current device's notification preview choice. */
class DefaultInboxNotification
    @Inject
    constructor(
        private val messages: MessageDao,
        private val conversations: ConversationDao,
        private val session: SyncSession,
        private val deviceState: PushDeviceState,
        private val activeConversation: ActiveConversationTracker,
        private val notifier: MessageNotifier,
        private val privacy: PrivacySettingsRepository,
    ) : InboxNotification {
        override suspend fun showIfEligible(
            owner: UserId,
            conversationId: ConversationId,
            messageId: MessageId,
        ) {
            if (deviceState.registeredOwner() != owner ||
                deviceState.wasHandled(
                    owner,
                    messageId,
                )
            ) {
                return
            }

            val notification = loadNotification(owner, conversationId, messageId) ?: return
            val hideMessageContent = !privacy.settings.first().showNotificationPreviews

            if (session.isCurrent(owner) && deviceState.registeredOwner() == owner) {
                if (!activeConversation.isActive(owner, conversationId)) {
                    notifier.show(notification, hideMessageContent = hideMessageContent)
                }
                deviceState.rememberHandled(owner, messageId)
            }
        }

        /** Builds a notification for a readable, unread message addressed to [owner]. */
        private suspend fun loadNotification(
            owner: UserId,
            conversationId: ConversationId,
            messageId: MessageId,
        ): ConversationNotification? {
            val message =
                messages.getById(messageId.value)?.takeIf {
                    it.undecryptableReason == null &&
                        it.isUnread &&
                        it.conversationId == conversationId.value &&
                        it.senderId != owner.value
                } ?: return null

            val conversation =
                conversations
                    .getById(conversationId.value)
                    ?.takeIf { it.peerUserId == message.senderId }

            return conversation?.let { chat ->
                val timestampMicros = message.serverCreatedAtMicros ?: message.localCreatedAtMicros
                ConversationNotification(
                    conversationId,
                    listOf(
                        NotificationMessage(
                            chat.peerDisplayName,
                            message.text,
                            timestampMicros / MICROS_PER_MILLISECOND,
                        ),
                    ),
                )
            }
        }

        private companion object {
            const val MICROS_PER_MILLISECOND = 1_000L
        }
    }
