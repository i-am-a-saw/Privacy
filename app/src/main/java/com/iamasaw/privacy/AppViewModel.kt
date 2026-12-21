package com.iamasaw.privacy

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.AuthRepository
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.ProfileRepository
import com.iamasaw.privacy.core.data.usecase.SignOutState
import com.iamasaw.privacy.core.data.usecase.SignOutUseCase
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.navigation.AppNavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class GateInput(
    val session: SessionState,
    val signOut: SignOutState,
)

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        authRepository: AuthRepository,
        private val profileRepository: ProfileRepository,
        private val keyRepository: KeyRepository,
        private val signOutUseCase: SignOutUseCase,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val mutableAppState = MutableStateFlow<AppState>(AppState.Loading)
        private val mutableStartupError = MutableStateFlow<AppError?>(null)
        private val mutableNotificationConversationId =
            savedStateHandle.getMutableStateFlow<String?>("notification_conversation_id", null)

        val appState = mutableAppState.asStateFlow()
        val startupError = mutableStartupError.asStateFlow()
        val notificationConversationId = mutableNotificationConversationId.asStateFlow()

        private val refreshRequests = MutableStateFlow(0)
        private var signedOutPrepared = false

        init {
            viewModelScope.launch {
                signOutUseCase.restoreIfNeeded()
            }

            viewModelScope.launch {
                combine(
                    authRepository.sessionState,
                    refreshRequests,
                    signOutUseCase.state,
                ) { session, _, signOut ->
                    GateInput(session, signOut)
                }.collectLatest { input ->
                    updateGate(input)
                }
            }
        }

        fun refreshProfile() {
            if (signOutUseCase.state.value == SignOutState.FAILED) {
                viewModelScope.launch {
                    signOutUseCase()
                }
            } else {
                refreshRequests.update { it + 1 }
            }
        }

        fun shouldKeepSplashScreen(): Boolean = appState.value == AppState.Loading && startupError.value == null

        private suspend fun updateGate(input: GateInput) {
            mutableStartupError.value = null
            mutableAppState.value = AppState.Loading

            if (input.session == SessionState.SignedOut ||
                input.signOut == SignOutState.RUNNING ||
                input.signOut == SignOutState.FAILED
            ) {
                mutableNotificationConversationId.value = null
            }

            when (input.signOut) {
                SignOutState.CHECKING,
                SignOutState.RUNNING,
                -> {
                    Unit
                }

                SignOutState.IDLE -> {
                    when (input.session) {
                        SessionState.Loading -> {
                            Unit
                        }

                        SessionState.SignedOut -> {
                            prepareSignedOut()
                        }

                        is SessionState.SignedIn -> {
                            signedOutPrepared = false
                            loadProfile(input.session.userId)
                        }
                    }
                }

                SignOutState.FAILED -> {
                    mutableStartupError.value = AppError.LocalDataCleanupFailed
                }
            }
        }

        fun requestNotificationChat(conversationId: String) {
            when (appState.value) {
                AppState.Loading, AppState.Ready -> {
                    when (signOutUseCase.state.value) {
                        SignOutState.CHECKING, SignOutState.IDLE -> {
                            mutableNotificationConversationId.value = conversationId
                        }

                        else -> {}
                    }
                }

                else -> {}
            }
        }

        fun consumeNotificationBackStack(conversationId: String): List<AppNavKey>? {
            if (
                appState.value != AppState.Ready ||
                signOutUseCase.state.value != SignOutState.IDLE ||
                !mutableNotificationConversationId.compareAndSet(
                    conversationId,
                    null,
                )
            ) {
                return null
            }

            return listOf(
                AppNavKey.Home,
                AppNavKey.ChatKey(conversationId),
            )
        }

        private suspend fun prepareSignedOut() {
            val result =
                if (signedOutPrepared) {
                    AppResult.Success(Unit)
                } else {
                    signedOutPrepared = true
                    signOutUseCase()
                }

            when (result) {
                is AppResult.Success -> {
                    mutableAppState.value = AppState.SignedOut
                }

                is AppResult.Failure -> {
                    mutableStartupError.value = AppError.LocalDataCleanupFailed
                }
            }
        }

        private suspend fun loadProfile(userId: UserId) {
            when (val result = profileRepository.fetchOwnProfile()) {
                is AppResult.Failure -> {
                    mutableStartupError.value = result.error
                }

                is AppResult.Success -> {
                    val profile = result.value
                    when {
                        profile == null -> {
                            mutableNotificationConversationId.value = null
                            mutableAppState.value = AppState.NeedsProfile
                        }

                        profile.id != userId -> {
                            mutableStartupError.value = AppError.Unknown()
                        }

                        else -> {
                            prepareIdentity(userId)
                        }
                    }
                }
            }
        }

        private suspend fun prepareIdentity(userId: UserId) {
            when (val result = keyRepository.ensurePublished(userId)) {
                is AppResult.Success -> {
                    mutableAppState.value = AppState.Ready
                }

                is AppResult.Failure -> {
                    mutableStartupError.value = result.error
                }
            }
        }
    }
