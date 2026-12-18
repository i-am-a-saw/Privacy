package com.iamasaw.privacy.feature.chatlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iamasaw.privacy.core.designsystem.component.ErrorState
import com.iamasaw.privacy.core.designsystem.component.LoadingIndicator
import com.iamasaw.privacy.core.designsystem.component.MessengerButton
import com.iamasaw.privacy.core.model.ConversationId
import java.time.Instant

@Composable
fun ChatListRoute(
    onOpenConversation: (ConversationId) -> Unit,
    onManageContacts: () -> Unit,
    onOpenPrivacy: () -> Unit,
    viewModel: ChatListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()

    LaunchedEffect(state.pendingConversationId) {
        state.pendingConversationId?.let { id ->
            viewModel.acknowledgeOpen()
            onOpenConversation(id)
        }
    }

    ChatListScreen(
        state = state,
        now = now,
        onOpenConversation = onOpenConversation,
        onNewChat = viewModel::openPicker,
        onManageContacts = onManageContacts,
        onOpenPrivacy = onOpenPrivacy,
        onRetry = viewModel::retry,
    )

    state.picker?.let { picker ->
        ContactPickerDialog(
            state = picker,
            onSelect = viewModel::startChat,
            onRetry = viewModel::retryContacts,
            onClose = viewModel::closePicker,
        )
    }
}

@Composable
fun ChatListScreen(
    state: ChatListUiState,
    now: Instant,
    onOpenConversation: (ConversationId) -> Unit,
    onNewChat: () -> Unit,
    onManageContacts: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(16.dp),
    ) {
        Text(
            stringResource(R.string.chatlist_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        MessengerButton(
            text = stringResource(R.string.chatlist_new),
            onClick = onNewChat,
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onManageContacts) {
                Text(stringResource(R.string.chatlist_contacts))
            }
            TextButton(onClick = onOpenPrivacy) {
                Text(stringResource(R.string.chatlist_privacy))
            }
        }

        when {
            state.loading -> {
                LoadingIndicator(Modifier.fillMaxSize())
            }

            state.failed -> {
                ErrorState(
                    message = stringResource(R.string.chatlist_error),
                    modifier = Modifier.fillMaxSize(),
                    onRetry = onRetry,
                )
            }

            state.conversations.isEmpty() -> {
                Text(stringResource(R.string.chatlist_empty))
            }

            else -> {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.conversations, key = { it.id.value }) { conversation ->
                        ConversationRow(conversation, now) {
                            onOpenConversation(conversation.id)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
