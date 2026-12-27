package com.iamasaw.privacy.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.sync.push.PushDeviceState
import com.iamasaw.privacy.sync.push.PushEnvelope
import com.iamasaw.privacy.sync.work.WorkSyncScheduler
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject

internal data class IncomingPush(
    val conversationId: ConversationId,
    val messageId: MessageId,
    val envelope: PushEnvelope? = null,
)

internal fun parseIncomingPush(data: Map<String, String>): IncomingPush? {
    if (data["type"] != "message_created") return null

    val conversationId = canonicalUuid(data["conversationId"])
    val messageId = canonicalUuid(data["messageId"])

    return if (conversationId != null && messageId != null) {
        IncomingPush(
            ConversationId(conversationId),
            MessageId(messageId),
            PushEnvelope.parse(data["envelope"], data["createdAt"]),
        )
    } else {
        null
    }
}

private fun canonicalUuid(value: String?): String? {
    if (value == null) return null

    return try {
        UUID.fromString(value).toString().takeIf { canonical ->
            canonical.equals(value, ignoreCase = true)
        }
    } catch (_: IllegalArgumentException) {
        null
    }
}

@AndroidEntryPoint
class MessagingService : FirebaseMessagingService() {
    @Inject lateinit var scheduler: WorkSyncScheduler

    @Inject lateinit var deviceState: PushDeviceState

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        if (token.isNotBlank()) {
            scheduler.registerDevice()
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val push = parseIncomingPush(message.data) ?: return
        val owner = deviceState.registeredOwner() ?: return

        scheduler.pushInbox(
            owner,
            push.conversationId,
            push.messageId,
            message.priority == RemoteMessage.PRIORITY_HIGH,
            envelope = push.envelope,
        )
    }
}
