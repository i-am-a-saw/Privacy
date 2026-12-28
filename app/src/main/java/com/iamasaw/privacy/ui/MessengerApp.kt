package com.iamasaw.privacy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.iamasaw.privacy.AppState
import com.iamasaw.privacy.R
import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.designsystem.component.ErrorState
import com.iamasaw.privacy.core.designsystem.component.LoadingIndicator
import com.iamasaw.privacy.core.navigation.AppNavKey
import com.iamasaw.privacy.feature.auth.CodeEntryRoute
import com.iamasaw.privacy.feature.auth.PhoneEntryRoute
import com.iamasaw.privacy.feature.chat.navigation.chatEntries
import com.iamasaw.privacy.feature.chatlist.navigation.chatListEntries
import com.iamasaw.privacy.feature.contacts.AddContactRoute
import com.iamasaw.privacy.feature.contacts.ContactsListRoute
import com.iamasaw.privacy.feature.contacts.MyQrRoute
import com.iamasaw.privacy.feature.contacts.SafetyNumberQrCode
import com.iamasaw.privacy.feature.contacts.SafetyNumberScanScreen
import com.iamasaw.privacy.feature.contacts.ScanQrScreen
import com.iamasaw.privacy.feature.onboarding.ProfileSetupRoute
import com.iamasaw.privacy.feature.settings.PrivacySettingsRoute
import com.iamasaw.privacy.feature.settings.safety.SafetyNumberRoute

@Composable
fun MessengerApp(
    appState: AppState,
    startupError: AppError?,
    onRetry: () -> Unit,
    notificationConversationId: String? = null,
    consumeNotificationBackStack: (String) -> List<AppNavKey>? = { null },
    phoneEntryContent: @Composable (
        onCodeRequested: (String, Long) -> Unit,
    ) -> Unit = { onCodeRequested ->
        PhoneEntryRoute(onCodeRequested = onCodeRequested)
    },
    homeContent: (@Composable (onNavigate: (AppNavKey) -> Unit) -> Unit)? = null,
) {
    var hasShownDestination by rememberSaveable { mutableStateOf(false) }
    val showStartupSplash =
        !hasShownDestination && appState == AppState.Loading && startupError == null

    val background =
        if (showStartupSplash) {
            colorResource(R.color.splash_background)
        } else {
            MaterialTheme.colorScheme.surface
        }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = background,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
        ) {
            val destination =
                when (appState) {
                    AppState.Loading -> null
                    AppState.NeedsProfile -> AppNavKey.ProfileSetup
                    AppState.Ready -> AppNavKey.Home
                    AppState.SignedOut -> AppNavKey.PhoneEntry
                }
            if (destination == null) {
                if (startupError == null) {
                    if (showStartupSplash) {
                        StartupSplash()
                    } else {
                        LoadingIndicator(Modifier.fillMaxSize())
                    }
                } else {
                    ErrorState(
                        message =
                            stringResource(
                                when (startupError) {
                                    AppError.LocalDataCleanupFailed -> R.string.gate_cleanup_error
                                    AppError.NoNetwork -> R.string.gate_network_error
                                    else -> R.string.gate_startup_error
                                },
                            ),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                        onRetry = onRetry,
                    )
                }
            } else {
                if (!hasShownDestination) {
                    SideEffect { hasShownDestination = true }
                }
                key(destination) {
                    GateNavHost(
                        startDestination = destination,
                        phoneEntryContent = phoneEntryContent,
                        onProfileCreated = onRetry,
                        homeContent = homeContent,
                        notificationConversationId = notificationConversationId,
                        consumeNotificationBackStack = consumeNotificationBackStack,
                    )
                }
            }
        }
    }
}

@Composable
private fun GateNavHost(
    startDestination: AppNavKey,
    phoneEntryContent: @Composable ((String, Long) -> Unit) -> Unit,
    onProfileCreated: () -> Unit,
    homeContent: (@Composable (onNavigate: (AppNavKey) -> Unit) -> Unit)?,
    notificationConversationId: String?,
    consumeNotificationBackStack: (String) -> List<AppNavKey>?,
) {
    val backStack = rememberNavBackStack(startDestination)
    val offerNotificationPermission = rememberNotificationPermissionOffer()

    LaunchedEffect(startDestination, notificationConversationId) {
        if (
            startDestination != AppNavKey.Home ||
            notificationConversationId == null
        ) {
            return@LaunchedEffect
        }

        val destinations = consumeNotificationBackStack(notificationConversationId) ?: return@LaunchedEffect

        Snapshot.withMutableSnapshot {
            backStack.clear()
            backStack.addAll(destinations)
        }
    }

    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        onBack = {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        },
        entryProvider =
            entryProvider {
                entry<AppNavKey.PhoneEntry> {
                    phoneEntryContent { phone, deadline ->
                        if (backStack.lastOrNull() == AppNavKey.PhoneEntry) {
                            backStack.add(AppNavKey.CodeEntry(phone, deadline))
                        }
                    }
                }
                entry<AppNavKey.CodeEntry> { destination ->
                    CodeEntryRoute(
                        phone = destination.phone,
                        resendAtEpochMillis = destination.resendApEpochMillis,
                    )
                }
                entry<AppNavKey.ProfileSetup> {
                    ProfileSetupRoute(onProfileCreated = onProfileCreated)
                }

                homeEntries(backStack, homeContent, offerNotificationPermission)

                chatAndSafetyEntries(backStack)

                entry<AppNavKey.AddContact> { destination ->
                    AddContactRoute(
                        initialUsername = destination.username,
                        onSaved = {
                            if (backStack.lastOrNull() == destination) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                        },
                    )
                }

                entry<AppNavKey.MyQr> {
                    MyQrRoute()
                }

                entry<AppNavKey.ScanQr> {
                    ScanQrScreen(
                        onUsername = { username ->
                            if (backStack.lastOrNull() == AppNavKey.ScanQr) {
                                backStack.removeAt(backStack.lastIndex)
                                backStack.add(AppNavKey.AddContact(username))
                            }
                        },
                    )
                }
            },
    )
}

private fun EntryProviderScope<NavKey>.chatAndSafetyEntries(backStack: NavBackStack<NavKey>) {
    chatEntries(
        onBack = { destination ->
            if (backStack.lastOrNull() == destination) {
                backStack.removeAt(backStack.lastIndex)
            }
        },
        onOpenSafetyNumber = { destination ->
            if (backStack.lastOrNull() == destination) {
                backStack.add(AppNavKey.SafetyNumber(destination.conversationId))
            }
        },
    )

    entry<AppNavKey.SafetyNumber> { destination ->
        SafetyNumberRoute(
            conversationId = destination.conversationId,
            onBack = {
                if (backStack.lastOrNull() == destination) {
                    backStack.removeAt(backStack.lastIndex)
                }
            },
            qrContent = { username, fingerprint ->
                SafetyNumberQrCode(username, fingerprint)
            },
            scanContent = { onScanned ->
                SafetyNumberScanScreen(onScanned = onScanned)
            },
        )
    }
}

private fun EntryProviderScope<NavKey>.homeEntries(
    backStack: NavBackStack<NavKey>,
    homeContent: (@Composable (onNavigate: (AppNavKey) -> Unit) -> Unit)?,
    onChatOpened: () -> Unit,
) {
    val navigate: (AppNavKey) -> Unit = { destination ->
        if (backStack.lastOrNull() == AppNavKey.Home) {
            backStack.add(destination)
            if (destination is AppNavKey.ChatKey) {
                onChatOpened()
            }
        }
    }

    if (homeContent == null) {
        chatListEntries(
            onOpenConversation = { navigate(AppNavKey.ChatKey(it.value)) },
            onManageContacts = { navigate(AppNavKey.Contacts) },
            onOpenPrivacy = { navigate(AppNavKey.PrivacySettings) },
        )
    } else {
        entry<AppNavKey.Home> {
            homeContent(navigate)
        }
    }

    entry<AppNavKey.PrivacySettings> {
        PrivacySettingsRoute(
            onBack = {
                if (backStack.lastOrNull() == AppNavKey.PrivacySettings) {
                    backStack.removeAt(backStack.lastIndex)
                }
            },
        )
    }

    entry<AppNavKey.Contacts> {
        val fromContacts: (AppNavKey) -> Unit = { destination ->
            if (backStack.lastOrNull() == AppNavKey.Contacts) {
                backStack.add(destination)
            }
        }

        ContactsListRoute(
            onAddContact = { fromContacts(AppNavKey.AddContact()) },
            onMyQr = { fromContacts(AppNavKey.MyQr) },
            onScanQr = { fromContacts(AppNavKey.ScanQr) },
        )
    }
}
