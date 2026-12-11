package com.iamasaw.privacy.sync.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.data.repository.SendPendingResult
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.PendingMessages
import com.iamasaw.privacy.sync.SyncSession
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SendOutboxWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val messages: MessageRepository,
        private val pending: PendingMessages,
        private val session: SyncSession,
    ) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result {
            val owner = inputData.getString(SyncWork.OWNER)
            val conversation = inputData.getString(SyncWork.CONVERSATION)

            return if (owner == null || conversation == null) {
                Result.failure()
            } else {
                drain(UserId(owner), ConversationId(conversation))
            }
        }

        private suspend fun drain(
            owner: UserId,
            conversation: ConversationId,
        ): Result {
            var retry = false

            while (!retry && session.isCurrent(owner)) {
                val next = pending.first(owner, conversation) ?: break
                retry = messages.sendPending(next) is SendPendingResult.Retry
            }

            return if (retry) Result.retry() else Result.success()
        }
    }
