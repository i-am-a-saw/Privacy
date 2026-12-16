package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.iamasaw.privacy.core.database.entity.SyncCursorEntity

/** Stores the inbox sync position for each account. */
@Dao
interface SyncCursorDao {
    /** Returns the saved cursor for [userId], or null when there is no previous sync position. */
    @Query("SELECT * FROM sync_cursor WHERE user_id = :userId")
    suspend fun getByUserId(userId: String): SyncCursorEntity?

    /** Saves [cursor] as the latest processed position for its account. */
    @Upsert
    suspend fun upsert(cursor: SyncCursorEntity)
}
