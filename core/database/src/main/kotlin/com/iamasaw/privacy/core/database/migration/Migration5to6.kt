package com.iamasaw.privacy.core.database.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.iamasaw.privacy.core.database.ATTACHMENT_SCHEMA_VERSION
import com.iamasaw.privacy.core.database.MESSAGE_FAILURE_SCHEMA_VERSION

/**
 * Adds local attachment metadata and preserves the existing message rows.
 */
object Migration5to6 : Migration(MESSAGE_FAILURE_SCHEMA_VERSION, ATTACHMENT_SCHEMA_VERSION) {
    /** Creates the attachments table. SQLite removes its rows when their parent messages are deleted. */
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS attachments (
                message_id TEXT NOT NULL,
                kind TEXT NOT NULL,
                state TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                size_bytes INTEGER,
                progress_percent INTEGER NOT NULL,
                storage_path TEXT,
                local_path TEXT,
                ciphertext_sha256 TEXT,
                width_px INTEGER,
                height_px INTEGER,
                duration_millis INTEGER,
                PRIMARY KEY (message_id),
                FOREIGN KEY (message_id) REFERENCES messages (id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
    }
}
