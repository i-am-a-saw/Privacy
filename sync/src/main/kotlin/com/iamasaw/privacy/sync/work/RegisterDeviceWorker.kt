package com.iamasaw.privacy.sync.work

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.messaging.FirebaseMessaging
import com.iamasaw.privacy.core.network.device.SupabaseDeviceRemoteDataSource
import com.iamasaw.privacy.sync.SyncSession
import com.iamasaw.privacy.sync.push.PushDeviceState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

@HiltWorker
class RegisterDeviceWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val session: SyncSession,
        private val remote: SupabaseDeviceRemoteDataSource,
        private val deviceState: PushDeviceState,
    ) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result {
            val owner = session.currentOwner() ?: return Result.success()

            return try {
                val token = FirebaseMessaging.getInstance().token.await()

                if (session.isCurrent(owner)) {
                    remote.register(token)

                    if (session.isCurrent(owner)) {
                        deviceState.rememberRegistration(owner)
                    }
                }

                Result.success()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (runAttemptCount < MAX_ATTEMPTS - 1) {
                    Result.retry()
                } else {
                    Log.w(TAG, "Device registration exhausted its retry attempts")
                    Result.success()
                }
            }
        }

        private companion object {
            const val TAG = "RegisterDeviceWorker"
            const val MAX_ATTEMPTS = 4
        }
    }
