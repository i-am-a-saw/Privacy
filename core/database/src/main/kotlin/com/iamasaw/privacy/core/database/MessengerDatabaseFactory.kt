package com.iamasaw.privacy.core.database

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.iamasaw.privacy.core.database.migration.Migration1to2
import com.iamasaw.privacy.core.database.migration.Migration2to3
import com.iamasaw.privacy.core.database.migration.Migration3to4
import com.iamasaw.privacy.core.database.migration.Migration4to5
import com.iamasaw.privacy.core.database.migration.Migration5to6
import kotlinx.coroutines.CoroutineDispatcher

private const val DATABASE_NAME = "messenger.db"

/** Builds the app's Room database with bundled SQLite and the migrations required
 * to preserve existing data during upgrades. */
object MessengerDatabaseFactory {
    /** Builds the database file identified by [name] using the application context from [context].
     * Room runs asynchronous queries on [queryDispatcher]. */
    fun create(
        context: Context,
        queryDispatcher: CoroutineDispatcher,
        name: String = DATABASE_NAME,
    ): MessengerDatabase =
        Room
            .databaseBuilder<MessengerDatabase>(
                context = context.applicationContext,
                name = name,
            ).setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(queryDispatcher)
            .addMigrations(Migration1to2)
            .addMigrations(Migration2to3)
            .addMigrations(Migration3to4)
            .addMigrations(Migration4to5)
            .addMigrations(Migration5to6)
            .build()
}
