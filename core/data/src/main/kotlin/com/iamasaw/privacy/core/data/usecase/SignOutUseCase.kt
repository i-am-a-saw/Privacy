package com.iamasaw.privacy.core.data.usecase

import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.data.repository.LocalDataRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Tracks startup recovery and progress of local account cleanup and sign-out. */
enum class SignOutState {
    /** Startup is checking whether an interrupted sign-out needs to resume. */
    CHECKING,

    /** No sign-out or recovery is in progress. */
    IDLE,

    /** Account cleanup and sign-out are running. */
    RUNNING,

    /** A cleanup or sign-out step failed and needs another attempt. */
    FAILED,
}

/** Clears device account data and signs out. Uses a persisted marker to resume interrupted cleanup at startup. */
@Singleton
class SignOutUseCase
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val localData: LocalDataRepository,
    ) {
        private val mutableState = MutableStateFlow(SignOutState.CHECKING)

        /** Exposes the current cleanup and sign-out state to observers. */
        val state = mutableState.asStateFlow()

        private val mutex = Mutex()

        /** Checks for an interrupted sign-out during startup and resumes it when the pending marker is set. */
        suspend fun restoreIfNeeded(): AppResult<Unit> =
            withContext(NonCancellable) {
                mutex.withLock {
                    if (state.value != SignOutState.CHECKING) {
                        AppResult.Success(Unit)
                    } else {
                        when (val pending = localData.isSignOutPending()) {
                            is AppResult.Failure -> {
                                failure()
                            }

                            is AppResult.Success -> {
                                if (pending.value) {
                                    performSignOut()
                                } else {
                                    mutableState.value = SignOutState.IDLE
                                    AppResult.Success(Unit)
                                }
                            }
                        }
                    }
                }
            }

        /** Runs sign-out without cancellation and waits for any existing cleanup to release the lock. */
        suspend operator fun invoke(): AppResult<Unit> =
            withContext(NonCancellable) {
                mutex.withLock {
                    performSignOut()
                }
            }

        /** Marks sign-out pending, clears local data, signs out, and removes the marker after every step succeeds. */
        private suspend fun performSignOut(): AppResult<Unit> {
            mutableState.value = SignOutState.RUNNING

            val steps =
                listOf<suspend () -> AppResult<Unit>>(
                    localData::beginSignOut,
                    localData::clearUserData,
                    authRepository::signOut,
                    localData::completeSignOut,
                )

            for (step in steps) {
                if (step() is AppResult.Failure) {
                    return failure()
                }
            }

            mutableState.value = SignOutState.IDLE
            return AppResult.Success(Unit)
        }

        /** Marks cleanup as failed and returns the app's local-data cleanup error. */
        private fun failure(): AppResult<Unit> {
            mutableState.value = SignOutState.FAILED
            return AppResult.Failure(AppError.LocalDataCleanupFailed)
        }
    }
