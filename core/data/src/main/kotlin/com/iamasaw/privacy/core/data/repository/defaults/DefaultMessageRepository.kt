package com.iamasaw.privacy.core.data.repository.defaults

import android.util.Log
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import com.iamasaw.privacy.core.crypto.cipher.MessageRejectedException
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.data.mapper.MessagePayloadMapper
import com.iamasaw.privacy.core.data.mapper.mergeExisting
import com.iamasaw.privacy.core.data.mapper.nextOutgoingMicros
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.mapper.toEntity
import com.iamasaw.privacy.core.data.mapper.toEpochMicros
import com.iamasaw.privacy.core.data.mapper.toInstantFromMicros
import com.iamasaw.privacy.core.data.mapper.toMessage
import com.iamasaw.privacy.core.data.repository.CurrentChatUser
import com.iamasaw.privacy.core.data.repository.EncryptedInboxPush
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.data.repository.OutboxScheduler
import com.iamasaw.privacy.core.data.repository.SendPendingResult
import com.iamasaw.privacy.core.data.repository.chatTransaction
import com.iamasaw.privacy.core.data.repository.isPermanentSendStatus
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.database.entity.SyncCursorEntity
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.conversation.ConversationRemoteDataSource
import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.message.MessageRemoteDataSource
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.Optional
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Stores chat history and the outbox in Room, sends pending messages, and syncs inbox pages from the server. */
@Singleton
@Suppress("LongParameterList")
class DefaultMessageRepository
    @Inject
    internal constructor(
        private val database: MessengerDatabase,
        private val remote: MessageRemoteDataSource,
        private val conversations: ConversationRemoteDataSource,
        private val currentUser: CurrentChatUser,
        private val clock: Clock,
        private val payloads: MessagePayloadMapper,
        private val scheduler: Optional<OutboxScheduler>,
    ) : MessageRepository {
        private val messages = database.messageDao()
        private val conversationDao = database.conversationDao()
        private val cursors = database.syncCursorDao()
        private val incomingReceipts = database.incomingReceiptStateDao()
        private val inboxMutex = Mutex()

        /** Loads [conversationId]'s history through Room paging and maps rows to [Message] values. */
        override fun observeMessages(conversationId: ConversationId): Flow<PagingData<Message>> =
            Pager(
                config =
                    PagingConfig(
                        pageSize = PAGE_SIZE,
                        enablePlaceholders = false,
                    ),
                pagingSourceFactory = {
                    messages.pagingSource(conversationId.value)
                },
            ).flow.map { page ->
                page.map { it.toMessage() }
            }

        /**
         * Saves [text] with a new ID and a timestamp that preserves send order in
         * [conversationId], then requests an outbox run.
         */
        override suspend fun enqueueOutgoing(
            conversationId: ConversationId,
            text: String,
        ): AppResult<MessageId> =
            runCatchingApp {
                require(text.isNotBlank()) {
                    "Message text is blank"
                }

                val owner = currentUser.requireId()
                val id = MessageId(UUID.randomUUID().toString())

                database.chatTransaction {
                    currentUser.check(owner)

                    database.requireSendablePeer(owner, conversationId)

                    val localTime =
                        nextOutgoingMicros(
                            now = clock.now().toEpochMicros(),
                            previous =
                                messages.latestOutgoingMicros(
                                    owner.value,
                                    conversationId.value,
                                ),
                        )

                    check(
                        messages.insert(
                            MessageEntity(
                                id = id.value,
                                conversationId = conversationId.value,
                                senderId = owner.value,
                                text = text,
                                localCreatedAtMicros = localTime,
                            ),
                        ) != -1L,
                    ) {
                        "Message ID already exists"
                    }
                }

                scheduleOutbox(owner, conversationId)

                id
            }

        /**
         * Sends the stored row for [messageId] using its original ID and merges
         * the server acknowledgement into Room.
         */
        override suspend fun sendPending(messageId: MessageId): SendPendingResult {
            var permanentlyFailed = false

            val attempt =
                runCatchingApp {
                    val owner = currentUser.requireId()
                    val row = messages.getById(messageId.value) ?: return@runCatchingApp

                    require(row.senderId == owner.value) {
                        "Message belongs to another person"
                    }

                    if (row.status != MessageStatus.PENDING.name) {
                        return@runCatchingApp
                    }

                    currentUser.check(owner)

                    val response =
                        try {
                            val peer = requireConversationPeer(row.conversationId)
                            val request = payloads.outgoing(row, peer)
                            currentUser.check(owner)
                            remote.insert(request)
                        } catch (error: RestException) {
                            if (isPermanentSendStatus(error.statusCode)) {
                                markFailed(row, owner)
                                permanentlyFailed = true
                            }
                            throw error
                        } catch (error: IllegalArgumentException) {
                            markFailed(row, owner)
                            permanentlyFailed = true
                            throw error
                        }

                    check(
                        response.id == row.id && response.conversationId == row.conversationId,
                    )
                    check(response.senderId == owner.value)

                    val acknowledged = payloads.acknowledge(row, response)

                    database.chatTransaction {
                        currentUser.check(owner)
                        val existing = messages.getById(row.id) ?: return@chatTransaction
                        messages.upsert(acknowledged.mergeExisting(existing))
                    }
                }

            return when (attempt) {
                is AppResult.Success -> {
                    SendPendingResult.Complete
                }

                is AppResult.Failure -> {
                    if (permanentlyFailed) {
                        SendPendingResult.Failed(attempt.error)
                    } else {
                        SendPendingResult.Retry(attempt.error)
                    }
                }
            }
        }

        /**
         * Fetches pages after the saved cursor and commits messages, new delivery
         * receipts, and cursor progress together.
         */
        override suspend fun syncInbox(): AppResult<Unit> =
            inboxMutex.withLock {
                runCatchingApp {
                    val owner = currentUser.requireId()
                    refreshConversations(owner)

                    var cursor =
                        cursors.getByUserId(owner.value)?.let {
                            MessageCursorDto(
                                createdAt = it.createdAtMicros.toInstantFromMicros().toString(),
                                id = it.messageId,
                            )
                        }

                    do {
                        currentUser.check(owner)

                        val page = remote.fetchSince(cursor, PAGE_SIZE)
                        if (page.isEmpty()) break

                        if (page.any { conversationDao.getById(it.conversationId) == null }) {
                            refreshConversations(owner)
                        }

                        val decoded = page.mapNotNull { decodeFetchedMessage(it, owner) }
                        val last = page.last()

                        database.chatTransaction {
                            currentUser.check(owner)

                            decoded.forEach { incoming ->
                                cacheInboxRow(owner, incoming, messages.getById(incoming.id))
                            }

                            cursors.upsert(
                                SyncCursorEntity(
                                    userId = owner.value,
                                    createdAtMicros = Instant.parse(last.createdAt).toEpochMicros(),
                                    messageId = last.id,
                                ),
                            )
                        }

                        cursor =
                            MessageCursorDto(
                                createdAt = last.createdAt,
                                id = last.id,
                            )
                    } while (page.size == PAGE_SIZE)
                }
            }

        /** Saves a verified push and its delivery receipt without moving the inbox cursor. */
        override suspend fun acceptEncryptedPush(
            owner: UserId,
            push: EncryptedInboxPush,
        ): AppResult<Boolean> =
            runCatchingApp {
                database.chatTransaction {
                    currentUser.check(owner)

                    val chat = conversationDao.getById(push.conversationId.value)
                        ?: return@chatTransaction false
                    val peer = UserId(chat.peerUserId)
                    val pin = database.peerKeyDao().find(owner.value, peer.value)
                        ?: return@chatTransaction false

                    if (peer == owner || pin.status == PeerKeyStatus.CHANGED ||
                        pin.algorithm != IDENTITY_KEY_ALGORITHM
                    ) {
                        return@chatTransaction false
                    }

                    val dto = MessageDto(
                        id = push.messageId.value,
                        conversationId = chat.id,
                        senderId = peer.value,
                        payload = push.envelope,
                        cipherSuite = CipherSuite.A1_V1.value,
                        createdAt = push.createdAt,
                    )
                    val incoming = payloads.incoming(dto, owner, peer, pin.signingKey)
                    currentUser.check(owner)

                    val existing = messages.getById(incoming.id)
                    if (existing != null &&
                        (existing.conversationId != incoming.conversationId || existing.senderId != incoming.senderId)
                    ) {
                        return@chatTransaction false
                    }

                    if (existing == null || existing.undecryptableReason != null) {
                        cacheInboxRow(owner, incoming, existing)
                    }
                    true
                }
            }

        /** Fetches and upserts server conversations for [owner] after checking that the session is still current. */
        private suspend fun refreshConversations(owner: UserId) {
            val rows =
                conversations.fetchMyConversations().map {
                    it.toEntity(owner)
                }

            database.chatTransaction {
                currentUser.check(owner)
                rows.forEach {
                    conversationDao.upsert(it)
                }
            }
        }

        /**
         * Finds the expected peer in the saved direct conversation.
         */
        private suspend fun requireConversationPeer(conversationId: String): UserId {
            val conversation =
                checkNotNull(conversationDao.getById(conversationId)) {
                    "Missing conversation"
                }

            return UserId(conversation.peerUserId)
        }

        /** Moves a failed [messageId] in [conversationId] back to pending and requests an outbox run. */
        override suspend fun retryOutgoing(
            conversationId: ConversationId,
            messageId: MessageId,
        ): AppResult<Unit> =
            runCatchingApp {
                val owner = currentUser.requireId()

                val changed =
                    database.chatTransaction {
                        currentUser.check(owner)

                        val row = checkNotNull(messages.getById(messageId.value))
                        require(row.senderId == owner.value)
                        require(row.conversationId == conversationId.value)

                        if (row.status != MessageStatus.FAILED.name) {
                            return@chatTransaction false
                        }

                        database.requireSendablePeer(owner, conversationId)
                        messages.upsert(row.copy(status = MessageStatus.PENDING.name))
                        true
                    }

                if (changed) scheduleOutbox(owner, conversationId)
                Unit
            }

        /** Resets the local unread flags for the cached [conversationId]. */
        override suspend fun markConversationRead(conversationId: ConversationId): AppResult<Unit> =
            runCatchingApp {
                val owner = currentUser.requireId()

                database.chatTransaction {
                    currentUser.check(owner)
                    checkNotNull(conversationDao.getById(conversationId.value))
                    messages.markConversationRead(conversationId.value)
                }
            }

        /**
         * Requests an outbox run when a scheduler is available. Logs failures so
         * the saved message can be retried later.
         */
        private suspend fun scheduleOutbox(
            owner: UserId,
            conversationId: ConversationId,
        ) {
            val scheduling =
                runCatchingApp {
                    scheduler.orElse(null)?.schedule(owner, conversationId)
                }

            if (scheduling is AppResult.Failure) {
                Log.w(
                    "MessageRepository",
                    "Message saved; outbox scheduling needs retry",
                )
            }
        }

        /** Marks [row] as failed if it is still pending and [owner] is still the authenticated account. */
        private suspend fun markFailed(
            row: MessageEntity,
            owner: UserId,
        ) {
            database.chatTransaction {
                currentUser.check(owner)

                val existing = messages.getById(row.id)
                if (existing?.status == MessageStatus.PENDING.name) {
                    messages.upsert(
                        existing.copy(status = MessageStatus.FAILED.name),
                    )
                }
            }
        }

        /**
         * Decodes a fetched row or builds a placeholder for a rejected payload.
         * An owned A1 row acknowledges its local copy and returns null when that copy is absent.
         */
        private suspend fun decodeFetchedMessage(
            message: MessageDto,
            owner: UserId,
        ): MessageEntity? =
            if (message.senderId == owner.value && message.cipherSuite == CipherSuite.A1_V1.value) {
                messages.getById(message.id)?.let { local -> payloads.acknowledge(local, message) }
            } else {
                val peer = requireConversationPeer(message.conversationId)
                try {
                    payloads.incoming(message, owner, peer)
                } catch (failure: MessageRejectedException) {
                    payloads.undecryptable(message, failure.reason)
                }
            }

        /** Saves an inbox row and queues delivery when a readable incoming copy first appears. */
        private suspend fun cacheInboxRow(
            owner: UserId,
            incoming: MessageEntity,
            existing: MessageEntity?,
        ) {
            val rejected = incoming.undecryptableReason != null
            if (rejected && existing != null) return

            messages.upsert(incoming.mergeExisting(existing))
            val hadReadableCopy = existing != null && existing.undecryptableReason == null

            if (!rejected && !hadReadableCopy && incoming.senderId != owner.value) {
                incomingReceipts.insertIfAbsent(
                    IncomingReceiptStateEntity(
                        ownerId = owner.value,
                        messageId = incoming.id,
                        requestedLevel = IncomingReceiptStateEntity.DELIVERED_LEVEL,
                    ),
                )
            }
        }

        /** Holds the page size used by local history and inbox sync. */
        private companion object {
            const val PAGE_SIZE = 100
        }
    }

/**
 * Checks the cached conversation and rejects queue changes for a blocked peer.
 */
private suspend fun MessengerDatabase.requireSendablePeer(
    owner: UserId,
    conversationId: ConversationId,
) {
    val chat =
        checkNotNull(conversationDao().getById(conversationId.value)) {
            "Conversation is not cached"
        }

    val pin = peerKeyDao().find(owner.value, chat.peerUserId)
    check(pin?.status != PeerKeyStatus.CHANGED) { "Peer identity changed" }
}
