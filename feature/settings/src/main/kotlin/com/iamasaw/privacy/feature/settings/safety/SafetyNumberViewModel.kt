package com.iamasaw.privacy.feature.settings.safety

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.SafetyNumberLookup
import com.iamasaw.privacy.core.data.repository.SafetyNumberRepository
import com.iamasaw.privacy.core.model.ConversationId
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Holds the current comparison, pending work, and any error to display.
 */
internal data class SafetyNumberUiState(
    val lookup: SafetyNumberLookup? = null,
    val busy: Boolean = false,
    val error: SafetyNumberError? = null,
)

/**
 * Identifies the operation or comparison that failed.
 */
internal enum class SafetyNumberError {
    LOAD,
    VERIFY,
    MISMATCH,
}

/**
 * Loads and verifies the safety number for the chat selected in navigation.
 */
@HiltViewModel(assistedFactory = SafetyNumberViewModel.Factory::class)
class SafetyNumberViewModel
    @AssistedInject
    constructor(
        private val repository: SafetyNumberRepository,
        @Assisted conversationId: String,
    ) : ViewModel() {
        private val chatId = ConversationId(conversationId)
        private val mutableUiState = MutableStateFlow(SafetyNumberUiState())
        internal val uiState = mutableUiState.asStateFlow()

        init {
            load()
        }

        /**
         * Loads the selected chat's safety number and verification status.
         */
        fun load() {
            if (uiState.value.busy) return

            mutableUiState.value = SafetyNumberUiState(busy = true)
            viewModelScope.launch {
                mutableUiState.value = loadState()
            }
        }

        /**
         * Compares the scanned [username] and [fingerprint] and records a matching pin.
         */
        fun verify(
            username: String,
            fingerprint: String,
        ) {
            val current = uiState.value
            val ready = current.lookup as? SafetyNumberLookup.Ready ?: return
            if (current.busy) return

            mutableUiState.value = current.copy(busy = true, error = null)
            viewModelScope.launch {
                mutableUiState.value =
                    when (val result = repository.verify(chatId, username, fingerprint)) {
                        is AppResult.Success -> {
                            if (result.value) {
                                SafetyNumberUiState(lookup = ready.copy(verified = true))
                            } else {
                                loadState(SafetyNumberError.MISMATCH)
                            }
                        }

                        is AppResult.Failure -> {
                            current.copy(busy = false, error = SafetyNumberError.VERIFY)
                        }
                    }
            }
        }

        /**
         * Reloads the comparison and shows [scanError] when the pin is still usable.
         */
        private suspend fun loadState(scanError: SafetyNumberError? = null): SafetyNumberUiState =
            when (val result = repository.load(chatId)) {
                is AppResult.Success -> {
                    SafetyNumberUiState(
                        lookup = result.value,
                        error = scanError.takeIf { result.value is SafetyNumberLookup.Ready },
                    )
                }

                is AppResult.Failure -> {
                    SafetyNumberUiState(error = SafetyNumberError.LOAD)
                }
            }

        /**
         * Creates a ViewModel with the conversation ID supplied by the navigation entry.
         */
        @AssistedFactory
        interface Factory {
            /**
             * Creates the safety-number ViewModel for [conversationId].
             */
            fun create(conversationId: String): SafetyNumberViewModel
        }
    }
