package com.iamasaw.privacy.core.network.message

import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto

/** Defines the server operations for sending messages and fetching inbox history in pages. */
interface MessageRemoteDataSource {
    /**
     * Sends [message] with its existing ID and returns the stored server row. The same ID is used
     * when a send is retried.
     */
    suspend fun insert(message: MessageInsertDto): MessageDto

    /**
     * Fetches up to [pageSize] messages after [cursor], oldest first. A null cursor starts at the
     * beginning of the available history.
     */
    suspend fun fetchSince(
        cursor: MessageCursorDto?,
        pageSize: Int = 100,
    ): List<MessageDto>
}
