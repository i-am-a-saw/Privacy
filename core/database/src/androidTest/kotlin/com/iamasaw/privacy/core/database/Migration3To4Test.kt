package com.iamasaw.privacy.core.database

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.database.migration.Migration3to4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks that upgrading a receipt-era database creates peer key storage and preserves existing data. */
@RunWith(AndroidJUnit4::class)
class Migration3To4Test {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "migration-3-4-test.db"

    @get:Rule
    val helper =
        MigrationTestHelper(
            instrumentation = instrumentation,
            file = context.getDatabasePath(name),
            driver = BundledSQLiteDriver(),
            databaseClass = MessengerDatabase::class,
        )

    /** Removes this test's previous database before creating the version 3 fixture. */
    @Before
    fun resetTestDatabase() {
        context.deleteDatabase(name)
    }

    /** Verifies that receipt progress survives and the new table starts empty. */
    @Test
    fun migrationPreservesReceiptsAndMatchesExportedSchema() =
        runTest {
            helper.createDatabase(3).use { connection ->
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
                    VALUES ('message', 'chat', 'bob', 'Hello', 1000, 'SENT', 0)
                    """.trimIndent(),
                )
                connection.execSQL("INSERT INTO incoming_receipt_state VALUES ('alice', 'message', 2, 1)")
            }

            helper.runMigrationsAndValidate(4, listOf(Migration3to4)).use { connection ->
                connection.prepare("SELECT requested_level, acknowledged_level FROM incoming_receipt_state").use {
                    assertTrue(it.step())
                    assertEquals(2L, it.getLong(0))
                    assertEquals(1L, it.getLong(1))
                }
                connection.prepare("SELECT COUNT(*) FROM peer_keys").use {
                    assertTrue(it.step())
                    assertEquals(0L, it.getLong(0))
                }
            }
        }
}
