package com.iamasaw.privacy

import androidx.lifecycle.SavedStateHandle
import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.KeyRepository
import com.iamasaw.privacy.core.data.repository.PeerKeyResult
import com.iamasaw.privacy.core.data.usecase.SignOutUseCase
import com.iamasaw.privacy.core.model.SessionState
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.navigation.AppNavKey
import com.iamasaw.privacy.core.testing.rule.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        authRepository: FakeAuthRepository,
        profileRepository: FakeProfileRepository,
        localData: FakeLocalDataRepository = FakeLocalDataRepository(),
        keyRepository: KeyRepository = keyRepositoryForTest { AppResult.Success(Unit) },
    ) = AppViewModel(
        authRepository = authRepository,
        profileRepository = profileRepository,
        keyRepository = keyRepository,
        signOutUseCase = SignOutUseCase(authRepository, localData),
        savedStateHandle = SavedStateHandle(),
    )

    /** Supplies the publication behavior used by the app startup tests. */
    private fun keyRepositoryForTest(publish: suspend (UserId) -> AppResult<Unit>): KeyRepository =
        object : KeyRepository {
            override fun observePeerKeyChanged(
                ownerId: UserId,
                peerId: UserId,
            ) = flowOf(false)

            override suspend fun acknowledgePeerKeyChange(
                ownerId: UserId,
                peerId: UserId,
            ): AppResult<Boolean> = AppResult.Success(false)

            /** Runs the test's publication response for [userId]. */
            override suspend fun ensurePublished(userId: UserId): AppResult<Unit> = publish(userId)

            /** Returns an empty peer lookup for tests that exercise identity publication. */
            override suspend fun refreshPeerKey(
                ownerId: UserId,
                peerId: UserId,
            ): AppResult<PeerKeyResult> = AppResult.Success(PeerKeyResult.Missing)
        }

    private fun profilesWithExistingUser(userId: UserId) =
        FakeProfileRepository().apply {
            profileResult =
                AppResult.Success(
                    User(
                        id = userId,
                        username = "testuser",
                        displayName = "Test User",
                        avatarPath = null,
                    ),
                )
        }

    /** Verifies that retrying identity publication lets the signed-in account enter the app. */
    @Test
    fun identityPublicationFailureCanBeRetried() =
        runTest {
            val userId = UserId("alice")
            val auth = FakeAuthRepository()
            var attempts = 0
            val keyRepository =
                keyRepositoryForTest { requestedUser ->
                    assertEquals(userId, requestedUser)
                    attempts += 1

                    if (attempts == 1) {
                        AppResult.Failure(AppError.NoNetwork)
                    } else {
                        AppResult.Success(Unit)
                    }
                }

            val viewModel =
                createViewModel(
                    authRepository = auth,
                    profileRepository = profilesWithExistingUser(userId),
                    keyRepository = keyRepository,
                )

            auth.setSessionState(SessionState.SignedIn(userId))
            advanceUntilIdle()

            assertEquals(AppState.Loading, viewModel.appState.value)
            assertEquals(AppError.NoNetwork, viewModel.startupError.value)
            assertFalse(viewModel.shouldKeepSplashScreen())

            viewModel.refreshProfile()
            advanceUntilIdle()

            assertEquals(AppState.Ready, viewModel.appState.value)
            assertNull(viewModel.startupError.value)
            assertEquals(2, attempts)
        }

    @Test
    fun `initial state is Loading`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository = FakeProfileRepository()

            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            backgroundScope.launch {
                viewModel.appState.collect()
            }

            advanceUntilIdle()

            assertEquals(
                AppState.Loading,
                viewModel.appState.value,
            )
        }

    @Test
    fun `signed out session produces SignedOut state`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository = FakeProfileRepository()

            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            backgroundScope.launch {
                viewModel.appState.collect()
            }

            authRepository.setSessionState(SessionState.SignedOut)

            advanceUntilIdle()

            assertEquals(
                AppState.SignedOut,
                viewModel.appState.value,
            )

            assertEquals(
                0,
                profileRepository.fetchOwnProfileCalls,
            )
        }

    @Test
    fun `signed in user without profile produces NeedsProfile`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository =
                FakeProfileRepository().apply {
                    profileResult = AppResult.Success(null)
                }

            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            backgroundScope.launch {
                viewModel.appState.collect()
            }

            authRepository.setSessionState(
                SessionState.SignedIn(UserId("test-user")),
            )

            advanceUntilIdle()

            assertEquals(
                AppState.NeedsProfile,
                viewModel.appState.value,
            )

            assertEquals(
                1,
                profileRepository.fetchOwnProfileCalls,
            )
        }

    @Test
    fun `signed in user with profile produces Ready`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository =
                FakeProfileRepository().apply {
                    profileResult =
                        AppResult.Success(
                            User(
                                id = UserId("test-user"),
                                username = "testuser",
                                displayName = "Test User",
                                avatarPath = null,
                            ),
                        )
                }

            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            backgroundScope.launch {
                viewModel.appState.collect()
            }

            authRepository.setSessionState(
                SessionState.SignedIn(UserId("test-user")),
            )

            advanceUntilIdle()

            assertEquals(
                AppState.Ready,
                viewModel.appState.value,
            )
        }

    @Test
    fun `profile loading failure does not produce NeedsProfile`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository =
                FakeProfileRepository().apply {
                    profileResult = AppResult.Failure(AppError.NoNetwork)
                }

            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            backgroundScope.launch {
                viewModel.appState.collect()
            }

            authRepository.setSessionState(
                SessionState.SignedIn(UserId("test-user")),
            )

            advanceUntilIdle()

            assertEquals(
                AppState.Loading,
                viewModel.appState.value,
            )
        }

    @Test
    fun `profile failure releases splash and retry loads profile again`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository =
                FakeProfileRepository().apply {
                    profileResult = AppResult.Failure(AppError.NoNetwork)
                }
            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            authRepository.setSessionState(
                SessionState.SignedIn(UserId("test-user")),
            )
            advanceUntilIdle()

            assertEquals(AppError.NoNetwork, viewModel.startupError.value)
            assertEquals(AppState.Loading, viewModel.appState.value)
            assertFalse(viewModel.shouldKeepSplashScreen())

            profileRepository.profileResult = AppResult.Success(null)
            viewModel.refreshProfile()
            advanceUntilIdle()

            assertEquals(AppState.NeedsProfile, viewModel.appState.value)
            assertNull(viewModel.startupError.value)
            assertEquals(2, profileRepository.fetchOwnProfileCalls)
        }

    @Test
    fun `pending cleanup failure blocks account screens`() =
        runTest {
            val auth = FakeAuthRepository()
            val profiles = FakeProfileRepository()
            val local =
                FakeLocalDataRepository().apply {
                    pending = true
                    clearResult = AppResult.Failure(AppError.Unknown())
                }

            auth.setSessionState(
                SessionState.SignedIn(UserId("alice")),
            )

            val viewModel = createViewModel(auth, profiles, local)
            advanceUntilIdle()

            assertEquals(AppState.Loading, viewModel.appState.value)
            assertEquals(
                AppError.LocalDataCleanupFailed,
                viewModel.startupError.value,
            )
            assertEquals(0, profiles.fetchOwnProfileCalls)
        }

    @Test
    fun `retry completes pending cleanup and opens sign in`() =
        runTest {
            val auth = FakeAuthRepository()
            val profiles = FakeProfileRepository()
            val local =
                FakeLocalDataRepository().apply {
                    pending = true
                    clearResult = AppResult.Failure(AppError.Unknown())
                }

            auth.setSessionState(
                SessionState.SignedIn(UserId("alice")),
            )

            val viewModel = createViewModel(auth, profiles, local)
            advanceUntilIdle()

            local.clearResult = AppResult.Success(Unit)
            viewModel.refreshProfile()
            advanceUntilIdle()

            assertEquals(AppState.SignedOut, viewModel.appState.value)
            assertNull(viewModel.startupError.value)
            assertFalse(local.pending)
            assertEquals(0, profiles.fetchOwnProfileCalls)
        }

    @Test
    fun `signing out clears a previous startup failure`() =
        runTest {
            val authRepository = FakeAuthRepository()
            val profileRepository =
                FakeProfileRepository().apply {
                    profileResult = AppResult.Failure(AppError.NoNetwork)
                }
            val viewModel =
                createViewModel(
                    authRepository,
                    profileRepository,
                )

            authRepository.setSessionState(
                SessionState.SignedIn(UserId("test-user")),
            )
            advanceUntilIdle()

            authRepository.setSessionState(SessionState.SignedOut)
            advanceUntilIdle()

            assertEquals(AppState.SignedOut, viewModel.appState.value)
            assertNull(viewModel.startupError.value)
            assertFalse(viewModel.shouldKeepSplashScreen())
        }

    @Test
    fun `notification tap waits for readiness and is consumed once`() =
        runTest {
            val userId = UserId("test-user")
            val auth = FakeAuthRepository()
            val viewModel = createViewModel(auth, profilesWithExistingUser(userId))
            val conversationId = "4f4ec5b8-0477-4ecc-a1df-297251c8b267"

            viewModel.requestNotificationChat(conversationId)

            assertEquals(AppState.Loading, viewModel.appState.value)
            assertNull(viewModel.consumeNotificationBackStack(conversationId))
            assertEquals(conversationId, viewModel.notificationConversationId.value)

            auth.setSessionState(SessionState.SignedIn(userId))
            advanceUntilIdle()

            assertEquals(AppState.Ready, viewModel.appState.value)
            assertEquals(
                listOf(AppNavKey.Home, AppNavKey.ChatKey(conversationId)),
                viewModel.consumeNotificationBackStack(conversationId),
            )
            assertNull(viewModel.notificationConversationId.value)
            assertNull(viewModel.consumeNotificationBackStack(conversationId))
        }

    @Test
    fun `an older tap cannot consume a newer request`() =
        runTest {
            val userId = UserId("test-user")
            val auth = FakeAuthRepository()
            val viewModel = createViewModel(auth, profilesWithExistingUser(userId))
            val bobConversationId = "4f4ec5b8-0477-4ecc-a1df-297251c8b267"
            val carolConversationId = "23f784e4-6e7b-4750-b536-80ca04e9288c"
            auth.setSessionState(SessionState.SignedIn(userId))
            advanceUntilIdle()
            assertEquals(AppState.Ready, viewModel.appState.value)

            viewModel.requestNotificationChat(bobConversationId)
            viewModel.requestNotificationChat(carolConversationId)

            assertNull(viewModel.consumeNotificationBackStack(bobConversationId))
            assertEquals(carolConversationId, viewModel.notificationConversationId.value)
            assertEquals(
                listOf(AppNavKey.Home, AppNavKey.ChatKey(carolConversationId)),
                viewModel.consumeNotificationBackStack(carolConversationId),
            )
            assertNull(viewModel.notificationConversationId.value)
        }

    @Test
    fun `signed out state clears the pending notification tap`() =
        runTest {
            val auth = FakeAuthRepository()
            val viewModel = createViewModel(auth, FakeProfileRepository())
            val conversationId = "4f4ec5b8-0477-4ecc-a1df-297251c8b267"
            viewModel.requestNotificationChat(conversationId)
            assertEquals(conversationId, viewModel.notificationConversationId.value)

            auth.setSessionState(SessionState.SignedOut)
            advanceUntilIdle()

            assertEquals(AppState.SignedOut, viewModel.appState.value)
            assertNull(viewModel.notificationConversationId.value)
        }

    @Test
    fun `missing profile clears the pending notification tap`() =
        runTest {
            val auth = FakeAuthRepository()
            val viewModel = createViewModel(auth, FakeProfileRepository())
            val conversationId = "4f4ec5b8-0477-4ecc-a1df-297251c8b267"
            viewModel.requestNotificationChat(conversationId)
            assertEquals(conversationId, viewModel.notificationConversationId.value)

            auth.setSessionState(SessionState.SignedIn(UserId("test-user")))
            advanceUntilIdle()

            assertEquals(AppState.NeedsProfile, viewModel.appState.value)
            assertNull(viewModel.notificationConversationId.value)
        }
}
