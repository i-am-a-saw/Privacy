package com.iamasaw.privacy.sync

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import androidx.work.await
import com.iamasaw.privacy.core.data.repository.OutboxScheduler
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class WorkSyncScheduler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : OutboxScheduler {
        private val work: WorkManager
            get() = WorkManager.getInstance(context)

        override suspend fun schedule(
            owner: UserId,
            conversationId: ConversationId,
        ) {
            work
                .enqueueUniqueWork(
                    SyncWork.outboxName(owner, conversationId),
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    SyncWork.outbox(owner, conversationId),
                ).await()
        }

        suspend fun inbox(owner: UserId) {
            work
                .enqueueUniqueWork(
                    SyncWork.inboxName(owner),
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    SyncWork.inbox(owner),
                ).await()
        }

        suspend fun cancel(owner: UserId) {
            work.cancelAllWorkByTag(SyncWork.tag(owner)).await()
        }
    }
