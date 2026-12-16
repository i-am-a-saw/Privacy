package com.iamasaw.privacy.core.database.dao

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import com.iamasaw.privacy.core.database.entity.MessageEntity

/**
 * Reads and writes the messages saved on this device. The chat screen uses
 * it to load history, the outbox uses it to pick the next message to send,
 * and receipt sync uses it to find the messages whose delivery or read
 * status needs to be reported or checked.
 */
@Dao
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
interface MessageDao {
    /**
     * Saves [message] as a new row and returns SQLite's numeric row ID.
     * Returns -1 if a conflict caused Room to skip the insert.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    /**
     * Saves [message] using its message ID. Creates the row on first save
     * and updates it with the supplied values when that ID already exists.
     */
    @Upsert
    suspend fun upsert(message: MessageEntity)

    /**
     * Looks up one locally saved message by [id]. Returns null if the message
     * has no row on this device.
     */
    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getById(id: String): MessageEntity?

    /**
     * Checks which of the supplied [messageIds] can get a read receipt. Each
     * message must belong to [conversationId], come from someone other than
     * [ownerId], and have a server creation timestamp. The receipt repository
     * uses the returned IDs to queue read receipts for messages shown in chat.
     */
    @Query(
        """
            SELECT id FROM messages
            WHERE conversation_id = :conversationId AND sender_id <> :ownerId
                AND server_created_at_micros IS NOT NULL AND id IN (:messageIds)
        """,
    )
    suspend fun incomingIdsForReceipts(
        ownerId: String,
        conversationId: String,
        messageIds: List<String>,
    ): List<String>

    /**
     * Finds messages sent by [ownerId] whose local status can still advance.
     * A sent message can become delivered or read, and a delivered message can
     * become read. Returns up to [limit] IDs in ID order so the repository can
     * fetch their latest receipts from Supabase. Pass null for [afterId] on the
     * first page, then the last ID from the previous page to continue.
     */
    @Query(
        """
            SELECT id FROM messages
            WHERE sender_id = :ownerId AND status IN ('SENT', 'DELIVERED')
                AND (:afterId IS NULL OR id > :afterId)
            ORDER BY id
            LIMIT :limit
        """,
    )
    suspend fun outgoingIdsAwaitingReceipts(
        ownerId: String,
        afterId: String?,
        limit: Int,
    ): List<String>

    /**
     * Supplies the chat screen with pages of messages for [conversationId],
     * starting with the newest. A message is ordered by its server creation
     * time when available, or its local creation time while waiting for one.
     * Message ID breaks ties between messages with the same timestamp.
     */
    @Query(
        """
        SELECT * FROM messages WHERE conversation_id = :conversationId
        ORDER BY COALESCE(server_created_at_micros, local_created_at_micros) DESC, id DESC
    """,
    )
    fun pagingSource(conversationId: String): PagingSource<Int, MessageEntity>

    /**
     * Returns all messages still queued for sending in [conversationId].
     * The oldest local creation time comes first, with message ID breaking ties.
     */
    @Query(
        """
        SELECT * FROM messages
        WHERE conversation_id = :conversationId AND status = 'PENDING'
        ORDER BY local_created_at_micros ASC, id ASC
    """,
    )
    suspend fun getPending(conversationId: String): List<MessageEntity>

    /**
     * Clears the unread flag on every locally unread message in [conversationId]
     * and returns the number of rows changed. This resets the chat's local
     * unread count. The receipt queue handles read receipts sent to Supabase.
     */
    @Query(
        """
        UPDATE messages SET is_unread = 0
        WHERE conversation_id = :conversationId AND is_unread = 1
    """,
    )
    suspend fun markConversationRead(conversationId: String): Int

    /**
     * Returns the largest local creation timestamp, in epoch microseconds,
     * among [owner]'s messages in [conversationId]. The repository uses it to
     * give a new outgoing message a later timestamp and preserve send order.
     * Returns null if [owner] has no messages in this chat.
     */
    @Query(
        """
    SELECT MAX(local_created_at_micros) FROM messages
    WHERE conversation_id = :conversationId AND sender_id = :owner
    """,
    )
    suspend fun latestOutgoingMicros(
        owner: String,
        conversationId: String,
    ): Long?

    /**
     * Lists the chats where [owner] has at least one message queued for sending.
     * Each chat ID appears once, so sync can schedule an outbox run for each chat.
     */
    @Query(
        """
            SELECT DISTINCT conversation_id FROM messages
            WHERE sender_id = :owner AND status = 'PENDING'
        """,
    )
    suspend fun pendingConversationIds(owner: String): List<String>

    /**
     * Picks the one message the outbox should try next for [owner] in
     * [conversationId]. Chooses the oldest pending message by local creation
     * time, using message ID to break ties. Returns null when the queue is empty.
     */
    @Query(
        """
        SELECT * FROM messages
        WHERE sender_id = :owner
            AND conversation_id = :conversationId
            AND status = 'PENDING'
        ORDER BY local_created_at_micros ASC, id ASC
        LIMIT 2
    """,
    )
    suspend fun nextPending(
        owner: String,
        conversationId: String,
    ): MessageEntity?
}
