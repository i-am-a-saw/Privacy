package com.iamasaw.privacy.core.network.receipt

import com.iamasaw.privacy.core.network.dto.MessageReceiptDto

interface ReceiptRemoteDataSource {
    suspend fun acknowledge(
        messageIds: List<String>,
        kind: String,
    )

    suspend fun fetchForMessage(messageIds: List<String>): List<MessageReceiptDto>
}
