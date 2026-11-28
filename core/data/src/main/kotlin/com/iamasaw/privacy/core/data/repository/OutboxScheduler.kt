package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId

interface OutboxScheduler {
    suspend fun schedule(
        owner: UserId,
        conversationId: ConversationId,
    )
}
