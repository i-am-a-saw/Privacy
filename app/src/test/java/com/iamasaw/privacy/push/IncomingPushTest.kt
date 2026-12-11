package com.iamasaw.privacy.push

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncomingPushTest {
    private val conversationId = "a1324854-721c-4afb-98d2-749dce8aaf01"
    private val messageId = "8dae6ed2-955d-4ec4-8834-31c31bb48fe2"
    private val payload =
        mapOf(
            "type" to "message_created",
            "conversationId" to conversationId.uppercase(),
            "messageId" to messageId,
        )

    @Test
    fun validPayloadReturnsCanonicalIds() {
        assertEquals(
            IncomingPush(ConversationId(conversationId), MessageId(messageId)),
            parseIncomingPush(payload),
        )
    }

    @Test
    fun unrelatedPushTypeIsIgnored() {
        assertNull(parseIncomingPush(payload + ("type" to "message_read")))
    }

    @Test
    fun bothIdsAreRequired() {
        assertNull(parseIncomingPush(payload - "conversationId"))
        assertNull(parseIncomingPush(payload - "messageId"))
    }

    @Test
    fun invalidAndNoncanonicalIdsAreRejected() {
        assertNull(parseIncomingPush(payload + ("conversationId" to "invalid-id")))
        assertNull(parseIncomingPush(payload + ("messageId" to "1-2-3-4-5")))
    }
}
