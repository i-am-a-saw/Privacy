package com.iamasaw.privacy.sync

import android.util.Log
import androidx.work.await
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.data.repository.ReceiptRepository
import com.iamasaw.privacy.core.data.usecase.SignOutState
import com.iamasaw.privacy.core.data.usecase.SignOutUseCase
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.work.WorkSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

@Singleton
class SyncCoordinator
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val signOut: SignOutUseCase,
        private val scheduler: WorkSyncScheduler,
        private val pending: PendingMessages,
        private val bridge: RealtimeInboxBridge,
        private val receipts: ReceiptRepository,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        private var started = false

        fun start() {
            if (started) return
            started = true

            scope.launch {
                signOut.restoreIfNeeded()
                var previousOwner: UserId? = null

                combine(auth.sessionState, signOut.state) { session, cleanup ->
                    when (cleanup) {
                        SignOutState.CHECKING -> SessionState.Loading
                        SignOutState.IDLE -> session
                        SignOutState.RUNNING, SignOutState.FAILED -> SessionState.SignedOut
                    }
                }.distinctUntilChanged().collectLatest { session ->
                    when (session) {
                        SessionState.Loading -> {
                            Unit
                        }

                        SessionState.SignedOut -> {
                            previousOwner?.let { cancelAccountWork(it) }
                            previousOwner = null
                        }

                        is SessionState.SignedIn -> {
                            if (previousOwner != session.userId) {
                                previousOwner?.let { cancelAccountWork(it) }
                            }
                            previousOwner = session.userId
                            runAccount(session.userId)
                        }
                    }
                }
            }
        }

        private suspend fun runAccount(owner: UserId) {
            flowOf(Unit)
                .onEach {
                    scheduler.registerDevice().await()

                    scheduler.inbox(owner)

                    pending.conversations(owner).forEach {
                        scheduler.schedule(owner, it)
                    }

                    coroutineScope {
                        launch {
                            receipts.observeHasPending(owner).filter { it }.collect {
                                scheduler.receipts(owner)
                            }
                        }
                        bridge.run(owner)
                    }
                }.retryWhen { cause, _ ->
                    if (cause is CancellationException) {
                        return@retryWhen false
                    }

                    Log.e(
                        "SyncCoordinator",
                        "Synchronization startup failed",
                        cause,
                    )
                    delay(RECOVERY_RETRY_MILLIS)
                    true
                }.collect {}
        }

        private suspend fun cancelAccountWork(owner: UserId) {
            withContext(NonCancellable) {
                withTimeoutOrNull(CLEANUP_TIMEOUT_MILLIS) {
                    scheduler.cancel(owner)
                }
            }
        }

        private companion object {
            const val RECOVERY_RETRY_MILLIS = 30_000L
            const val CLEANUP_TIMEOUT_MILLIS = 5_000L
        }
    }
