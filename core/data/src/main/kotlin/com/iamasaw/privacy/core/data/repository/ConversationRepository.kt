package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import kotlinx.coroutines.flow.Flow

/** Exposes cached conversation summaries and opens direct chats. */
interface ConversationRepository {
    /** Emits the current conversation summaries, including previews and unread counts. */
    fun observeAll(): Flow<List<Conversation>>

    /** Gets or creates a direct chat with [otherUserId] and returns its ID. */
    suspend fun startDirectChat(otherUserId: UserId): AppResult<ConversationId>
}
