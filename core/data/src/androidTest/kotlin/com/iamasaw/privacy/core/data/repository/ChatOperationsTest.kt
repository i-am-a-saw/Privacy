package com.iamasaw.privacy.core.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.body.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.cipher.CipherRegistry
import com.iamasaw.privacy.core.crypto.cipher.NoOpCipher
import com.iamasaw.privacy.core.data.mapper.MessagePayloadMapper
import com.iamasaw.privacy.core.data.repository.defaults.DefaultMessageRepository
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto
import com.iamasaw.privacy.core.network.message.MessageRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.Optional

@RunWith(AndroidJUnit4::class)
class ChatOperationsTest {
    @Test
    fun retryPreservesIdAndTimeAndSchedulesOnlyOnce() =
        runBlocking {
            withRepository { db, repository, scheduled ->
                val original = MessageEntity("message", "chat", "alice", "Hello", 123L, status = "FAILED")
                db.messageDao().upsert(original)
                val id = MessageId(original.id)
                assertTrue(repository.retryOutgoing(ConversationId("chat"), id) is AppResult.Success)
                assertEquals(original.copy(status = "PENDING"), db.messageDao().getById(original.id))
                assertTrue(repository.retryOutgoing(ConversationId("chat"), id) is AppResult.Success)
                assertEquals(listOf(UserId("alice") to ConversationId("chat")), scheduled)
                assertTrue(repository.retryOutgoing(ConversationId("other"), id) is AppResult.Failure)
            }
        }

    @Test
    fun markingReadOnlyChangesTheSelectedConversationsUnreadFlags() =
        runBlocking {
            withRepository { db, repository, _ ->
                val first = MessageEntity("one", "chat", "bob", "Hi", 1L, status = "SENT", isUnread = true)
                val other = MessageEntity("two", "other", "carol", "Hi", 2L, status = "SENT", isUnread = true)
                db.messageDao().upsert(first)
                db.messageDao().upsert(other)
                assertTrue(repository.markConversationRead(ConversationId("chat")) is AppResult.Success)
                assertEquals(first.copy(isUnread = false), db.messageDao().getById("one"))
                assertEquals(other, db.messageDao().getById("two"))
            }
        }

    private suspend fun withRepository(
        block: suspend (
            MessengerDatabase,
            MessageRepository,
            List<Pair<UserId, ConversationId>>,
        ) -> Unit,
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db =
            Room
                .inMemoryDatabaseBuilder<MessengerDatabase>(context)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        try {
            db.conversationDao().upsert(ConversationEntity("chat", "bob", "bob", "Bob", 0L))
            db.conversationDao().upsert(ConversationEntity("other", "carol", "carol", "Carol", 0L))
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
            val repository =
                DefaultMessageRepository(
                    db,
                    UnusedRemote,
                    FakeConversationRemote(),
                    readyChatUser(),
                    object : Clock {
                        override fun now(): Instant = Instant.EPOCH
                    },
                    MessagePayloadMapper(MessageBodyCodec(), CipherRegistry(listOf(NoOpCipher()))),
                    Optional.of(scheduler),
                )
            block(db, repository, scheduled)
        } finally {
            db.close()
        }
    }
}

private object UnusedRemote : MessageRemoteDataSource {
    override suspend fun insert(message: MessageInsertDto): MessageDto = error("These operations must not send")

    override suspend fun fetchSince(
        cursor: MessageCursorDto?,
        pageSize: Int,
    ): List<MessageDto> = error("These operations must not synchronize")
}
