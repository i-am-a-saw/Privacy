package com.iamasaw.privacy.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.ConversationSummary
import kotlinx.coroutines.flow.Flow

/** Stores cached direct conversations and derives chat list summaries from their messages. */
@Dao
interface ConversationDao {
    /** Inserts [conversation] or updates its cached metadata if its ID already exists. */
    @Upsert
    suspend fun upsert(conversation: ConversationEntity)

    /** Returns the cached conversation for [id], or null when it has no local row. */
    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getById(id: String): ConversationEntity?

    /** Emits conversations with their latest message preview, rejection state, and local unread count.
     * Orders them by latest message time, falling back to conversation creation time
     * for empty chats. */
    @Query(
        """
        SELECT c.*,
            CASE WHEN latest.undecryptable_reason IS NULL THEN latest.text END AS last_message_preview,
            latest.undecryptable_reason IS NOT NULL AS last_message_undecryptable,
            COALESCE(latest.server_created_at_micros, latest.local_created_at_micros)
                AS last_message_at_micros,
            (SELECT COUNT(*) FROM messages AS unread
             WHERE unread.conversation_id = c.id AND unread.is_unread = 1) AS unread_count
        FROM conversations AS c
        LEFT JOIN messages AS latest ON latest.id = (
            SELECT m.id FROM messages AS m
            WHERE m.conversation_id = c.id
            ORDER BY COALESCE(m.server_created_at_micros, m.local_created_at_micros) DESC,
                m.id DESC
            LIMIT 1
        )
        ORDER BY COALESCE(
            latest.server_created_at_micros, latest.local_created_at_micros, c.created_at_micros
        ) DESC, c.id DESC
    """,
    )
    fun observeAll(): Flow<List<ConversationSummary>>
}
