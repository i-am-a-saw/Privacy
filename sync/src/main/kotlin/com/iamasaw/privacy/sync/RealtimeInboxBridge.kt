package com.iamasaw.privacy.sync

import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.realtime.InboxEvent
import com.iamasaw.privacy.core.network.realtime.RealtimeConnection
import com.iamasaw.privacy.sync.work.WorkSyncScheduler
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

class RealtimeInboxBridge
    @Inject
    constructor(
        private val connection: RealtimeConnection,
        private val messages: MessageRepository,
        private val scheduler: WorkSyncScheduler,
        private val pending: PendingMessages,
    ) {
        suspend fun run(owner: UserId) {
            ProcessLifecycleOwner
                .get()
                .lifecycle
                .repeatOnLifecycle(Lifecycle.State.STARTED) {
                    connection
                        .events()
                        .onEach { event ->
                            if (event == InboxEvent.Connected) {
                                scheduler.inbox(owner)

                                pending.conversations(owner).forEach {
                                    scheduler.schedule(owner, it)
                                }
                            }
                        }.conflate()
                        .catch {
                            Log.e("InboxBridge", "Inbox connection stopped", it)
                        }.collect {
                            if (messages.syncInbox() is AppResult.Failure) {
                                scheduler.inbox(owner)
                            }
                        }
                }
        }
    }
