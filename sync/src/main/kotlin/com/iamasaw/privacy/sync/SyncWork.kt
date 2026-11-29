package com.iamasaw.privacy.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.workDataOf
import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId
import java.util.concurrent.TimeUnit

object SyncWork {
    const val OWNER = "owner"
    const val CONVERSATION = "conversation"

    private const val BACKOFF_SECONDS = 10L

    fun tag(owner: UserId): String =
        "sync:${owner.value}"

    fun outboxName(
        owner: UserId,
        conversation: ConversationId,
    ): String =
        "outbox:${owner.value}:${conversation.value}"

    fun inboxName(owner: UserId): String =
        "inbox:${owner.value}"

    fun outbox(
        owner: UserId,
        conversation: ConversationId,
    ): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SendOutboxWorker>()
            .setInputData(
                workDataOf(
                    OWNER to owner.value,
                    CONVERSATION to conversation.value,
                ),
            )
            .setConstraints(connected())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(tag(owner))
            .build()

    fun inbox(owner: UserId): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<InboxSyncWorker>()
            .setInputData(
                workDataOf(OWNER to owner.value),
            )
            .setConstraints(connected())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(tag(owner))
            .build()

    private fun connected(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}
