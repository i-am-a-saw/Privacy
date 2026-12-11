package com.iamasaw.privacy.sync.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.SyncSession
import com.iamasaw.privacy.sync.push.InboxNotification
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class InboxSyncWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val messages: MessageRepository,
        private val session: SyncSession,
        private val notification: InboxNotification,
    ) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result {
            val owner = inputData.getString(SyncWork.OWNER)?.let(::UserId)

            return when {
                owner == null -> {
                    Result.failure()
                }

                !session.isCurrent(owner) -> {
                    Result.success()
                }

                else -> {
                    when (messages.syncInbox()) {
                        is AppResult.Success -> {
                            notifyIfRequested(owner)
                            Result.success()
                        }

                        is AppResult.Failure -> {
                            Result.retry()
                        }
                    }
                }
            }
        }

        private suspend fun notifyIfRequested(owner: UserId) {
            if (!inputData.getBoolean(SyncWork.NOTIFY, false)) return

            val conversationId = inputData.getString(SyncWork.CONVERSATION)
            val messageId = inputData.getString(SyncWork.MESSAGE)

            if (conversationId != null && messageId != null) {
                notification.showIfEligible(
                    owner,
                    ConversationId(conversationId),
                    MessageId(messageId),
                )
            }
        }
    }
