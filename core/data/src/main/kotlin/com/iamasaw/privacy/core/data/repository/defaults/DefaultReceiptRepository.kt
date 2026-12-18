package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.repository.CurrentChatUser
import com.iamasaw.privacy.core.data.repository.PrivacySettingsRepository
import com.iamasaw.privacy.core.data.repository.ReadReceiptGate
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implements [ReceiptRepository] using Room and Supabase. On the recipient's
 * device, stores requested and acknowledged receipt levels per account and
 * message. Sends up to 100 IDs of the same level per request and records the
 * acknowledged level after success. A read requested while delivery is in
 * flight stays pending.
 *
 * On the sender's device, matches receipts to outgoing messages and their
 * recipients. Advances local status only when the transition is allowed, so a
 * late delivery receipt leaves a read message as read. Fetches current server
 * receipts for sent and delivered messages during reconnect catch-up.
 * */
@Singleton
class DefaultReceiptRepository
    @Inject
    internal constructor(
        private val database: MessengerDatabase,
        private val remote: ReceiptRemoteDataSource,
        private val currentUser: CurrentChatUser,
        private val privacy: PrivacySettingsRepository,
        private val readReceiptGate: ReadReceiptGate,
        ) : ReceiptRepository {
        private val queue = database.incomingReceiptStateDao()
        private val messages = database.messageDao()
        private val conversations = database.conversationDao()

        override fun observeHasPending(owner: UserId): Flow<Boolean> = queue.observeHasPending(owner.value)

        override suspend fun flush(owner: UserId): AppResult<Unit> =
            runCatchingApp {
                while (true) {
                    val sent = readReceiptGate.mutex.withLock { flushNextBatch(owner) }
                    if (!sent) break
                }
            }

        /**
         * Sends one batch for [owner] while the caller holds the read-receipt gate.
         *
         * Downgrades pending read to delivery when read sharing is off. Returns `false` when
         * there is no pending batch to send.
         */
        private suspend fun flushNextBatch(
            owner: UserId
        ): Boolean {
            currentUser.check(owner)

            if (!privacy.settings.first().shareReadReceipts) {
                queue.discardPendingReads(
                    owner.value,
                    READ_LEVEL,
                    DELIVERED_LEVEL,
                )
            }

            val pending = queue.pending(owner.value, BATCH_SIZE)
            val level = pending.firstOrNull()?.requestedLevel ?: return false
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

            return true
        }

        /** Queues eligible visible messages for [owner] while read sharing is enabled. */
        override suspend fun queueRead(
            owner: UserId,
            conversationId: ConversationId,
            messageIds: Set<MessageId>,
        ): AppResult<Unit> =
            runCatchingApp {
                readReceiptGate.mutex.withLock {
                    currentUser.check(owner)
                    if (!privacy.settings.first().shareReadReceipts) return@withLock

                    database.chatTransaction {
                        currentUser.check(owner)

                        for (batch in messageIds.map { it.value }.chunked(BATCH_SIZE)) {
                            val eligible = messages.incomingIdsForReceipts(owner.value, conversationId.value, batch)
                            eligible.forEach { messageId ->
                                queue.insertIfAbsent(
                                    IncomingReceiptStateEntity(
                                        owner.value,
                                        messageId,
                                        READ_LEVEL,
                                    )
                                )
                            }
                            if (eligible.isNotEmpty()) {
                                queue.advanceAcknowledged(owner.value, eligible, READ_LEVEL)
                            }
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
