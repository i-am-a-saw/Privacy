package com.iamasaw.privacy.sync.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.ReceiptRepository
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.SyncSession
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SendReceiptWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val receipts: ReceiptRepository,
        private val session: SyncSession,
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
                    when (receipts.flush(owner)) {
                        is AppResult.Success -> Result.success()
                        is AppResult.Failure -> Result.retry()
                    }
                }
            }
        }
    }
