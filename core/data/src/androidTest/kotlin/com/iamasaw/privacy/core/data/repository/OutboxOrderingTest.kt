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
import com.iamasaw.privacy.core.model.ConversationId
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
class OutboxOrderingTest {
    @Test
    fun enqueueKeepsInsertionOrderWhenTheClockMovesBackwards() =
        runBlocking {
            val context =
                InstrumentationRegistry.getInstrumentation().targetContext

            val database =
                Room
                    .inMemoryDatabaseBuilder<MessengerDatabase>(context)
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()

            try {
                database.conversationDao().upsert(
                    ConversationEntity(
                        "chat",
                        "bob",
                        "bob",
                        "Bob",
                        0L,
                    ),
                )

                var time = Instant.ofEpochSecond(100)
                val clock =
                    object : Clock {
                        override fun now(): Instant = time
                    }

                val remote =
                    object : MessageRemoteDataSource {
                        override suspend fun insert(message: MessageInsertDto): MessageDto = error("Enqueue must not send directly")

                        override suspend fun fetchSince(
                            cursor: MessageCursorDto?,
                            pageSize: Int,
                        ): List<MessageDto> = error("Enqueue must not synchronize the inbox")
                    }

                val repository =
                    DefaultMessageRepository(
                        database,
                        remote,
                        FakeConversationRemote(),
                        readyChatUser(),
                        clock,
                        MessagePayloadMapper(
                            MessageBodyCodec(),
                            CipherRegistry(listOf(NoOpCipher())),
                        ),
                        Optional.empty(),
                    )

                assertTrue(
                    repository.enqueueOutgoing(
                        ConversationId("chat"),
                        "first",
                    ) is AppResult.Success,
                )

                time = Instant.ofEpochSecond(50)

                assertTrue(
                    repository.enqueueOutgoing(
                        ConversationId("chat"),
                        "second",
                    ) is AppResult.Success,
                )

                val rows = database.messageDao().getPending("chat")

                assertEquals(
                    listOf("first", "second"),
                    rows.map { it.text },
                )
                assertEquals(
                    listOf(100_000_000L, 100_000_001L),
                    rows.map { it.localCreatedAtMicros },
                )
            } finally {
                database.close()
            }
        }
}
