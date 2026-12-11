package com.iamasaw.privacy.sync

import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.data.repository.ReceiptRepository
import com.iamasaw.privacy.core.data.repository.ReceiptUpdate
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.realtime.InboxEvent
import com.iamasaw.privacy.core.network.realtime.RealtimeConnection
import com.iamasaw.privacy.sync.work.WorkSyncScheduler
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

class RealtimeInboxBridge
    @Inject
    constructor(
        private val connection: RealtimeConnection,
        private val messages: MessageRepository,
        private val scheduler: WorkSyncScheduler,
        private val pending: PendingMessages,
        private val receipts: ReceiptRepository,
    ) {
        suspend fun run(owner: UserId) {
            ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                collectInbox(owner)
            }
        }

        private suspend fun collectInbox(owner: UserId) {
            coroutineScope {
                val messageSignals = Channel<Unit>(Channel.CONFLATED)
                val messageSync =
                    launch {
                        for (signal in messageSignals) {
                            syncMessages(owner)
                        }
                    }
                try {
                    connection
                        .events()
                        .catch { Log.e(TAG, "Inbox connection stopped", it) }
                        .collect { event ->
                            when (event) {
                                InboxEvent.Connected -> restoreInbox(owner)
                                is InboxEvent.MessageCreated -> messageSignals.trySend(Unit)
                                is InboxEvent.ReceiptUpdated -> applyReceipt(owner, event)
                            }
                        }
                } finally {
                    messageSync.cancel()
                    messageSignals.cancel()
                }
            }
        }

        private suspend fun restoreInbox(owner: UserId) {
            pending.conversations(owner).forEach { scheduler.schedule(owner, it) }
            syncMessages(owner)

            if (receipts.refreshOutgoing(owner) is AppResult.Failure) {
                Log.w(TAG, "Could not catch up on receipts")
            }
        }

        private suspend fun syncMessages(owner: UserId): Boolean =
            when (messages.syncInbox()) {
                is AppResult.Success -> {
                    true
                }

                is AppResult.Failure -> {
                    scheduler.inbox(owner)
                    false
                }
            }

        private suspend fun applyReceipt(
            owner: UserId,
            event: InboxEvent.ReceiptUpdated,
        ) {
            val update =
                ReceiptUpdate(
                    messageId = MessageId(event.messageId),
                    recipientId = UserId(event.recipientId),
                    isRead = event.isRead,
                    conversationId = ConversationId(event.conversationId),
                )
            when (val result = receipts.applyUpdate(owner, update)) {
                is AppResult.Failure -> {
                    Log.w(TAG, "Could not apply receipt")
                }

                is AppResult.Success -> {
                    if (!result.value && syncMessages(owner)) {
                        receipts.applyUpdate(owner, update)
                    }
                }
            }
        }

        private companion object {
            const val TAG = "InboxBridge"
        }
    }
