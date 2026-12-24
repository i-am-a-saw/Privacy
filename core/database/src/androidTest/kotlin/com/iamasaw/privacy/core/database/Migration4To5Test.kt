package com.iamasaw.privacy.core.database

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.database.migration.Migration4to5
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies that the message rejection column is added without changing existing chat history. */
@RunWith(AndroidJUnit4::class)
class Migration4To5Test {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "migration-4-5-test.db"

    @get:Rule
    val helper =
        MigrationTestHelper(
            instrumentation = instrumentation,
            file = context.getDatabasePath(name),
            driver = BundledSQLiteDriver(),
            databaseClass = MessengerDatabase::class,
        )

    /** Removes the previous test fixture before creating the version 4 database. */
    @Before
    fun resetTestDatabase() {
        context.deleteDatabase(name)
    }

    /** Checks the schema and confirms that an existing message remains readable and unread. */
    @Test
    fun migrationPreservesExistingMessage() =
        runTest {
            helper.createDatabase(PEER_KEY_SCHEMA_VERSION).use { connection ->
                connection.execSQL(
                    """
                    INSERT INTO conversations
                        (id, peer_user_id, peer_username, peer_display_name, created_at_micros)
                    VALUES ('chat', 'bob', 'bob', 'Bob', 1000)
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    INSERT INTO messages
                        (id, conversation_id, sender_id, text, local_created_at_micros, status, is_unread)
                    VALUES ('message', 'chat', 'bob', 'Hello', 1000, 'SENT', 1)
                    """.trimIndent(),
                )
            }

            helper.runMigrationsAndValidate(MESSAGE_FAILURE_SCHEMA_VERSION, listOf(Migration4to5)).use { connection ->
                connection.prepare("SELECT text, is_unread, undecryptable_reason FROM messages").use { row ->
                    assertTrue(row.step())
                    assertEquals("Hello", row.getText(0))
                    assertEquals(1L, row.getLong(1))
                    assertTrue(row.isNull(2))
                    assertFalse(row.step())
                }
            }
        }
}
