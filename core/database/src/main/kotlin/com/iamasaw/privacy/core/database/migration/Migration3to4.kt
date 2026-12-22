package com.iamasaw.privacy.core.database.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.iamasaw.privacy.core.database.PEER_KEY_SCHEMA_VERSION
import com.iamasaw.privacy.core.database.RECEIPT_SCHEMA_VERSION

object Migration3to4 : Migration(RECEIPT_SCHEMA_VERSION, PEER_KEY_SCHEMA_VERSION) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
                CREATE TABLE IF NOT EXISTS peer_keys (
                    owner_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    algorithm TEXT NOT NULL,
                    agreement_key BLOB NOT NULL,
                    signing_key BLOB NOT NULL,
                    first_seen_at_micros INTEGER NOT NULL,
                    verified_at_micros INTEGER,
                    status TEXT NOT NULL,
                    PRIMARY KEY (owner_id, user_id)
                )
            """.trimIndent()
        )
    }
}