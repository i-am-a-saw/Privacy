package com.iamasaw.privacy.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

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
    companion object {
        const val DELIVERED_LEVEL = 1
        const val READ_LEVEL = 2
    }
}
