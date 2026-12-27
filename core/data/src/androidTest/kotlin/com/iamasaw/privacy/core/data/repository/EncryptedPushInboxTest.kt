package com.iamasaw.privacy.core.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises encrypted push persistence with Room and a stand-in cipher. */
@RunWith(AndroidJUnit4::class)
class EncryptedPushInboxTest {
    private val owner = UserId("alice")

    /** Saves a readable message and delivery receipt using the cached pin while offline. */
    @Test
    fun savesPushWithoutRefreshingKeysOrMovingInboxCursor() =
        runBlocking {
            val refreshes = mutableListOf<Pair<UserId, UserId>>()
            withMessageRepository(
                onPeerKeyRefresh = { account, peer -> refreshes += account to peer },
            ) { fixture ->
                fixture.pinBob(PeerKeyStatus.UNVERIFIED)
                val push = fixture.addIncoming(1).toPush()
                refreshes.clear()

                assertEquals(AppResult.Success(true), fixture.repository.acceptEncryptedPush(owner, push))

                val row = fixture.rows().single()
                assertEquals("incoming-1", row.text)
                assertNull(row.undecryptableReason)
                assertTrue(row.isUnread)
                val receipt =
                    fixture.database
                        .incomingReceiptStateDao()
                        .pending(owner.value, 2)
                        .single()
                assertEquals(push.messageId.value, receipt.messageId)
                assertEquals(IncomingReceiptStateEntity.DELIVERED_LEVEL, receipt.requestedLevel)
                assertTrue(refreshes.isEmpty())
                assertTrue(fixture.remote.fetchCursors.isEmpty())
                assertNull(fixture.database.syncCursorDao().getByUserId(owner.value))
            }
        }

    /** Keeps a duplicate read and lets catch-up recover an earlier message. */
    @Test
    fun replayAndCatchUpKeepReadStateAndStoreEarlierMessages() =
        runBlocking {
            withMessageRepository { fixture ->
                fixture.pinBob(PeerKeyStatus.VERIFIED)
                val earlier = fixture.addIncoming(1)
                val later = fixture.addIncoming(2)
                val push = later.toPush()

                assertEquals(AppResult.Success(true), fixture.repository.acceptEncryptedPush(owner, push))
                assertEquals(AppResult.Success(Unit), fixture.repository.markConversationRead(testChat))
                assertEquals(AppResult.Success(true), fixture.repository.acceptEncryptedPush(owner, push))
                assertFalse(fixture.rows().single().isUnread)

                fixture.remote.online = true
                assertEquals(AppResult.Success(Unit), fixture.repository.syncInbox())

                val rows = fixture.rows().associateBy { it.id }
                assertEquals(setOf(earlier.id, later.id), rows.keys)
                assertFalse(rows.getValue(later.id).isUnread)
                val cursor = fixture.database.syncCursorDao().getByUserId(owner.value)
                assertEquals(later.id, cursor?.messageId)
                val receipts = fixture.database.incomingReceiptStateDao().pending(owner.value, 3)
                assertEquals(2, receipts.size)
                assertEquals(rows.keys, receipts.map { it.messageId }.toSet())
            }
        }

    /** Falls back for a missing or blocked pin without writing an inbox row. */
    @Test
    fun missingAndChangedPinsDeclineLocalDelivery() =
        runBlocking {
            withMessageRepository { fixture ->
                val push = fixture.addIncoming(1).toPush()
                assertEquals(AppResult.Success(false), fixture.repository.acceptEncryptedPush(owner, push))

                fixture.pinBob(PeerKeyStatus.CHANGED)
                assertEquals(AppResult.Success(false), fixture.repository.acceptEncryptedPush(owner, push))
                assertTrue(fixture.rows().isEmpty())
                assertTrue(
                    fixture.database
                        .incomingReceiptStateDao()
                        .pending(owner.value, 1)
                        .isEmpty(),
                )
            }
        }

    /** Rejects an undecodable body without saving a placeholder or queuing a receipt. */
    @Test
    fun invalidPushDoesNotWriteToTheInbox() =
        runBlocking {
            withMessageRepository { fixture ->
                fixture.pinBob(PeerKeyStatus.UNVERIFIED)
                val push = fixture.addIncoming(1).copy(payload = byteArrayOf(-1)).toPush()

                assertTrue(fixture.repository.acceptEncryptedPush(owner, push) is AppResult.Failure)
                assertTrue(fixture.rows().isEmpty())
                assertTrue(
                    fixture.database
                        .incomingReceiptStateDao()
                        .pending(owner.value, 1)
                        .isEmpty(),
                )
                assertNull(fixture.database.syncCursorDao().getByUserId(owner.value))
            }
        }

    /** Sets the test peer's pin with the requested trust status. */
    private suspend fun MessageRepositoryFixture.pinBob(status: PeerKeyStatus) {
        database.peerKeyDao().insert(
            PeerKeyEntity(
                ownerId = owner.value,
                userId = "bob",
                algorithm = IDENTITY_KEY_ALGORITHM,
                agreementKey = ByteArray(32) { 1 },
                signingKey = ByteArray(32) { 2 },
                firstSeenAtMicros = 0L,
                verifiedAtMicros = if (status == PeerKeyStatus.VERIFIED) 1L else null,
                status = status,
            ),
        )
    }

    /** Preserves the stored envelope and server metadata in a synthetic push. */
    private fun MessageDto.toPush(): EncryptedInboxPush = EncryptedInboxPush(testChat, MessageId(id), createdAt, payload)
}
