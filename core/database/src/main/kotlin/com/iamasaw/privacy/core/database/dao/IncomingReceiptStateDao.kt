package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity
import kotlinx.coroutines.flow.Flow

/** Persists the recipient's receipt queue in Room. A request remains
 * pending until the server-acknowledged level catches up with the requested level. */
@Dao
interface IncomingReceiptStateDao {
    /** Adds [receipt] when the account and message pair has no row yet.
     * An existing row keeps its requested and acknowledged levels. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(receipt: IncomingReceiptStateEntity)

    /** Emits whether any receipt for [ownerId] has a requested level above
     * its acknowledged level. The sync layer uses this to schedule receipt work. */
    @Query(
        """
            SELECT EXISTS (
                SELECT 1 FROM incoming_receipt_state
                WHERE owner_id = :ownerId AND acknowledged_level < requested_level
            )
        """,
    )
    fun observeHasPending(ownerId: String): Flow<Boolean>

    /** Returns up to [limit] pending receipts for [ownerId], highest requested level first
     * and then by message ID. This lets the sender batch receipts of the same kind. */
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

    /** Raises the requested level to [level] for existing [messageIds] belonging to [ownerId].
     * Rows already at that level or higher are left as they are. */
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

    /**
     * Reduces [ownerId]'s unacknowledged [readLevel] requests to [deliveredLevel].
     *
     * Preserves delivery work and any reads the server has already acknowledged.
     */
    @Query(
        """
            UPDATE incoming_receipt_state
            SET requested_level = :deliveredLevel
            WHERE owner_id = :ownerId
                AND requested_level = :readLevel
                AND acknowledged_level < :readLevel
        """,
    )
    suspend fun discardPendingReads(
        ownerId: String,
        readLevel: Int,
        deliveredLevel: Int,
    )

    /** Records [level] for [ownerId]'s [messageIds] after server acknowledgement.
     * Only advances the stored level and never exceeds the requested level.
     * A newer read request can stay pending after delivery succeeds. */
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
