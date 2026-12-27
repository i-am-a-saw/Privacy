package com.iamasaw.privacy.feature.chat

import androidx.lifecycle.SavedStateHandle
import androidx.paging.PagingData
import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.data.repository.ChatPresenceRepository
import com.iamasaw.privacy.core.data.repository.ConversationRepository
import com.iamasaw.privacy.core.data.repository.EncryptedInboxPush
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.data.repository.PeerKeyResult
import com.iamasaw.privacy.core.data.repository.ReceiptRepository
import com.iamasaw.privacy.core.data.repository.ReceiptUpdate
import com.iamasaw.privacy.core.data.repository.SendPendingResult
import com.iamasaw.privacy.core.domain.SendMessageUseCase
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.navigation.AppNavKey.ChatKey
import com.iamasaw.privacy.core.notifications.ActiveConversationTracker
import com.iamasaw.privacy.core.testing.data.testConversation
import com.iamasaw.privacy.core.testing.rule.MainDispatcherRule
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun assistedKeyScopesMessagesAndMetadata() =
        runTest {
            val f = Fixture()
            runCurrent()
            assertEquals(listOf(ConversationId("chat")), f.messages.observed)
            assertEquals(
                ConversationId("chat"),
                f.vm.uiState.value.conversation
                    ?.id,
            )
            assertEquals(UserId("alice"), f.vm.uiState.value.ownerId)
            assertFalse(f.vm.uiState.value.loading)
        }

    /** Verifies that opening the chat checks the peer key once even as the draft changes. */
    @Test
    fun chatOpenRefreshesThePeerKeyOnce() =
        runTest {
            val f = Fixture()
            runCurrent()

            f.vm.onAction(ChatAction.DraftChanged("Hello"))
            runCurrent()

            assertEquals(listOf(UserId("alice") to UserId("user-bob")), f.keys.lookups)
        }

    @Test
    fun changedPeerKeysBlockSendAndRetryWhilePreservingTheDraft() =
        runTest {
            val f = Fixture(handle = SavedStateHandle(mapOf("draft" to "Hello")))
            runCurrent()

            f.keys.changed.value = true
            runCurrent()
            assertFalse(f.vm.uiState.value.canSendWithPeerKeys)

            f.vm.onAction(ChatAction.Send)
            f.vm.onAction(ChatAction.RetryMessage(MessageId("failed")))
            runCurrent()

            assertTrue(f.messages.enqueued.isEmpty())
            assertTrue(f.messages.retried.isEmpty())
            assertEquals("Hello", f.vm.uiState.value.draft)
            assertEquals("Hello", f.handle.get<String>("draft"))
        }

    @Test
    fun acceptingPeerKeysRestoresSendingAfterThePinUpdates() =
        runTest {
            val f = Fixture(handle = SavedStateHandle(mapOf("draft" to "Hello")))
            f.keys.changed.value = true
            runCurrent()

            f.vm.onAction(ChatAction.AcceptPeerKeyChange)
            runCurrent()
            assertEquals(listOf(UserId("alice") to UserId("user-bob")), f.keys.acknowledgements)
            assertFalse(f.vm.uiState.value.canSendWithPeerKeys)

            f.keys.changed.value = false
            runCurrent()
            assertTrue(f.vm.uiState.value.canSendWithPeerKeys)
            f.vm.onAction(ChatAction.Send)
            runCurrent()
            assertEquals(listOf(ConversationId("chat") to "Hello"), f.messages.enqueued)
        }

    @Test
    fun failureToAcceptPeerKeysKeepsSendingBlocked() =
        runTest {
            val f = Fixture()
            f.keys.changed.value = true
            f.keys.acknowledgeResult = AppResult.Success(false)
            runCurrent()

            f.vm.onAction(ChatAction.AcceptPeerKeyChange)
            runCurrent()

            val state = f.vm.uiState.value
            assertTrue(state.acceptPeerKeysFailed)
            assertFalse(state.acceptingPeerKeys)
            assertFalse(state.canSendWithPeerKeys)
        }

    @Test
    fun blankDraftDoesNotEnqueue() =
        runTest {
            val f = Fixture()
            runCurrent()
            f.vm.onAction(ChatAction.DraftChanged("   "))
            f.vm.onAction(ChatAction.Send)
            runCurrent()
            assertTrue(f.messages.enqueued.isEmpty())
            assertFalse(f.vm.uiState.value.saving)
        }

    @Test
    fun restoredDraftIsClearedOnlyAfterSuccessfulEnqueue() =
        runTest {
            val f = Fixture(handle = SavedStateHandle(mapOf("draft" to "Hello")))
            runCurrent()
            f.vm.onAction(ChatAction.Send)
            runCurrent()
            assertEquals(listOf(ConversationId("chat") to "Hello"), f.messages.enqueued)
            assertEquals("", f.vm.uiState.value.draft)
            assertEquals("", f.handle.get<String>("draft"))
        }

    @Test
    fun failedEnqueuePreservesDraft() =
        runTest {
            val f = Fixture()
            f.messages.enqueueResult = AppResult.Failure(AppError.Unknown())
            runCurrent()
            f.vm.onAction(ChatAction.DraftChanged("Hello"))
            f.vm.onAction(ChatAction.Send)
            runCurrent()
            assertEquals("Hello", f.vm.uiState.value.draft)
            assertEquals("Hello", f.handle.get<String>("draft"))
            assertEquals(ChatError.SEND, f.vm.uiState.value.error)
            assertFalse(f.vm.uiState.value.saving)
        }

    @Test
    fun repeatedSendIsIgnoredAndNewerDraftIsPreserved() =
        runTest {
            val f = Fixture()
            val gate = CompletableDeferred<Unit>()
            f.messages.enqueueGate = gate
            runCurrent()
            f.vm.onAction(ChatAction.DraftChanged("first"))
            f.vm.onAction(ChatAction.Send)
            f.vm.onAction(ChatAction.Send)
            runCurrent()
            assertEquals(1, f.messages.enqueued.size)
            f.vm.onAction(ChatAction.DraftChanged("next"))
            gate.complete(Unit)
            runCurrent()
            assertEquals("next", f.vm.uiState.value.draft)
            assertFalse(f.vm.uiState.value.saving)
        }

    @Test
    fun retryUsesOriginalIdAndAllowsAnotherAttemptAfterFailure() =
        runTest {
            val f = Fixture()
            val id = MessageId("original")
            val gate = CompletableDeferred<Unit>()
            f.messages.retryGate = gate
            f.messages.retryResult = AppResult.Failure(AppError.Unknown())
            runCurrent()
            f.vm.onAction(ChatAction.RetryMessage(id))
            f.vm.onAction(ChatAction.RetryMessage(id))
            runCurrent()
            assertEquals(listOf(ConversationId("chat") to id), f.messages.retried)
            gate.complete(Unit)
            runCurrent()
            assertTrue(
                f.vm.uiState.value.retrying
                    .isEmpty(),
            )
            assertEquals(ChatError.RETRY, f.vm.uiState.value.error)

            f.messages.retryResult = AppResult.Success(Unit)
            f.vm.onAction(ChatAction.RetryMessage(id))
            runCurrent()
            assertEquals(2, f.messages.retried.size)
            assertTrue(f.messages.enqueued.isEmpty())
            assertTrue(
                f.vm.uiState.value.retrying
                    .isEmpty(),
            )
        }

    @Test
    fun readResetUsesCurrentConversationAndCanRetry() =
        runTest {
            val f = Fixture()
            f.messages.readResult = AppResult.Failure(AppError.Unknown())
            runCurrent()
            f.vm.onAction(ChatAction.MarkRead)
            runCurrent()
            assertEquals(ChatError.READ, f.vm.uiState.value.error)
            f.messages.readResult = AppResult.Success(Unit)
            f.vm.onAction(ChatAction.MarkRead)
            runCurrent()
            assertEquals(listOf(ConversationId("chat"), ConversationId("chat")), f.messages.read)
            assertEquals(null, f.vm.uiState.value.error)
        }

    @Test
    fun metadataObservationCanRetry() =
        runTest {
            val conversations = FakeConversations().apply { fail = true }
            val f = Fixture(conversations = conversations)
            runCurrent()
            assertEquals(ChatError.LOAD, f.vm.uiState.value.error)
            conversations.fail = false
            f.vm.onAction(ChatAction.RetryLoading)
            runCurrent()
            assertEquals(
                ConversationId("chat"),
                f.vm.uiState.value.conversation
                    ?.id,
            )
            assertEquals(null, f.vm.uiState.value.error)
        }
}

private class Fixture(
    val messages: FakeMessages = FakeMessages(),
    conversations: FakeConversations = FakeConversations(),
    val handle: SavedStateHandle = SavedStateHandle(),
) {
    val keys = FakeChatKeyRepository()

    val vm =
        ChatViewModel(
            repository = messages,
            receipts = FakeReceiptRepository,
            presence = FakeChatPresenceRepository,
            conversations = conversations,
            auth = FakeAuth(),
            sendMessage = SendMessageUseCase(messages),
            savedStateHandle = handle,
            activeConversationTracker = ActiveConversationTracker(),
            keyRepository = keys,
            key = ChatKey("chat"),
        )
}

/** Supplies an inactive peer for chat ViewModel tests. */
private object FakeChatPresenceRepository : ChatPresenceRepository {
    /** Emits empty peer activity once and completes. */
    override fun observePeer(
        conversationId: ConversationId,
        owner: UserId,
        peer: UserId,
        typingEdits: Flow<Unit>,
    ): Flow<PeerChatActivity> = flowOf(PeerChatActivity())
}

/** Records peer lookups for the chat ViewModel tests. */
private class FakeChatKeyRepository : KeyRepository {
    val lookups = mutableListOf<Pair<UserId, UserId>>()
    val changed = MutableStateFlow(false)
    val acknowledgements = mutableListOf<Pair<UserId, UserId>>()
    var acknowledgeResult: AppResult<Boolean> = AppResult.Success(true)

    override fun observePeerKeyChanged(
        ownerId: UserId,
        peerId: UserId,
    ): Flow<Boolean> = changed

    override suspend fun acknowledgePeerKeyChange(
        ownerId: UserId,
        peerId: UserId,
    ): AppResult<Boolean> {
        acknowledgements.add(ownerId to peerId)
        return acknowledgeResult
    }

    /** Returns successful publication for the test account. */
    override suspend fun ensurePublished(userId: UserId): AppResult<Unit> = AppResult.Success(Unit)

    /** Records [ownerId] and [peerId] and returns an empty lookup. */
    override suspend fun refreshPeerKey(
        ownerId: UserId,
        peerId: UserId,
    ): AppResult<PeerKeyResult> {
        lookups.add(ownerId to peerId)
        return AppResult.Success(PeerKeyResult.Missing)
    }
}

private object FakeReceiptRepository : ReceiptRepository {
    override fun observeHasPending(owner: UserId): Flow<Boolean> = flowOf(false)

    override suspend fun flush(owner: UserId): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun queueRead(
        owner: UserId,
        conversationId: ConversationId,
        messageIds: Set<MessageId>,
    ): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun applyUpdate(
        owner: UserId,
        update: ReceiptUpdate,
    ): AppResult<Boolean> = AppResult.Success(true)

    override suspend fun refreshOutgoing(owner: UserId): AppResult<Unit> = AppResult.Success(Unit)
}

private class FakeMessages : MessageRepository {
    /** Declines push delivery, which is outside the chat ViewModel's responsibility. */
    override suspend fun acceptEncryptedPush(
        owner: UserId,
        push: EncryptedInboxPush,
    ): AppResult<Boolean> = AppResult.Success(false)

    val observed = mutableListOf<ConversationId>()
    val enqueued = mutableListOf<Pair<ConversationId, String>>()
    val retried = mutableListOf<Pair<ConversationId, MessageId>>()
    val read = mutableListOf<ConversationId>()
    var enqueueResult: AppResult<MessageId> = AppResult.Success(MessageId("new"))
    var retryResult: AppResult<Unit> = AppResult.Success(Unit)
    var readResult: AppResult<Unit> = AppResult.Success(Unit)
    var enqueueGate: CompletableDeferred<Unit>? = null
    var retryGate: CompletableDeferred<Unit>? = null

    override fun observeMessages(conversationId: ConversationId): Flow<PagingData<Message>> {
        observed += conversationId
        return flowOf(PagingData.empty())
    }

    override suspend fun enqueueOutgoing(
        conversationId: ConversationId,
        text: String,
    ): AppResult<MessageId> {
        enqueued += conversationId to text
        enqueueGate?.await()
        return enqueueResult
    }

    override suspend fun retryOutgoing(
        conversationId: ConversationId,
        messageId: MessageId,
    ): AppResult<Unit> {
        retried += conversationId to messageId
        retryGate?.await()
        return retryResult
    }

    override suspend fun markConversationRead(conversationId: ConversationId): AppResult<Unit> {
        read += conversationId
        return readResult
    }

    override suspend fun sendPending(messageId: MessageId): SendPendingResult = error("Not used")

    override suspend fun syncInbox(): AppResult<Unit> = error("Not used")
}

private class FakeConversations : ConversationRepository {
    var fail = false
    private val rows = MutableStateFlow(listOf(testConversation(id = "chat")))

    override fun observeAll() =
        flow {
            check(!fail)
            emitAll(rows)
        }

    override suspend fun startDirectChat(otherUserId: UserId): AppResult<ConversationId> = error("Not used")
}

private class FakeAuth : AuthRepository {
    override val sessionState = MutableStateFlow<SessionState>(SessionState.SignedIn(UserId("alice")))

    override suspend fun requestCode(phone: String): AppResult<Unit> = error("Not used")

    override suspend fun verifyCode(
        phone: String,
        code: String,
    ): AppResult<Unit> = error("Not used")

    override suspend fun signOut(): AppResult<Unit> = error("Not used")
}
