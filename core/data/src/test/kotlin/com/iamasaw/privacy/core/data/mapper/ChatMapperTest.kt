package com.iamasaw.privacy.core.data.mapper

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.crypto.body.MessageBody
import com.iamasaw.privacy.core.crypto.body.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.body.MessageBodyType
import com.iamasaw.privacy.core.crypto.cipher.CipherRegistry
import com.iamasaw.privacy.core.crypto.cipher.CipherSuite
import com.iamasaw.privacy.core.crypto.cipher.MessageRejectedException
import com.iamasaw.privacy.core.crypto.cipher.NoOpCipher
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.PeerKeyResult
import com.iamasaw.privacy.core.data.repository.isPermanentSendStatus
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.model.MessageStatus
import com.iamasaw.privacy.core.model.UndecryptableReason
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.MessageDto
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ChatMapperTest {
    private val codec = MessageBodyCodec()
    private val payloads =
        MessagePayloadMapper(
            codec,
            CipherRegistry(listOf(NoOpCipher())),
            object : KeyRepository {
                override fun observePeerKeyChanged(
                    ownerId: UserId,
                    peerId: UserId,
                ) = flowOf(false)

                override suspend fun acknowledgePeerKeyChange(
                    ownerId: UserId,
                    peerId: UserId,
                ): AppResult<Boolean> = AppResult.Success(false)

                /** Fails if legacy decoding attempts to publish an identity. */
                override suspend fun ensurePublished(userId: UserId): AppResult<Unit> =
                    error("Legacy decoding must not publish an identity")

                /** Fails if legacy decoding attempts to fetch a peer key. */
                override suspend fun refreshPeerKey(
                    ownerId: UserId,
                    peerId: UserId,
                ): AppResult<PeerKeyResult> = error("Legacy decoding must not look up a peer key")
            },
        )

    @Test
    fun timestampRoundTripPreservesMicroseconds() {
        val instant = Instant.parse("2026-11-25T12:00:00.123456Z")

        assertEquals(
            instant,
            instant.toEpochMicros().toInstantFromMicros(),
        )
    }

    @Test
    fun timestampBeforeEpochRoundTrips() {
        val instant = Instant.parse("1969-12-31T23:59:59.999999Z")

        assertEquals(-1L, instant.toEpochMicros())
        assertEquals(instant, (-1L).toInstantFromMicros())
    }

    /** Checks that existing legacy history preserves its text and client timestamp without a key lookup. */
    @Test
    fun legacyMessageDecodesWithoutPeerKeys() =
        runBlocking {
            val original = row()
            val decoded = payloads.incoming(legacyMessage(original), UserId("bob"), UserId("alice"))

            assertEquals(original.id, decoded.id)
            assertEquals(original.text, decoded.text)
            assertEquals(original.localCreatedAtMicros, decoded.localCreatedAtMicros)
            assertEquals(MessageStatus.SENT.name, decoded.status)
            assertTrue(decoded.isUnread)
        }

    /** Classifies a body whose client timestamp cannot be stored in epoch microseconds. */
    @Test
    fun overflowingClientTimestampIsRejected() {
        val body = MessageBody(MessageBodyType.TEXT, "Hello", Instant.MAX)
        val message = legacyMessage(row()).copy(payload = codec.encode(body))

        val failure =
            assertThrows(MessageRejectedException::class.java) {
                runBlocking { payloads.incoming(message, UserId("bob"), UserId("alice")) }
            }
        assertEquals(UndecryptableReason.INVALID_BODY, failure.reason)
    }

    @Test
    fun duplicateDoesNotRestoreUnreadOrDowngradeReadStatus() {
        val existing =
            row().copy(
                status = MessageStatus.READ.name,
                isUnread = false,
            )

        val incoming =
            row().copy(
                status = MessageStatus.SENT.name,
                isUnread = true,
                localCreatedAtMicros = 999L,
            )

        val merged = incoming.mergeExisting(existing)

        assertFalse(merged.isUnread)
        assertEquals(MessageStatus.READ.name, merged.status)
        assertEquals(
            existing.localCreatedAtMicros,
            merged.localCreatedAtMicros,
        )
    }

    /** Checks that the owner reading their own legacy message leaves it read. */
    @Test
    fun ownLegacyMessageIsNotUnread() =
        runBlocking {
            val response = legacyMessage(row())
            assertFalse(payloads.incoming(response, UserId("alice"), UserId("bob")).isUnread)
        }

    @Test
    fun sendPolicyDistinguishesRetryFromPermanentRejection() {
        listOf(400, 403, 404, 409, 422).forEach {
            assertTrue(isPermanentSendStatus(it))
        }

        listOf(200, 401, 408, 425, 429, 500, 503).forEach {
            assertFalse(isPermanentSendStatus(it))
        }
    }

    /** Encodes [row] in the plaintext format used by legacy server messages. */
    private fun legacyMessage(row: MessageEntity): MessageDto =
        MessageDto(
            id = row.id,
            conversationId = row.conversationId,
            senderId = row.senderId,
            payload =
                codec.encode(
                    MessageBody(MessageBodyType.TEXT, row.text, row.localCreatedAtMicros.toInstantFromMicros()),
                ),
            cipherSuite = CipherSuite.NONE_V0.value,
            createdAt = "2026-11-25T12:00:01.123456Z",
        )

    private fun row(): MessageEntity =
        MessageEntity(
            id = "message",
            conversationId = "conversation",
            senderId = "alice",
            text = "Hello",
            localCreatedAtMicros =
                Instant
                    .parse("2026-11-25T12:00:00.123456Z")
                    .toEpochMicros(),
        )
}
