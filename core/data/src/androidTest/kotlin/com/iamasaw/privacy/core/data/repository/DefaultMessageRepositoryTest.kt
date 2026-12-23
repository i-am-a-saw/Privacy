package com.iamasaw.privacy.core.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import com.iamasaw.privacy.core.data.mapper.toEpochMicros
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

private const val GAP_SIZE = 101

@RunWith(AndroidJUnit4::class)
class DefaultMessageRepositoryTest {
    @Test
    fun offlineEnqueuePersistsAndSchedulesWithoutCallingRemote() =
        runBlocking {
            withMessageRepository { f ->
                val result = f.repository.enqueueOutgoing(testChat, "offline")
                assertTrue(result is AppResult.Success)
                val id = (result as AppResult.Success).value
                val row = checkNotNull(f.database.messageDao().getById(id.value))
                assertEquals("offline", row.text)
                assertEquals("PENDING", row.status)
                assertFalse(row.isUnread)
                assertNull(row.serverCreatedAtMicros)
                assertEquals(listOf(UserId("alice") to testChat), f.scheduled)
                assertTrue(f.remote.insertCalls.isEmpty())
                assertTrue(f.remote.stored.isEmpty())
            }
        }

    @Test
    fun reconnectFlushesPendingRowsInTheirOriginalOrder() =
        runBlocking {
            withMessageRepository { f ->
                f.repository.enqueueOutgoing(testChat, "first")
                f.repository.enqueueOutgoing(testChat, "second")
                val pending = f.database.messageDao().getPending(testChat.value)
                assertEquals(listOf("first", "second"), pending.map { it.text })

                assertTrue(f.repository.sendPending(MessageId(pending.first().id)) is SendPendingResult.Retry)
                assertEquals(
                    2,
                    f.database
                        .messageDao()
                        .getPending(testChat.value)
                        .size,
                )

                f.remote.online = true
                pending.forEach { row ->
                    assertEquals(SendPendingResult.Complete, f.repository.sendPending(MessageId(row.id)))
                }
                assertEquals(
                    pending.map { it.id },
                    f.remote.stored.keys
                        .toList(),
                )
                assertTrue(
                    f.database
                        .messageDao()
                        .getPending(testChat.value)
                        .isEmpty(),
                )
                f.rows().forEach { row ->
                    assertEquals("SENT", row.status)
                    assertNotNull(row.serverCreatedAtMicros)
                }
            }
        }

    @Test
    fun replayedInboxPageDoesNotDuplicateOrMakeReadMessageUnreadAgain() =
        runBlocking {
            withMessageRepository { f ->
                f.remote.online = true
                val incoming = f.addIncoming(1)
                assertTrue(f.repository.syncInbox() is AppResult.Success)
                assertEquals(1, f.rows().size)
                assertTrue(f.rows().single().isUnread)
                assertTrue(f.repository.markConversationRead(testChat) is AppResult.Success)
                val cursor = f.database.syncCursorDao().getByUserId("alice")

                f.remote.replayNextPage = true
                assertTrue(f.repository.syncInbox() is AppResult.Success)
                val rows = f.rows()
                assertEquals(listOf(incoming.id), rows.map { it.id })
                assertFalse(rows.single().isUnread)
                assertEquals(cursor, f.database.syncCursorDao().getByUserId("alice"))
            }
        }

    @Test
    fun catchUpAfterGapLoadsEveryPageAndAdvancesCursor() =
        runBlocking {
            withMessageRepository { f ->
                f.remote.online = true
                val first = f.addIncoming(1)
                assertTrue(f.repository.syncInbox() is AppResult.Success)
                val before = f.database.syncCursorDao().getByUserId("alice")
                f.remote.online = false
                repeat(GAP_SIZE) { f.addIncoming(it + 2) }

                assertTrue(f.repository.syncInbox() is AppResult.Failure)
                assertEquals(before, f.database.syncCursorDao().getByUserId("alice"))
                f.remote.fetchCursors.clear()
                f.remote.online = true

                assertTrue(f.repository.syncInbox() is AppResult.Success)
                assertEquals(2, f.remote.fetchCursors.size)
                assertEquals(MessageCursorDto(first.createdAt, first.id), f.remote.fetchCursors.first())
                assertEquals(GAP_SIZE + 1, f.rows().size)
                assertEquals(f.remote.stored.keys, f.rows().map { it.id }.toSet())

                val last =
                    f.remote.stored.values
                        .last()
                val after = checkNotNull(f.database.syncCursorDao().getByUserId("alice"))
                assertEquals(last.id, after.messageId)
                assertEquals(Instant.parse(last.createdAt).toEpochMicros(), after.createdAtMicros)
            }
        }

    /** Checks that a lost acknowledgement retries the A1 insert with the same ID and keeps the local text. */
    @Test
    fun lostInsertResponseRetriesTheSameIdWithoutAnotherServerRow() =
        runBlocking {
            withMessageRepository { f ->
                val result = f.repository.enqueueOutgoing(testChat, "once")
                assertTrue(result is AppResult.Success)
                val id = (result as AppResult.Success).value
                f.remote.online = true
                f.remote.loseNextResponse = true

                assertTrue(f.repository.sendPending(id) is SendPendingResult.Retry)
                assertEquals(1, f.remote.stored.size)
                assertEquals(
                    "PENDING",
                    f.database
                        .messageDao()
                        .getById(id.value)
                        ?.status,
                )

                assertEquals(SendPendingResult.Complete, f.repository.sendPending(id))
                assertEquals(listOf(id.value, id.value), f.remote.insertCalls.map { it.id })
                assertTrue(f.remote.insertCalls.all { it.cipherSuite == CipherSuite.A1_V1.value })
                assertEquals(1, f.remote.stored.size)
                assertEquals("once", f.rows().single().text)
                assertEquals(
                    "SENT",
                    f.database
                        .messageDao()
                        .getById(id.value)
                        ?.status,
                )
            }
        }

    /** Checks that an owned A1 row without local text advances the cursor without creating a message. */
    @Test
    fun ownA1RowWithoutLocalCopyStillAdvancesCursor() =
        runBlocking {
            withMessageRepository { f ->
                f.remote.online = true
                val owned =
                    f.remote.accept(
                        MessageInsertDto(
                            id = UUID.randomUUID().toString(),
                            conversationId = testChat.value,
                            senderId = "alice",
                            payload = byteArrayOf(0),
                            cipherSuite = CipherSuite.A1_V1.value,
                        ),
                    )

                assertTrue(f.repository.syncInbox() is AppResult.Success)
                assertTrue(f.rows().isEmpty())
                val cursor = checkNotNull(f.database.syncCursorDao().getByUserId("alice"))
                assertEquals(owned.id, cursor.messageId)
                assertEquals(Instant.parse(owned.createdAt).toEpochMicros(), cursor.createdAtMicros)
            }
        }
}
