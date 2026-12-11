package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IncomingReceiptStateDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(receipt: IncomingReceiptStateEntity)

    @Query(
        """
            SELECT EXISTS (
                SELECT 1 FROM incoming_receipt_state
                WHERE owner_id = :ownerId AND acknowledged_level < requested_level
            )
        """,
    )
    fun observePending(ownerId: String): Flow<Boolean>

    @Query(
        """
            SELECT * FROM incoming_receipt_state
            WHERE owner_id = :ownerId AND acknowledged_level < requested_level
            ORDER BY requested_level DESC, message_id
            LIMIT :limit
        """,
    )
    suspend fun pending(
        ownerId: String,
        limit: Int,
    ): List<IncomingReceiptStateEntity>

    @Query(
        """
            UPDATE incoming_receipt_state SET requested_level = :level
            WHERE owner_id = :ownerId AND message_id IN (:messageIds)
                AND requested_level < :level
        """,
    )
    suspend fun advanceRequested(
        ownerId: String,
        messageIds: List<String>,
        level: Int,
    )

    @Query(
        """
        UPDATE incoming_receipt_state SET acknowledged_level = :level
        WHERE owner_id = :ownerId AND message_id IN (:messageIds)
            AND acknowledged_level < :level AND requested_level >= :level
        """,
    )
    suspend fun advanceAcknowledged(
        ownerId: String,
        messageIds: List<String>,
        level: Int,
    )
}
