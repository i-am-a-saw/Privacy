package com.iamasaw.privacy.sync

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.SendPendingResult
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.sync.work.InboxSyncWorker
import com.iamasaw.privacy.sync.work.SendOutboxWorker
import com.iamasaw.privacy.sync.work.SyncWork
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkerTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun outboxDrainsInOrder() =
        runBlocking {
            val fixtures = WorkerFixtures()

            assertEquals(
                ListenableWorker.Result.success(),
                outbox(fixtures).doWork(),
            )
            assertEquals(
                listOf(MessageId("first"), MessageId("second")),
                fixtures.attempts,
            )
            assertEquals(emptyList<MessageId>(), fixtures.queue)
        }

    @Test
    fun transientFailureStopsBeforeTheNextMessage() =
        runBlocking {
            val fixtures = WorkerFixtures()
            fixtures.outcomes[MessageId("first")] =
                SendPendingResult.Retry(AppError.NoNetwork)

            assertEquals(
                ListenableWorker.Result.retry(),
                outbox(fixtures).doWork(),
            )
            assertEquals(listOf(MessageId("first")), fixtures.attempts)
            assertEquals(2, fixtures.queue.size)
        }

    @Test
    fun permanentFailureAllowsTheNextMessage() =
        runBlocking {
            val fixtures = WorkerFixtures()
            fixtures.outcomes[MessageId("first")] =
                SendPendingResult.Failed(AppError.Unknown())

            assertEquals(
                ListenableWorker.Result.success(),
                outbox(fixtures).doWork(),
            )
            assertEquals(
                listOf(MessageId("first"), MessageId("second")),
                fixtures.attempts,
            )
        }

    @Test
    fun workForAnotherAccountDoesNotSend() =
        runBlocking {
            val fixtures = WorkerFixtures()

            assertEquals(
                ListenableWorker.Result.success(),
                outbox(fixtures, "bob").doWork(),
            )
            assertEquals(emptyList<MessageId>(), fixtures.attempts)
            assertEquals(2, fixtures.queue.size)
        }

    @Test
    fun normalInboxSyncCompletesWithoutNotifying() =
        runBlocking {
            val fixtures = WorkerFixtures()

            assertEquals(
                ListenableWorker.Result.success(),
                inbox(fixtures).doWork(),
            )
            assertEquals(1, fixtures.syncCalls)
            assertTrue(fixtures.notificationCalls.isEmpty())
        }

    @Test
    fun pushInboxPassesTargetAfterSuccessfulSync() =
        runBlocking {
            val fixtures = WorkerFixtures()
            val allowSyncToFinish = CompletableDeferred<Unit>()
            fixtures.beforeSyncReturns = { allowSyncToFinish.await() }
            val worker = inbox(fixtures, pushInput())
            val result = async(start = CoroutineStart.UNDISPATCHED) { worker.doWork() }

            assertEquals(1, fixtures.syncCalls)
            assertTrue(fixtures.notificationCalls.isEmpty())
            allowSyncToFinish.complete(Unit)

            assertEquals(
                ListenableWorker.Result.success(),
                result.await(),
            )
            assertEquals(1, fixtures.syncCalls)
            assertEquals(
                listOf(
                    WorkerFixtures.NotificationCall(
                        owner = UserId("alice"),
                        conversationId = ConversationId("chat"),
                        messageId = MessageId("incoming"),
                    ),
                ),
                fixtures.notificationCalls,
            )
        }

    @Test
    fun failedPushInboxRetriesWithoutNotifying() =
        runBlocking {
            val fixtures = WorkerFixtures()
            fixtures.syncResult = AppResult.Failure(AppError.NoNetwork)

            assertEquals(
                ListenableWorker.Result.retry(),
                inbox(fixtures, pushInput()).doWork(),
            )
            assertEquals(1, fixtures.syncCalls)
            assertTrue(fixtures.notificationCalls.isEmpty())
        }

    @Test
    fun pushInboxForAnotherAccountSkipsSyncAndNotification() =
        runBlocking {
            val fixtures = WorkerFixtures()

            assertEquals(
                ListenableWorker.Result.success(),
                inbox(fixtures, pushInput(owner = "bob")).doWork(),
            )
            assertEquals(0, fixtures.syncCalls)
            assertTrue(fixtures.notificationCalls.isEmpty())
        }

    private fun outbox(
        fixtures: WorkerFixtures,
        owner: String = "alice",
    ): SendOutboxWorker =
        TestListenableWorkerBuilder<SendOutboxWorker>(context)
            .setInputData(
                workDataOf(
                    SyncWork.OWNER to owner,
                    SyncWork.CONVERSATION to "chat",
                ),
            ).setWorkerFactory(factory(fixtures))
            .build()

    private fun inbox(
        fixtures: WorkerFixtures,
        data: Data = workDataOf(SyncWork.OWNER to "alice"),
    ): InboxSyncWorker =
        TestListenableWorkerBuilder<InboxSyncWorker>(context)
            .setInputData(data)
            .setWorkerFactory(factory(fixtures))
            .build()

    private fun pushInput(owner: String = "alice"): Data =
        workDataOf(
            SyncWork.OWNER to owner,
            SyncWork.CONVERSATION to "chat",
            SyncWork.MESSAGE to "incoming",
            SyncWork.NOTIFY to true,
        )

    private fun factory(fixtures: WorkerFixtures): WorkerFactory =
        object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker? =
                when (workerClassName) {
                    SendOutboxWorker::class.java.name -> {
                        SendOutboxWorker(
                            appContext,
                            workerParameters,
                            fixtures.messages,
                            fixtures.pending,
                            fixtures.session,
                        )
                    }

                    InboxSyncWorker::class.java.name -> {
                        InboxSyncWorker(
                            appContext,
                            workerParameters,
                            fixtures.messages,
                            fixtures.session,
                            fixtures.notification,
                        )
                    }

                    else -> {
                        null
                    }
                }
        }
}
