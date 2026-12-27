package com.iamasaw.privacy.sync.work

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.await
import com.iamasaw.privacy.core.data.repository.OutboxScheduler
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.push.PushEnvelope
import com.iamasaw.privacy.sync.work.SyncWork.REGISTER_DEVICE_NAME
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

        suspend fun receipts(owner: UserId) {
            work
                .enqueueUniqueWork(
                    SyncWork.receiptsName(owner),
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    SyncWork.receipts(owner),
                ).await()
        }

        fun registerDevice(): Operation =
            work
                .enqueueUniqueWork(
                    REGISTER_DEVICE_NAME,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    SyncWork.registerDevice(),
                )

        fun pushInbox(
            owner: UserId,
            conversationId: ConversationId,
            messageId: MessageId,
            expedited: Boolean,
            envelope: PushEnvelope? = null,
        ): Operation =
            work
                .enqueueUniqueWork(
                    SyncWork.pushInboxName(owner, messageId),
                    ExistingWorkPolicy.KEEP,
                    SyncWork.pushInbox(owner, conversationId, messageId, expedited, envelope),
                )

        suspend fun cancel(owner: UserId) {
            work.cancelAllWorkByTag(SyncWork.tag(owner)).await()
        }
    }
