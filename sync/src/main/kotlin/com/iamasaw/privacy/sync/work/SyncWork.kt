package com.iamasaw.privacy.sync.work

import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.workDataOf
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.push.PushEnvelope
import java.util.concurrent.TimeUnit

object SyncWork {
    const val OWNER = "owner"
    const val CONVERSATION = "conversation"
    const val REGISTER_DEVICE_NAME = "register-device"
    const val NOTIFY = "notify"
    const val MESSAGE = "message"
    const val ENVELOPE = "envelope"
    const val CREATED_AT = "created_at"

    private const val BACKOFF_SECONDS = 10L

    fun tag(owner: UserId): String = "sync:${owner.value}"

    fun outboxName(
        owner: UserId,
        conversation: ConversationId,
    ): String = "outbox:${owner.value}:${conversation.value}"

    fun inboxName(owner: UserId): String = "inbox:${owner.value}"

    fun pushInboxName(
        owner: UserId,
        messageId: MessageId,
    ): String = "push:${owner.value}:${messageId.value}"

    fun receiptsName(owner: UserId): String = "receipts:${owner.value}"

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
            ).setConstraints(connected())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            ).addTag(tag(owner))
            .build()

    fun inbox(owner: UserId): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<InboxSyncWorker>()
            .setInputData(
                workDataOf(OWNER to owner.value),
            ).setConstraints(connected())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            ).addTag(tag(owner))
            .build()

    fun registerDevice(): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<RegisterDeviceWorker>()
            .setConstraints(connected())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            ).build()

    fun pushInbox(
        owner: UserId,
        conversationId: ConversationId,
        messageId: MessageId,
        expedited: Boolean,
        envelope: PushEnvelope? = null,
    ): OneTimeWorkRequest {
        val request =
            OneTimeWorkRequestBuilder<InboxSyncWorker>()
                .setInputData(
                    workDataOf(
                        OWNER to owner.value,
                        CONVERSATION to conversationId.value,
                        MESSAGE to messageId.value,
                        NOTIFY to true,
                        ENVELOPE to envelope?.encoded,
                        CREATED_AT to envelope?.createdAt,
                    ),
                ).setConstraints(connected())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_SECONDS,
                    TimeUnit.SECONDS,
                ).addTag(tag(owner))

        if (expedited && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        return request.build()
    }

    fun receipts(owner: UserId): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SendReceiptWorker>()
            .setInputData(workDataOf(OWNER to owner.value))
            .setConstraints(connected())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            ).addTag(tag(owner))
            .build()

    private fun connected(): Constraints =
        Constraints
            .Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}
