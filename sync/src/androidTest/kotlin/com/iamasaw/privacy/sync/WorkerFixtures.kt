package com.iamasaw.privacy.sync

import androidx.paging.PagingData
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.EncryptedInboxPush
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.data.repository.SendPendingResult
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.push.InboxNotification
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal class WorkerFixtures {
    data class NotificationCall(
        val owner: UserId,
        val conversationId: ConversationId,
        val messageId: MessageId,
    )

    val queue =
        mutableListOf(
            MessageId("first"),
            MessageId("second"),
        )
    val attempts = mutableListOf<MessageId>()
    val outcomes = mutableMapOf<MessageId, SendPendingResult>()

    var syncResult: AppResult<Unit> = AppResult.Success(Unit)
    var syncCalls = 0
    var beforeSyncReturns: suspend () -> Unit = {}
    var pushResult: AppResult<Boolean> = AppResult.Success(false)
    val encryptedPushes = mutableListOf<Pair<UserId, EncryptedInboxPush>>()

    val notificationCalls = mutableListOf<NotificationCall>()
    val notification =
        InboxNotification { owner, conversationId, messageId ->
            notificationCalls += NotificationCall(owner, conversationId, messageId)
        }

    val session =
        object : SyncSession {
            override suspend fun currentOwner(): UserId = UserId("alice")

            override suspend fun isCurrent(owner: UserId): Boolean = owner == currentOwner()
        }

    val pending =
        object : PendingMessages {
            override suspend fun first(
                owner: UserId,
                conversation: ConversationId,
            ): MessageId? = queue.firstOrNull()

            override suspend fun conversations(owner: UserId): List<ConversationId> =
                if (queue.isEmpty()) {
                    emptyList()
                } else {
                    listOf(ConversationId("chat"))
                }
        }

    val messages =
        object : MessageRepository {
            override fun observeMessages(conversationId: ConversationId): Flow<PagingData<Message>> = emptyFlow()

            override suspend fun enqueueOutgoing(
                conversationId: ConversationId,
                text: String,
            ): AppResult<MessageId> = error("Enqueue is not used by these worker tests")

            override suspend fun retryOutgoing(
                conversationId: ConversationId,
                messageId: MessageId,
            ): AppResult<Unit> = error("Retry is not used by these worker tests")

            override suspend fun markConversationRead(conversationId: ConversationId): AppResult<Unit> =
                error("Mark-read is not used by these worker tests")

            override suspend fun sendPending(messageId: MessageId): SendPendingResult {
                attempts += messageId

                val result =
                    outcomes[messageId]
                        ?: SendPendingResult.Complete

                if (result !is SendPendingResult.Retry) {
                    queue.remove(messageId)
                }

                return result
            }

            override suspend fun syncInbox(): AppResult<Unit> {
                syncCalls++
                beforeSyncReturns()
                return syncResult
            }

            /** Records the owner's local delivery attempt and returns the configured result. */
            override suspend fun acceptEncryptedPush(
                owner: UserId,
                push: EncryptedInboxPush,
            ): AppResult<Boolean> {
                encryptedPushes += owner to push
                return pushResult
            }
        }
}
