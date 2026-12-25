package com.iamasaw.privacy.feature.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import com.iamasaw.privacy.core.designsystem.component.ErrorState
import com.iamasaw.privacy.core.designsystem.component.LoadingIndicator
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.ui.ComposerBar
import com.iamasaw.privacy.feature.chat.components.ChatMessageList

@Composable
fun ChatScreen(
    state: ChatUiState,
    messages: LazyPagingItems<Message>,
    onAction: (ChatAction) -> Unit,
    onBack: () -> Unit,
    onOpenSafetyNumber: () -> Unit,
    onRetryLoading: () -> Unit,
    onVisibleIncoming: suspend (UserId, Set<MessageId>) -> Unit,
    peerActivity: PeerChatActivity = PeerChatActivity(),
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .imePadding(),
    ) {
        ChatHeader(
            displayName = state.conversation?.peer?.displayName,
            peerActivity = peerActivity,
            onBack = onBack,
            onOpenSafetyNumber =
                onOpenSafetyNumber.takeIf {
                    !state.loading && state.conversation != null && state.ownerId != null
                },
        )

        when {
            state.loading -> {
                LoadingIndicator(
                    Modifier
                        .weight(1f)
                        .fillMaxSize(),
                )
            }

            state.conversation == null || state.ownerId == null -> {
                ErrorState(
                    message = stringResource(R.string.chat_unavailable),
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxSize(),
                    onRetry = onRetryLoading,
                )
            }

            else -> {
                if (state.peerKeyChanged == true) {
                    ChatPeerKeyChangeBanner(
                        busy = state.acceptingPeerKeys,
                        failed = state.acceptPeerKeysFailed,
                        onAccept = { onAction(ChatAction.AcceptPeerKeyChange) },
                    )
                }

                ChatMessageList(
                    messages = messages,
                    ownerId = state.ownerId,
                    retrying = state.retrying,
                    onRetryMessage =
                        if (state.canSendWithPeerKeys) {
                            { onAction(ChatAction.RetryMessage(it)) }
                        } else {
                            null
                        },
                    modifier = Modifier.weight(1f),
                    onVisibleIncoming = onVisibleIncoming,
                )

                state.error?.let { error ->
                    ChatErrorBanner(error, onAction, onRetryLoading)
                }

                ComposerBar(
                    text = state.draft,
                    onTextChange = { onAction(ChatAction.DraftChanged(it)) },
                    onSend = { onAction(ChatAction.Send) },
                    sendEnabled = !state.saving && state.canSendWithPeerKeys,
                )
            }
        }
    }
}

@Composable
private fun ChatHeader(
    displayName: String?,
    peerActivity: PeerChatActivity,
    onBack: () -> Unit,
    onOpenSafetyNumber: (() -> Unit)?,
) {
    val status =
        when {
            peerActivity.isTyping -> R.string.chat_peer_typing
            peerActivity.inChat -> R.string.chat_peer_online
            else -> null
        }

    Row(
        modifier = Modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.chat_back))
        }

        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                text = displayName ?: stringResource(R.string.chat_title),
                style = MaterialTheme.typography.titleLarge,
            )

            if (status != null) {
                Text(
                    text = stringResource(status),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (onOpenSafetyNumber != null) {
            TextButton(onClick = onOpenSafetyNumber) {
                Text(stringResource(R.string.chat_safety_number))
            }
        }
    }
}

@Composable
private fun ChatErrorBanner(
    error: ChatError,
    onAction: (ChatAction) -> Unit,
    onRetryLoading: () -> Unit,
) {
    val message =
        when (error) {
            ChatError.LOAD -> R.string.chat_unavailable
            ChatError.SEND -> R.string.chat_send_error
            ChatError.RETRY -> R.string.chat_retry_error
            ChatError.READ -> R.string.chat_read_error
        }
    val buttonLabel =
        when (error) {
            ChatError.LOAD, ChatError.READ -> R.string.chat_retry_read
            else -> R.string.chat_dismiss
        }

    Row(modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(
            stringResource(message),
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = {
            when (error) {
                ChatError.LOAD -> onRetryLoading()
                ChatError.READ -> onAction(ChatAction.MarkRead)
                else -> onAction(ChatAction.DismissError)
            }
        }) {
            Text(stringResource(buttonLabel))
        }
    }
}

/** Explains the sending block and calls [onAccept] after explicit confirmation. */
@Composable
internal fun ChatPeerKeyChangeBanner(
    busy: Boolean,
    failed: Boolean,
    onAccept: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(stringResource(R.string.chat_peer_keys_changed))

            if (failed) {
                Text(stringResource(R.string.chat_peer_keys_accept_failed))
            }

            TextButton(onClick = { confirming = true }, enabled = !busy) {
                Text(stringResource(R.string.chat_peer_keys_review))
            }
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.chat_peer_keys_confirm_title)) },
            text = { Text(stringResource(R.string.chat_peer_keys_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onAccept()
                    },
                ) {
                    Text(stringResource(R.string.chat_peer_keys_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(stringResource(R.string.chat_peer_keys_cancel))
                }
            },
        )
    }
}
