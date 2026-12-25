package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import com.iamasaw.privacy.core.database.entity.PeerKeyEntity
import kotlinx.coroutines.flow.Flow

/** Reads and records the public key pairs pinned by a local account. */
@Dao
interface PeerKeyDao {
    /** Returns the pin belonging to [ownerId] for [userId], if one exists. */
    @Query("SELECT * FROM peer_keys WHERE owner_id = :ownerId AND user_id = :userId")
    suspend fun find(
        ownerId: String,
        userId: String,
    ): PeerKeyEntity?

    /** Inserts the first pin for a peer and rejects an attempt to overwrite it. */
    @Insert
    suspend fun insert(pin: PeerKeyEntity)

    /** Marks the pin as changed while preserving its original public keys and timestamps. */
    @Query(
        """
            UPDATE peer_keys
            SET status = 'CHANGED'
            WHERE owner_id = :ownerId AND user_id = :userId
        """,
    )
    suspend fun markChanged(
        ownerId: String,
        userId: String,
    )

    /**
     * Records when [ownerId] verified the current usable pin for [userId].
     */
    @Query(
        """
            UPDATE peer_keys
            SET status = 'VERIFIED', verified_at_micros = :verifiedAtMicros
            WHERE owner_id = :ownerId AND user_id = :userId
                AND status IN ('UNVERIFIED', 'VERIFIED')
        """,
    )
    suspend fun markVerified(
        ownerId: String,
        userId: String,
        verifiedAtMicros: Long,
    ): Int

    /**
     * Emits whether [ownerId]'s pin for [userId] is blocked by a key change.
     */
    @Query(
        """
            SELECT EXISTS (
                SELECT 1
                FROM peer_keys
                WHERE owner_id = :ownerId
                    AND user_id = :userId
                    AND status = 'CHANGED'
            )
        """,
    )
    fun observeChanged(
        ownerId: String,
        userId: String,
    ): Flow<Boolean>

    /**
     * Replaces the stored fields of an existing [pin].
     */
    @Update
    suspend fun update(pin: PeerKeyEntity): Int
}
