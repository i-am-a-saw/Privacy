package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.repository.CurrentChatUser
import com.iamasaw.privacy.core.data.repository.ReceiptRepository
import com.iamasaw.privacy.core.data.repository.ReceiptUpdate
import com.iamasaw.privacy.core.data.repository.chatTransaction
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity.Companion.DELIVERED_LEVEL
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity.Companion.READ_LEVEL
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.receipt.ReceiptRemoteDataSource
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultReceiptRepository
    @Inject
    internal constructor(
        private val database: MessengerDatabase,
        private val remote: ReceiptRemoteDataSource,
        private val currentUser: CurrentChatUser,
    ) : ReceiptRepository {
        private val queue = database.incomingReceiptStateDao()
        private val messages = database.messageDao()
        private val conversations = database.conversationDao()

        override fun observePending(owner: UserId): Flow<Boolean> = queue.observePending(owner.value)

        override suspend fun flush(owner: UserId): AppResult<Unit> =
            runCatchingApp {
                while (true) {
                    currentUser.check(owner)
                    val pending = queue.pending(owner.value, BATCH_SIZE)
                    val level = pending.firstOrNull()?.requestedLevel ?: break
                    val messageIds = pending.takeWhile { it.requestedLevel == level }.map { it.messageId }
                    val kind =
                        when (level) {
                            DELIVERED_LEVEL -> "delivered"
                            READ_LEVEL -> "read"
                            else -> error("Unknown receipt level")
                        }

                    remote.acknowledge(messageIds, kind)

                    database.chatTransaction {
                        currentUser.check(owner)
                        queue.advanceAcknowledged(owner.value, messageIds, level)
                    }
                }
            }

        override suspend fun queueRead(
            owner: UserId,
            conversationId: ConversationId,
            messageIds: Set<MessageId>,
        ): AppResult<Unit> =
            runCatchingApp {
                database.chatTransaction {
                    currentUser.check(owner)

                    for (batch in messageIds.map { it.value }.chunked(BATCH_SIZE)) {
                        val eligible = messages.incomingIdsForReceipts(owner.value, conversationId.value, batch)
                        eligible.forEach { messageId ->
                            queue.insertIfAbsent(
                                IncomingReceiptStateEntity(
                                    ownerId = owner.value,
                                    messageId = messageId,
                                    requestedLevel = READ_LEVEL,
                                ),
                            )
                        }
                        if (eligible.isNotEmpty()) {
                            queue.advanceRequested(owner.value, eligible, READ_LEVEL)
                        }
                    }
                }
            }

        override suspend fun applyUpdate(
            owner: UserId,
            update: ReceiptUpdate,
        ): AppResult<Boolean> =
            runCatchingApp {
                database.chatTransaction {
                    currentUser.check(owner)
                    applyToOutgoing(owner, update)
                }
            }

        override suspend fun refreshOutgoing(owner: UserId): AppResult<Unit> =
            runCatchingApp {
                var afterId: String? = null
                do {
                    currentUser.check(owner)
                    val ids = messages.outgoingIdsAwaitingReceipts(owner.value, afterId, BATCH_SIZE)
                    if (ids.isEmpty()) break

                    val receipts = remote.fetchForMessage(ids)
                    database.chatTransaction {
                        currentUser.check(owner)
                        receipts.forEach { receipt ->
                            applyToOutgoing(
                                owner,
                                ReceiptUpdate(
                                    MessageId(receipt.messageId),
                                    UserId(receipt.userId),
                                    receipt.readAt != null,
                                ),
                            )
                        }
                    }

                    afterId = ids.last()
                } while (ids.size == BATCH_SIZE)
            }

        private suspend fun applyToOutgoing(
            owner: UserId,
            update: ReceiptUpdate,
        ): Boolean {
            val message = messages.getById(update.messageId.value) ?: return false

            val matchesConversation = update.conversationId?.value?.let { it == message.conversationId } ?: true
            val isOwner = message.senderId == owner.value
            val peer = conversations.getById(message.conversationId)?.peerUserId

            return when {
                !isOwner || !matchesConversation || peer != update.recipientId.value -> {
                    true
                }

                message.serverCreatedAtMicros == null -> {
                    false
                }

                else -> {
                    val next = if (update.isRead) MessageStatus.READ else MessageStatus.DELIVERED
                    if (MessageStatus.valueOf(message.status).canTransitionTo(next)) {
                        messages.upsert(message.copy(status = next.name))
                    }
                    true
                }
            }
        }

        private companion object {
            const val BATCH_SIZE = 100
        }
    }
