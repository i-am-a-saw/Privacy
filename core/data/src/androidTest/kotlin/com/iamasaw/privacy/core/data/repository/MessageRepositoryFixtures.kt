package com.iamasaw.privacy.core.data.repository

import androidx.paging.PagingSource
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.cipher.CipherRegistry
import com.iamasaw.privacy.core.crypto.body.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.cipher.NoOpCipher
import com.iamasaw.privacy.core.data.mapper.MessagePayloadMapper
import com.iamasaw.privacy.core.data.repository.defaults.DefaultMessageRepository
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageDto
import kotlinx.coroutines.Dispatchers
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

    fun addIncoming(sequence: Int): MessageDto =
        remote.accept(
            mapper.outgoing(
                MessageEntity(
                    id = UUID(0L, sequence.toLong()).toString(),
                    conversationId = testChat.value,
                    senderId = "bob",
                    text = "incoming-$sequence",
                    localCreatedAtMicros = sequence.toLong(),
                ),
            ),
        )
}

internal suspend fun withMessageRepository(block: suspend (MessageRepositoryFixture) -> Unit) {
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
        val mapper = MessagePayloadMapper(MessageBodyCodec(), CipherRegistry(listOf(NoOpCipher())))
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
