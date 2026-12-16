package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.iamasaw.privacy.core.database.entity.ContactEntity
import kotlinx.coroutines.flow.Flow

/** Reads and updates the contacts saved on this device. */
@Dao
interface ContactDao {
    /** Emits saved contacts ordered by display name without regard to case, with user ID breaking ties. */
    @Query(
        """
            SELECT * FROM contacts
            ORDER BY display_name COLLATE NOCASE ASC, user_id ASC
        """,
    )
    fun observeAll(): Flow<List<ContactEntity>>

    /** Emits the contact for [userId], or null when the user is absent from the local contact list. */
    @Query("SELECT * FROM contacts WHERE user_id = :userId")
    fun observeById(userId: String): Flow<ContactEntity?>

    /** Inserts [contact] or updates the row with the same user ID. */
    @Upsert
    suspend fun upsert(contact: ContactEntity)

    /** Removes the contact for [userId] and returns the number of rows deleted. */
    @Query("DELETE FROM contacts WHERE user_id = :userId")
    suspend fun deleteById(userId: String): Int

    /** Removes all locally saved contacts and returns the number of rows deleted. */
    @Query("DELETE FROM contacts")
    suspend fun deleteAll(): Int
}
