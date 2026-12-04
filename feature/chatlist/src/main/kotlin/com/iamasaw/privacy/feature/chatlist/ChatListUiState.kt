package com.iamasaw.privacy.feature.chatlist

import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId

data class ChatListUiState(
    val loading: Boolean = true,
    val conversations: List<Conversation> = emptyList(),
    val failed: Boolean = false,
    val picker: ContactPickerUiState? = null,
    val pendingConversationId: ConversationId? = null,
)

data class ContactPickerUiState(
    val loading: Boolean = true,
    val contacts: List<User> = emptyList(),
    val failed: Boolean = false,
    val startingUserId: UserId? = null,
    val error: AppError? = null,
)
