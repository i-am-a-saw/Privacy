package com.iamasaw.privacy.core.database

import androidx.room3.Database
import androidx.room3.RoomDatabase
import com.iamasaw.privacy.core.database.dao.AttachmentDao
import com.iamasaw.privacy.core.database.dao.ContactDao
import com.iamasaw.privacy.core.database.dao.ConversationDao
import com.iamasaw.privacy.core.database.dao.IncomingReceiptStateDao
import com.iamasaw.privacy.core.database.dao.MessageDao
import com.iamasaw.privacy.core.database.dao.PeerKeyDao
import com.iamasaw.privacy.core.database.dao.SyncCursorDao
import com.iamasaw.privacy.core.database.entity.AttachmentEntity
import com.iamasaw.privacy.core.database.entity.ContactEntity
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.IncomingReceiptStateEntity
import com.iamasaw.privacy.core.database.entity.MessageEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyEntity
import com.iamasaw.privacy.core.database.entity.SyncCursorEntity

internal const val RECEIPT_SCHEMA_VERSION = 3
internal const val PEER_KEY_SCHEMA_VERSION = 4
internal const val MESSAGE_FAILURE_SCHEMA_VERSION = 5
internal const val ATTACHMENT_SCHEMA_VERSION = 6

/** Stores local chat history, attachment metadata, contacts, inbox cursors, receipt state, and key pins. */
@Database(
    entities = [
        ContactEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        SyncCursorEntity::class,
        IncomingReceiptStateEntity::class,
        PeerKeyEntity::class,
        AttachmentEntity::class,
    ],
    version = ATTACHMENT_SCHEMA_VERSION,
    exportSchema = true,
)
abstract class MessengerDatabase : RoomDatabase() {
    /** Returns the DAO for saved contacts. */
    abstract fun contactDao(): ContactDao

    /** Returns the DAO for cached conversations and chat list summaries. */
    abstract fun conversationDao(): ConversationDao

    /** Returns the DAO for message history, pending sends, and unread state. */
    abstract fun messageDao(): MessageDao

    /**
     * Returns the DAO for attachment metadata and local transfer state.
     */
    abstract fun attachmentDao(): AttachmentDao

    /** Returns the DAO for each account's saved inbox sync position. */
    abstract fun syncCursorDao(): SyncCursorDao

    /** Returns the DAO that tracks delivery and read receipts this device needs to send. */
    abstract fun incomingReceiptStateDao(): IncomingReceiptStateDao

    /** Returns the DAO for storing and checking pinned public identity keys. */
    abstract fun peerKeyDao(): PeerKeyDao
}
