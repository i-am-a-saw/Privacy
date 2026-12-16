package com.iamasaw.privacy.core.network.receipt

import com.iamasaw.privacy.core.network.dto.MessageReceiptDto

/**
 * Sends and fetches message receipts. A delivery receipt reports that the recipient's app saved the
 * message. A read receipt reports that it became visible in chat. Sending records the recipient's
 * report, and fetching lets the sender catch up on missed updates.
 */
interface ReceiptRemoteDataSource {
    /**
     * Records one delivery or read acknowledgement for every ID in [messageIds]. [kind] is delivered
     * or read and applies to the whole batch. The server accepts batches of 1 to 100 IDs.
     */
    suspend fun acknowledge(
        messageIds: List<String>,
        kind: String,
    )

    /**
     * Fetches the receipt rows visible to the signed-in user for [messageIds]. Each row identifies
     * who acknowledged the message and whether the server recorded a read.
     */
    suspend fun fetchForMessage(messageIds: List<String>): List<MessageReceiptDto>
}
