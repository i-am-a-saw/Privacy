package com.iamasaw.privacy.sync.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.EncryptedInboxPush
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.SyncSession
import com.iamasaw.privacy.sync.push.InboxNotification
import com.iamasaw.privacy.sync.push.PushEnvelope
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Saves inbox messages from encrypted pushes or catch-up and posts eligible notifications. */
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
        /** Processes inbox work while its owner matches the signed-in account. */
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
                    val target = notificationTarget()
                    val accepted = target != null && acceptPushLocally(owner, target.first, target.second)
                    if (accepted || messages.syncInbox() is AppResult.Success) {
                        if (target != null) {
                            notification.showIfEligible(owner, target.first, target.second)
                        }
                        Result.success()
                    } else {
                        Result.retry()
                    }
                }
            }
        }

        /** Saves the push using cached keys and reports whether catch-up can be skipped. */
        private suspend fun acceptPushLocally(
            owner: UserId,
            conversationId: ConversationId,
            messageId: MessageId,
        ): Boolean {
            val payload =
                PushEnvelope.parse(
                    encoded = inputData.getString(SyncWork.ENVELOPE),
                    createdAt = inputData.getString(SyncWork.CREATED_AT),
                )
            val envelope = payload?.decode()
            if (payload == null || envelope == null) return false
            val result =
                messages.acceptEncryptedPush(
                    owner,
                    EncryptedInboxPush(
                        conversationId = conversationId,
                        messageId = messageId,
                        createdAt = payload.createdAt,
                        envelope = envelope,
                    ),
                )
            return result is AppResult.Success && result.value
        }

        /** Reads the chat and message IDs for a push that requested a notification. */
        private fun notificationTarget(): Pair<ConversationId, MessageId>? {
            val conversationId = inputData.getString(SyncWork.CONVERSATION)
            val messageId = inputData.getString(SyncWork.MESSAGE)

            return if (inputData.getBoolean(SyncWork.NOTIFY, false) && conversationId != null && messageId != null) {
                ConversationId(conversationId) to MessageId(messageId)
            } else {
                null
            }
        }
    }
