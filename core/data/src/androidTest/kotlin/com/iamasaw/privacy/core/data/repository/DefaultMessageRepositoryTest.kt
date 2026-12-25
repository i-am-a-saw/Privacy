package com.iamasaw.privacy.core.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.data.mapper.toConversation
import com.iamasaw.privacy.core.data.mapper.toEpochMicros
import com.iamasaw.privacy.core.data.mapper.toMessage
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.model.MessageContent
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UndecryptableReason
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto
import kotlinx.coroutines.flow.first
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
private const val UNSUPPORTED_FIXTURE_SUITE = "fixture-unsupported"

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
    fun changedPeerKeyBlocksEnqueueAndRetry() =
        runBlocking {
            withMessageRepository { f ->
                f.database.peerKeyDao().insert(
                    PeerKeyEntity(
                        ownerId = "alice",
                        userId = "bob",
                        algorithm = IDENTITY_KEY_ALGORITHM,
                        agreementKey = ByteArray(32) { 1 },
                        signingKey = ByteArray(32) { 2 },
                        firstSeenAtMicros = 0L,
                        verifiedAtMicros = null,
                        status = PeerKeyStatus.CHANGED,
                    ),
                )
                val failed =
                    MessageEntity(
                        id = "failed",
                        conversationId = testChat.value,
                        senderId = "alice",
                        text = "retry me",
                        localCreatedAtMicros = 0L,
                        status = MessageStatus.FAILED.name,
                    )
                f.database.messageDao().upsert(failed)

                assertTrue(f.repository.enqueueOutgoing(testChat, "new draft") is AppResult.Failure)
                assertTrue(f.repository.retryOutgoing(testChat, MessageId(failed.id)) is AppResult.Failure)
                assertEquals(listOf(failed), f.rows())
                assertTrue(f.scheduled.isEmpty())
                assertTrue(f.remote.insertCalls.isEmpty())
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

    /** Keeps the rejected row in the timeline and commits the following message and cursor. */
    @Test
    fun rejectedMessageDoesNotBlockTheRestOfThePage() =
        runBlocking {
            withMessageRepository { fixture ->
                fixture.remote.online = true
                val rejected = fixture.addRejectedIncoming()
                val valid = fixture.addIncoming(1)

                assertTrue(fixture.repository.syncInbox() is AppResult.Success)

                val database = fixture.database
                val messages = database.messageDao()
                val placeholder = checkNotNull(messages.getById(rejected.id))
                val receiptQueue = database.incomingReceiptStateDao().pending("alice", limit = 10)

                assertEquals(
                    MessageContent.Undecryptable(UndecryptableReason.UNSUPPORTED_SUITE),
                    placeholder.toMessage().content,
                )
                assertEquals("", placeholder.text)
                assertFalse(placeholder.isUnread)
                assertEquals("incoming-1", messages.getById(valid.id)?.text)
                assertEquals(listOf(valid.id, rejected.id), fixture.rows().map { it.id })
                assertEquals(valid.id, database.syncCursorDao().getByUserId("alice")?.messageId)
                assertEquals(listOf(valid.id), receiptQueue.map { it.messageId })
            }
        }

    /** Retains a readable local message when the same server ID is replayed with a rejected format. */
    @Test
    fun rejectedReplayPreservesExistingText() =
        runBlocking {
            withMessageRepository { fixture ->
                fixture.remote.online = true
                val valid = fixture.addIncoming(1)
                assertTrue(fixture.repository.syncInbox() is AppResult.Success)
                val original = fixture.rows().single()

                fixture.remote.stored[valid.id] = valid.copy(cipherSuite = UNSUPPORTED_FIXTURE_SUITE)
                fixture.remote.replayNextPage = true
                assertTrue(fixture.repository.syncInbox() is AppResult.Success)

                assertEquals(original, fixture.rows().single())
            }
        }

    /** Marks a rejected latest row for a safe chat-list preview while preserving its timestamp. */
    @Test
    fun latestRejectedMessageKeepsConversationTimestamp() =
        runBlocking {
            withMessageRepository { fixture ->
                fixture.remote.online = true
                fixture.addIncoming(1)
                val rejected = fixture.addRejectedIncoming()
                assertTrue(fixture.repository.syncInbox() is AppResult.Success)

                val summary =
                    fixture.database
                        .conversationDao()
                        .observeAll()
                        .first()
                        .single()
                        .toConversation()
                assertTrue(summary.lastMessageUndecryptable)
                assertNull(summary.lastMessagePreview)
                assertEquals(Instant.parse(rejected.createdAt), summary.lastMessageAt)
                assertEquals(1, summary.unreadCount)
            }
        }

    /** Adds an incoming fixture whose suite cannot be decoded by the app. */
    private fun MessageRepositoryFixture.addRejectedIncoming(): MessageDto =
        remote.accept(
            MessageInsertDto(
                id = UUID.randomUUID().toString(),
                conversationId = testChat.value,
                senderId = "bob",
                payload = byteArrayOf(0),
                cipherSuite = UNSUPPORTED_FIXTURE_SUITE,
            ),
        )
}
