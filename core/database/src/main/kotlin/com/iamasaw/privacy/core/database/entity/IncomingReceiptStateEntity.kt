package com.iamasaw.privacy.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

/**
* Tracks receipts this device needs to send for one incoming message. A receipt
* tells the sender's app that the recipient saved the message or that it became
* visible in the open chat.
*
* [requestedLevel] records what the recipient's app wants to report.
* [acknowledgedLevel] records what the server has accepted and starts at zero.
* When the requested level is higher, there is still a receipt to send.
*
* The row belongs to [ownerId] and [messageId]. Deleting the local message
* deletes its receipt state.
*/
@Entity(
    tableName = "incoming_receipt_state",
    primaryKeys = ["owner_id", "message_id"],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["message_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["message_id"])],
)
data class IncomingReceiptStateEntity(
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "requested_level") val requestedLevel: Int,
    @ColumnInfo(name = "acknowledged_level") val acknowledgedLevel: Int = 0,
) {
    /** Defines receipt levels in ascending order, from delivered to read. */
    companion object {
        const val DELIVERED_LEVEL = 1
        const val READ_LEVEL = 2
    }
}
