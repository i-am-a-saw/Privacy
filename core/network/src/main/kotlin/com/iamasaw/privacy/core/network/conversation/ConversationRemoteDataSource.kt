package com.iamasaw.privacy.core.network.conversation

import com.iamasaw.privacy.core.network.dto.ConversationDto

/** Opens direct chats and fetches server conversations for the signed-in account. */
interface ConversationRemoteDataSource {
    /** Gets or creates a direct chat with [otherUser] and returns its conversation ID. */
    suspend fun startDirectChat(otherUser: String): String

    /** Fetches the conversations visible to the current account, including their members. */
    suspend fun fetchMyConversations(): List<ConversationDto>
}
