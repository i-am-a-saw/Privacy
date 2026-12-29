package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import com.iamasaw.privacy.core.database.entity.AttachmentEntity

/**
 * Reads and creates attachment rows owned by local messages.
 */
@Dao
interface AttachmentDao {
    /**
     * Inserts [attachment] after its parent message exists. Rejects a duplicate.
     */
    @Insert
    suspend fun insert(attachment: AttachmentEntity)

    /**
     * Returns the attachment for [messageId], if the message has one.
     */
    @Query("SELECT * FROM attachments WHERE message_id = :messageId")
    suspend fun findByMessageId(messageId: String): AttachmentEntity?
}
