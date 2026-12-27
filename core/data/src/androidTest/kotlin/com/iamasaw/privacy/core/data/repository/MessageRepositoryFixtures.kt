package com.iamasaw.privacy.core.data.repository

import androidx.paging.PagingSource
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.body.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.cipher.CipherRegistry
import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import com.iamasaw.privacy.core.crypto.cipher.DecryptContext
import com.iamasaw.privacy.core.crypto.cipher.EncryptContext
import com.iamasaw.privacy.core.crypto.cipher.MessageCipher
import com.iamasaw.privacy.core.crypto.cipher.NoOpCipher
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.data.mapper.MessagePayloadMapper
import com.iamasaw.privacy.core.data.repository.defaults.DefaultMessageRepository
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import java.time.Instant
import java.util.Optional
import java.util.UUID

internal val testChat = ConversationId("conversation-1")

internal class MessageRepositoryFixture(
    val database: MessengerDatabase,
    val remote: FakeMessageRemote,
    val repository: MessageRepository,
    val scheduled: List<Pair<UserId, ConversationId>>,
    private val mapper: MessagePayloadMapper,
) {
    suspend fun rows(): List<MessageEntity> {
        val result =
            database.messageDao().pagingSource(testChat.value).load(
                PagingSource.LoadParams.Refresh(
                    key = null,
                    loadSize = 1_000,
                    placeholdersEnabled = false,
                ),
            )
        check(result is PagingSource.LoadResult.Page)
        return result.data
    }

    /** Adds a server row from Bob addressed to Alice. */
    suspend fun addIncoming(sequence: Int): MessageDto =
        remote.accept(
            mapper.outgoing(
                MessageEntity(
                    id = UUID(0L, sequence.toLong()).toString(),
                    conversationId = testChat.value,
                    senderId = "bob",
                    text = "incoming-$sequence",
                    localCreatedAtMicros = sequence.toLong(),
                ),
                peer = UserId("alice"),
            ),
        )
}

/** Creates a mapper with stand-in A1 payloads and pins for database-backed tests. */
internal fun testMessagePayloadMapper(onPeerKeyRefresh: (UserId, UserId) -> Unit = { _, _ -> }): MessagePayloadMapper {
    val cipher =
        object : MessageCipher {
            override val suite: CipherSuite = CipherSuite.A1_V1

            /** Copies the body after checking that the mapper supplied an encryption context. */
            override suspend fun encrypt(
                plaintext: ByteArray,
                context: EncryptContext?,
            ): ByteArray {
                checkNotNull(context)
                return plaintext.copyOf()
            }

            /** Copies the body after checking that the mapper supplied a decryption context. */
            override suspend fun decrypt(
                payload: ByteArray,
                context: DecryptContext?,
            ): ByteArray {
                checkNotNull(context)
                return payload.copyOf()
            }
        }
    val keys =
        object : KeyRepository {
            override fun observePeerKeyChanged(
                ownerId: UserId,
                peerId: UserId,
            ) = flowOf(false)

            override suspend fun acknowledgePeerKeyChange(
                ownerId: UserId,
                peerId: UserId,
            ): AppResult<Boolean> = AppResult.Success(false)

            /** Reports that the fixture identity is published. */
            override suspend fun ensurePublished(userId: UserId): AppResult<Unit> = AppResult.Success(Unit)

            /** Supplies a stand-in pin for [peerId]. */
            override suspend fun refreshPeerKey(
                ownerId: UserId,
                peerId: UserId,
            ): AppResult<PeerKeyResult> {
                onPeerKeyRefresh(ownerId, peerId)
                return AppResult.Success(
                    PeerKeyResult.Available(peerId.value, IDENTITY_KEY_ALGORITHM, byteArrayOf(), byteArrayOf(), null),
                )
            }
        }
    return MessagePayloadMapper(MessageBodyCodec(), CipherRegistry(listOf(NoOpCipher(), cipher)), keys)
}

/** Opens a Room-backed repository with an optional observer for fake key refreshes. */
internal suspend fun withMessageRepository(
    onPeerKeyRefresh: (UserId, UserId) -> Unit = { _, _ -> },
    block: suspend (MessageRepositoryFixture) -> Unit,
) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val database =
        Room
            .inMemoryDatabaseBuilder<MessengerDatabase>(context)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    try {
        database.conversationDao().upsert(
            ConversationEntity(testChat.value, "bob", "bob", "Bob", 0L),
        )
        val remote = FakeMessageRemote()
        val scheduled = mutableListOf<Pair<UserId, ConversationId>>()
        val scheduler =
            object : OutboxScheduler {
                override suspend fun schedule(
                    owner: UserId,
                    conversationId: ConversationId,
                ) {
                    scheduled += owner to conversationId
                }
            }
        val mapper = testMessagePayloadMapper(onPeerKeyRefresh)
        val repository =
            DefaultMessageRepository(
                database,
                remote,
                FakeConversationRemote(),
                readyChatUser(),
                object : Clock {
                    override fun now(): Instant = Instant.parse("2026-12-05T12:00:00Z")
                },
                mapper,
                Optional.of(scheduler),
            )
        block(MessageRepositoryFixture(database, remote, repository, scheduled, mapper))
    } finally {
        database.close()
    }
}
