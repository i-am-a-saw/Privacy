package com.iamasaw.privacy.core.database.di

import android.content.Context
import com.iamasaw.privacy.core.common.dispatcher.Dispatcher
import com.iamasaw.privacy.core.common.dispatcher.MessengerDispatchers
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.MessengerDatabaseFactory
import com.iamasaw.privacy.core.database.dao.ContactDao
import com.iamasaw.privacy.core.database.dao.ConversationDao
import com.iamasaw.privacy.core.database.dao.MessageDao
import com.iamasaw.privacy.core.database.dao.SyncCursorDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

/**
 * Registers the app's shared Room database in Hilt's [SingletonComponent].
 * Each DAO provided here comes from that same database instance.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    /**
     * Provides the shared [MessengerDatabase] using the application [context].
     * Passes the injected I/O [queryDispatcher] to Room for asynchronous queries.
     */
    @Provides
    @Singleton
    fun provideMessengerDatabase(
        @ApplicationContext context: Context,
        @Dispatcher(MessengerDispatchers.IO) queryDispatcher: CoroutineDispatcher,
    ): MessengerDatabase =
        MessengerDatabaseFactory.create(
            context = context,
            queryDispatcher = queryDispatcher,
        )

    /** Provides the DAO for contacts saved on this device from [database]. */
    @Provides
    fun provideContactDao(database: MessengerDatabase): ContactDao = database.contactDao()

    /** Provides the DAO for cached conversations and chat list summaries from [database]. */
    @Provides
    fun provideConversationDao(database: MessengerDatabase): ConversationDao = database.conversationDao()

    /** Provides the DAO for message history, pending sends, and unread state from [database]. */
    @Provides
    fun provideMessageDao(database: MessengerDatabase): MessageDao = database.messageDao()

    /** Provides the DAO for each account's saved inbox sync position from [database]. */
    @Provides
    fun provideSyncCursorDao(database: MessengerDatabase): SyncCursorDao = database.syncCursorDao()
}
