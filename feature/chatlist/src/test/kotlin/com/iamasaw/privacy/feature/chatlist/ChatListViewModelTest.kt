package com.iamasaw.privacy.feature.chatlist

import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.ContactRepository
import com.iamasaw.privacy.core.data.repository.ConversationRepository
import com.iamasaw.privacy.core.domain.ObserveConversationsUseCase
import com.iamasaw.privacy.core.domain.StartDirectChatUseCase
import com.iamasaw.privacy.core.model.Conversation
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.testing.data.testConversation
import com.iamasaw.privacy.core.testing.data.testUser
import com.iamasaw.privacy.core.testing.rule.MainDispatcherRule
import com.iamasaw.privacy.core.testing.time.TestClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val bob = testUser(id = "bob", username = "bob", displayName = "Bob")

    @Test
    fun conversationObservationUpdatesTheListInRepositoryOrder() =
        runTest {
            val repository = FakeConversations()
            val viewModel = createViewModel(repository)
            runCurrent()
            assertFalse(viewModel.uiState.value.loading)
            assertTrue(
                viewModel.uiState.value.conversations
                    .isEmpty(),
            )

            val rows = listOf(testConversation(id = "second"), testConversation(id = "first"))
            repository.rows.value = rows
            runCurrent()
            assertEquals(rows, viewModel.uiState.value.conversations)
        }

    @Test
    fun failedObservationCanRetry() =
        runTest {
            val repository = FakeConversations().apply { failObservation = true }
            val viewModel = createViewModel(repository)
            runCurrent()
            assertTrue(viewModel.uiState.value.failed)

            repository.failObservation = false
            viewModel.retry()
            runCurrent()
            assertFalse(viewModel.uiState.value.failed)
            assertFalse(viewModel.uiState.value.loading)
        }

    @Test
    fun openingPickerLoadsSavedContacts() =
        runTest {
            val viewModel = createViewModel()
            viewModel.openPicker()
            runCurrent()
            assertEquals(
                listOf(bob),
                viewModel.uiState.value.picker
                    ?.contacts,
            )
            assertEquals(
                false,
                viewModel.uiState.value.picker
                    ?.loading,
            )
        }

    @Test
    fun successfulStartClosesPickerAndExposesOneNavigationRequest() =
        runTest {
            val repository = FakeConversations()
            val viewModel = createViewModel(repository)
            viewModel.openPicker()
            runCurrent()
            viewModel.startChat(bob.id)
            runCurrent()

            assertEquals(listOf(bob.id), repository.startCalls)
            assertNull(viewModel.uiState.value.picker)
            assertEquals(ConversationId("created"), viewModel.uiState.value.pendingConversationId)
            viewModel.acknowledgeOpen()
            assertNull(viewModel.uiState.value.pendingConversationId)
        }

    @Test
    fun failedStartKeepsPickerOpenAndAllowsRetry() =
        runTest {
            val repository = FakeConversations().apply { result = AppResult.Failure(AppError.NoNetwork) }
            val viewModel = createViewModel(repository)
            viewModel.openPicker()
            runCurrent()
            viewModel.startChat(bob.id)
            runCurrent()
            assertEquals(
                AppError.NoNetwork,
                viewModel.uiState.value.picker
                    ?.error,
            )
            assertNull(
                viewModel.uiState.value.picker
                    ?.startingUserId,
            )
            assertNull(viewModel.uiState.value.pendingConversationId)

            repository.result = AppResult.Success(ConversationId("created"))
            viewModel.startChat(bob.id)
            runCurrent()
            assertEquals(2, repository.startCalls.size)
            assertEquals(ConversationId("created"), viewModel.uiState.value.pendingConversationId)
        }

    @Test
    fun busyPickerIgnoresRepeatedSelectionAndDismissCancelsOpening() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val repository = FakeConversations().apply { startGate = gate }
            val viewModel = createViewModel(repository)
            viewModel.openPicker()
            runCurrent()
            viewModel.startChat(bob.id)
            viewModel.startChat(bob.id)
            runCurrent()
            assertEquals(listOf(bob.id), repository.startCalls)

            viewModel.closePicker()
            gate.complete(Unit)
            runCurrent()
            assertNull(viewModel.uiState.value.picker)
            assertNull(viewModel.uiState.value.pendingConversationId)
        }

    private fun createViewModel(repository: FakeConversations = FakeConversations()) =
        ChatListViewModel(
            ObserveConversationsUseCase(repository),
            StartDirectChatUseCase(repository),
            FakeContacts(listOf(bob)),
            TestClock(),
        )
}

private class FakeConversations : ConversationRepository {
    val rows = MutableStateFlow<List<Conversation>>(emptyList())
    val startCalls = mutableListOf<UserId>()
    var failObservation = false
    var result: AppResult<ConversationId> = AppResult.Success(ConversationId("created"))
    var startGate: CompletableDeferred<Unit>? = null

    override fun observeAll(): Flow<List<Conversation>> =
        flow {
            check(!failObservation) { "Database read failed" }
            emitAll(rows)
        }

    override suspend fun startDirectChat(otherUserId: UserId): AppResult<ConversationId> {
        startCalls += otherUserId
        startGate?.await()
        return result
    }
}

private class FakeContacts(
    private val users: List<User>,
) : ContactRepository {
    override fun observeAll(): Flow<List<User>> = flowOf(users)

    override suspend fun saveContact(user: User): AppResult<Unit> = error("Not used")
}
