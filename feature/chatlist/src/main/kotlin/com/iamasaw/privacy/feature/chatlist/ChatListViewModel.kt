package com.iamasaw.privacy.feature.chatlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.data.repository.ContactRepository
import com.iamasaw.privacy.core.domain.ObserveConversationsUseCase
import com.iamasaw.privacy.core.domain.StartDirectChatUseCase
import com.iamasaw.privacy.core.model.UserId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TIME_REFRESH_MILLIS = 60_000L

@HiltViewModel
class ChatListViewModel
    @Inject
    constructor(
        private val observeConversations: ObserveConversationsUseCase,
        private val startDirectChat: StartDirectChatUseCase,
        private val contacts: ContactRepository,
        clock: Clock,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(ChatListUiState())
        val uiState = mutableUiState.asStateFlow()

        val now =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TIME_REFRESH_MILLIS)
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), clock.now())

        private var conversationObservation: Job? = null
        private var contactObservation: Job? = null
        private var startJob: Job? = null

        init {
            retry()
        }

        fun retry() {
            conversationObservation?.cancel()
            mutableUiState.update { it.copy(loading = true, failed = false) }
            conversationObservation =
                observeConversations()
                    .onEach { rows ->
                        mutableUiState.update {
                            it.copy(
                                loading = false,
                                conversations = rows,
                                failed = false,
                            )
                        }
                    }.catch {
                        mutableUiState.update { it.copy(loading = false, failed = false) }
                    }.launchIn(viewModelScope)
        }

        fun openPicker() {
            if (uiState.value.picker != null) return
            mutableUiState.update { it.copy(picker = ContactPickerUiState()) }
            retryContacts()
        }

        fun retryContacts() {
            if (uiState.value.picker != null) return
            contactObservation?.cancel()
            updatePicker { it.copy(loading = true, failed = false) }
            contactObservation =
                contacts
                    .observeAll()
                    .onEach { users ->
                        updatePicker {
                            it.copy(loading = false, contacts = users, failed = false)
                        }
                    }.catch {
                        updatePicker { it.copy(loading = false, failed = true) }
                    }.launchIn(viewModelScope)
        }

        fun closePicker() {
            startJob?.cancel()
            contactObservation?.cancel()
            mutableUiState.update { it.copy(picker = null) }
        }

        fun startChat(peerId: UserId) {
            val picker = uiState.value.picker ?: return
            if (picker.startingUserId != null || picker.contacts.none { it.id == peerId }) return

            updatePicker { it.copy(startingUserId = peerId, error = null) }
            startJob =
                viewModelScope.launch {
                    when (val result = startDirectChat(peerId)) {
                        is AppResult.Success -> {
                            contactObservation?.cancel()
                            mutableUiState.update {
                                it.copy(picker = null, pendingConversationId = result.value)
                            }
                        }

                        is AppResult.Failure -> {
                            updatePicker {
                                it.copy(startingUserId = null, error = result.error)
                            }
                        }
                    }
                }
        }

        fun acknowledgeOpen() {
            mutableUiState.update { it.copy(pendingConversationId = null) }
        }

        private fun updatePicker(transform: (ContactPickerUiState) -> ContactPickerUiState) {
            mutableUiState.update { state ->
                state.copy(picker = state.picker?.let(transform))
            }
        }
    }
