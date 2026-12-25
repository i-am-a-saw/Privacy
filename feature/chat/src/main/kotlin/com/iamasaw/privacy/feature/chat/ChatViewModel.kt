package com.iamasaw.privacy.feature.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.data.repository.ChatPresenceRepository
import com.iamasaw.privacy.core.data.repository.ConversationRepository
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.MessageRepository
import com.iamasaw.privacy.core.data.repository.ReceiptRepository
import com.iamasaw.privacy.core.domain.SendMessageUseCase
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.navigation.AppNavKey.ChatKey
import com.iamasaw.privacy.core.notifications.ActiveConversationTracker
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val DRAFT_KEY = "draft"

@HiltViewModel(assistedFactory = ChatViewModel.Factory::class)
@Suppress("LongParameterList")
class ChatViewModel
    @AssistedInject
    constructor(
        private val repository: MessageRepository,
        private val conversations: ConversationRepository,
        private val auth: AuthRepository,
        private val sendMessage: SendMessageUseCase,
        private val savedStateHandle: SavedStateHandle,
        private val activeConversationTracker: ActiveConversationTracker,
        private val presence: ChatPresenceRepository,
        private val receipts: ReceiptRepository,
        private val keyRepository: KeyRepository,
        @Assisted val key: ChatKey,
    ) : ViewModel() {
        private val conversationId = ConversationId(key.conversationId)
        private val typingEdits =
            MutableSharedFlow<Unit>(
                extraBufferCapacity = 1,
                onBufferOverflow = BufferOverflow.DROP_OLDEST,
            )

        private val mutableUiState =
            MutableStateFlow(
                ChatUiState(draft = savedStateHandle[DRAFT_KEY] ?: ""),
            )

        val uiState = mutableUiState.asStateFlow()
        val messages = repository.observeMessages(conversationId).cachedIn(viewModelScope)

        private var metadataJob: Job? = null

        init {
            loadMetadata()
            refreshPeerKeyOnOpen()
        }

        fun onAction(action: ChatAction) {
            when (action) {
                is ChatAction.DraftChanged -> {
                    val shouldSignal = action.text.isNotBlank() && action.text != uiState.value.draft
                    setDraft(action.text)

                    if (shouldSignal) {
                        typingEdits.tryEmit(Unit)
                    }
                }

                ChatAction.Send -> {
                    send()
                }

                is ChatAction.RetryMessage -> {
                    retryMessage(action.id)
                }

                ChatAction.MarkRead -> {
                    markRead()
                }

                ChatAction.RetryLoading -> {
                    loadMetadata()
                }

                ChatAction.DismissError -> {
                    mutableUiState.update { it.copy(error = null) }
                }

                ChatAction.AcceptPeerKeyChange -> {
                    acceptPeerKeyChange()
                }
            }
        }

        private fun loadMetadata() {
            metadataJob?.cancel()
            mutableUiState.update { it.copy(loading = true, error = null) }

            metadataJob =
                combine(conversations.observeAll(), auth.sessionState) { rows, session ->
                    rows.firstOrNull { it.id == conversationId } to
                        (session as? SessionState.SignedIn)?.userId
                }.onEach { (conversation, owner) ->
                    mutableUiState.update {
                        it.copy(
                            conversation = conversation,
                            ownerId = owner,
                            loading = false,
                        )
                    }
                }.catch {
                    mutableUiState.update { it.copy(loading = false, error = ChatError.LOAD) }
                }.launchIn(viewModelScope)
        }

        /**
         * Refreshes the peer key when the signed-in account and chat peer become available.
         */
        private fun refreshPeerKeyOnOpen() {
            viewModelScope.launch {
                uiState
                    .map { it.ownerId to it.conversation?.peer?.id }
                    .distinctUntilChanged()
                    .collectLatest { (owner, peer) ->
                        mutableUiState.update {
                            it.copy(
                                peerKeyChanged = null,
                                acceptingPeerKeys = false,
                                acceptPeerKeysFailed = false,
                            )
                        }

                        if (owner != null && peer != null && owner != peer) {
                            coroutineScope {
                                keyRepository
                                    .observePeerKeyChanged(owner, peer)
                                    .onEach { changed ->
                                        mutableUiState.update { it.copy(peerKeyChanged = changed) }
                                    }.launchIn(this)

                                keyRepository.refreshPeerKey(owner, peer)
                            }
                        }
                    }
            }
        }

        private fun setDraft(text: String) {
            savedStateHandle[DRAFT_KEY] = text
            mutableUiState.update { it.copy(draft = text) }
        }

        private fun send() {
            val state = uiState.value
            if (state.ownerId == null || state.conversation == null || !state.canSendWithPeerKeys) return
            if (state.saving || state.draft.isBlank()) return

            val text = state.draft
            mutableUiState.update { it.copy(saving = true, error = null) }

            viewModelScope.launch {
                when (sendMessage(conversationId, text)) {
                    is AppResult.Success -> {
                        if (uiState.value.draft == text) setDraft("")
                        mutableUiState.update { it.copy(saving = false) }
                    }

                    is AppResult.Failure -> {
                        mutableUiState.update {
                            it.copy(
                                saving = false,
                                error = ChatError.SEND,
                            )
                        }
                    }
                }
            }
        }

        private fun retryMessage(id: MessageId) {
            val state = uiState.value
            if (state.ownerId == null || id in state.retrying || !state.canSendWithPeerKeys) return

            mutableUiState.update {
                it.copy(
                    retrying = it.retrying + id,
                    error = null,
                )
            }

            viewModelScope.launch {
                val result = repository.retryOutgoing(conversationId, id)

                mutableUiState.update {
                    it.copy(
                        retrying = it.retrying - id,
                        error =
                            if (result is AppResult.Failure) {
                                ChatError.RETRY
                            } else {
                                it.error
                            },
                    )
                }
            }
        }

        private fun markRead() {
            viewModelScope.launch {
                val result = repository.markConversationRead(conversationId)

                mutableUiState.update {
                    it.copy(
                        error =
                            when {
                                result is AppResult.Failure -> ChatError.READ
                                it.error == ChatError.READ -> null
                                else -> it.error
                            },
                    )
                }
            }
        }

        private fun acceptPeerKeyChange() {
            val state = uiState.value
            val owner = state.ownerId
            val peer = state.conversation?.peer?.id

            if (owner == null || peer == null) return
            if (state.peerKeyChanged != true || state.acceptingPeerKeys) return

            mutableUiState.update { it.copy(acceptingPeerKeys = true, acceptPeerKeysFailed = false) }

            viewModelScope.launch {
                val result = keyRepository.acknowledgePeerKeyChange(owner, peer)
                val accepted = result is AppResult.Success && result.value

                mutableUiState.update {
                    if (it.ownerId == owner && it.conversation?.peer?.id == peer) {
                        it.copy(acceptingPeerKeys = false, acceptPeerKeysFailed = !accepted)
                    } else {
                        it
                    }
                }
            }
        }

        internal suspend fun queueVisibleReads(
            owner: UserId,
            messageIds: Set<MessageId>,
        ) {
            if (uiState.value.ownerId == owner) {
                receipts.queueRead(owner, conversationId, messageIds)
            }
        }

        internal fun observePeerActivity(
            owner: UserId,
            peer: UserId,
        ): Flow<PeerChatActivity> = presence.observePeer(conversationId, owner, peer, typingEdits)

        internal fun activateConversation(owner: UserId): () -> Unit =
            activeConversationTracker.activate(
                owner = owner,
                conversationId = conversationId,
            )

        @AssistedFactory
        interface Factory {
            fun create(key: ChatKey): ChatViewModel
        }
    }
