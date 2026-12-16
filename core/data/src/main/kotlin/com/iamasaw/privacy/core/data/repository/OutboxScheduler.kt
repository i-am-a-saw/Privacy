package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId

/** Schedules the work that sends locally queued messages. */
interface OutboxScheduler {
    /** Requests an outbox run for [owner] and [conversationId]. */
    suspend fun schedule(
        owner: UserId,
        conversationId: ConversationId,
    )
}
