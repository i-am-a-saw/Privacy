package com.iamasaw.privacy.core.database.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.iamasaw.privacy.core.database.MESSAGE_FAILURE_SCHEMA_VERSION
import com.iamasaw.privacy.core.database.PEER_KEY_SCHEMA_VERSION

/**
 * Adds a nullable message rejection code while preserving existing chat history.
 */
object Migration4to5 : Migration(PEER_KEY_SCHEMA_VERSION, MESSAGE_FAILURE_SCHEMA_VERSION) {
    /**
     * Adds the rejection column to the existing messages table.
     */
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE messages ADD COLUMN undecryptable_reason TEXT")
    }
}
