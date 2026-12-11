package com.iamasaw.privacy.sync.di

import com.iamasaw.privacy.core.data.repository.OutboxScheduler
import com.iamasaw.privacy.sync.DefaultSyncSession
import com.iamasaw.privacy.sync.PendingMessages
import com.iamasaw.privacy.sync.RoomPendingMessages
import com.iamasaw.privacy.sync.SyncSession
import com.iamasaw.privacy.sync.push.DefaultInboxNotification
import com.iamasaw.privacy.sync.push.InboxNotification
import com.iamasaw.privacy.sync.work.WorkSyncScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @Binds
    abstract fun bindOutbox(impl: WorkSyncScheduler): OutboxScheduler

    @Binds
    abstract fun bindPendingMessages(impl: RoomPendingMessages): PendingMessages

    @Binds
    abstract fun bindSyncSession(impl: DefaultSyncSession): SyncSession

    @Binds
    abstract fun bindInboxNotification(impl: DefaultInboxNotification): InboxNotification
}
