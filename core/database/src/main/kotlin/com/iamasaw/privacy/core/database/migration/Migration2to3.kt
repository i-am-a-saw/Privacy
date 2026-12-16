package com.iamasaw.privacy.core.database.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.iamasaw.privacy.core.database.RECEIPT_SCHEMA_VERSION

/** Upgrades version 2 to version 3 by adding persistent delivery
 * and read receipt state for incoming messages. */
object Migration2to3 : Migration(2, RECEIPT_SCHEMA_VERSION) {
    /** Creates the receipt state table and its message index on [connection].
     * The foreign key removes receipt state when the referenced local message is deleted. */
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS incoming_receipt_state (
                owner_id TEXT NOT NULL,
                message_id TEXT NOT NULL,
                requested_level INTEGER NOT NULL,
                acknowledged_level INTEGER NOT NULL,
                PRIMARY KEY (owner_id, message_id),
                FOREIGN KEY (message_id) REFERENCES messages (id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        connection.execSQL(
            """
            CREATE INDEX IF NOT EXISTS index_incoming_receipt_state_message_id
            ON incoming_receipt_state (message_id)
            """.trimIndent(),
        )
    }
}
