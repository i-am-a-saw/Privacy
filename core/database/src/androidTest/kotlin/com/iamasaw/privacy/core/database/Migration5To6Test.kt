package com.iamasaw.privacy.core.database

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.database.entity.AttachmentEntity
import com.iamasaw.privacy.core.database.migration.Migration5to6
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks the attachment schema, its parent constraint, and the production upgrade path. */
@RunWith(AndroidJUnit4::class)
class Migration5To6Test {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "migration-5-6-test.db"

    @get:Rule
    val helper =
        MigrationTestHelper(
            instrumentation = instrumentation,
            file = context.getDatabasePath(name),
            driver = BundledSQLiteDriver(),
            databaseClass = MessengerDatabase::class,
        )

    /** Removes the previous test fixture before creating a version 5 database. */
    @Before
    fun resetTestDatabase() {
        context.deleteDatabase(name)
    }

    /** Validates the exported schema and checks that deleting a message removes its attachment. */
    @Test
    fun migrationPreservesMessageAndCascadesAttachmentDeletion() =
        runTest {
            createVersionFiveHistory()

            helper.runMigrationsAndValidate(ATTACHMENT_SCHEMA_VERSION, listOf(Migration5to6)).use { connection ->
                connection.prepare("SELECT text, is_unread FROM messages WHERE id = 'message'").use { row ->
                    assertTrue(row.step())
                    assertEquals("Hello", row.getText(0))
                    assertEquals(1L, row.getLong(1))
                }
                connection.prepare("SELECT message_id FROM attachments").use { row ->
                    assertFalse(row.step())
                }

                connection.execSQL("PRAGMA foreign_keys = ON")
                connection.execSQL(
                    """
                    INSERT INTO attachments (message_id, kind, state, mime_type, progress_percent)
                    VALUES ('message', 'FILE', 'LOCAL', 'application/pdf', 0)
                    """.trimIndent(),
                )
                connection.execSQL("DELETE FROM messages WHERE id = 'message'")

                connection.prepare("SELECT message_id FROM attachments").use { row ->
                    assertFalse(row.step())
                }
            }
        }

    /** Opens the version 5 file with the production factory and round-trips an attachment through Room. */
    @Test
    fun productionFactoryMigratesAndOpensAttachmentDao() =
        runTest {
            createVersionFiveHistory()
            val database = MessengerDatabaseFactory.create(context, Dispatchers.IO, name)
            try {
                assertEquals("Hello", database.messageDao().getById("message")?.text)
                val attachmentDao = database.attachmentDao()
                assertNull(attachmentDao.findByMessageId("message"))
                val attachment =
                    AttachmentEntity(
                        messageId = "message",
                        kind = "FILE",
                        state = "REMOTE",
                        mimeType = "application/pdf",
                        sizeBytes = 512L,
                    )
                attachmentDao.insert(attachment)
                assertEquals(attachment, attachmentDao.findByMessageId("message"))
            } finally {
                database.close()
            }
        }

    /** Creates one conversation and an unread text message using the version 5 schema. */
    private suspend fun createVersionFiveHistory() {
        helper.createDatabase(MESSAGE_FAILURE_SCHEMA_VERSION).use { connection ->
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
    }
}
