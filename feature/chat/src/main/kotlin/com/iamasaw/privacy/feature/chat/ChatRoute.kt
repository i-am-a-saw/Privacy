package com.iamasaw.privacy.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.iamasaw.privacy.core.navigation.AppNavKey.ChatKey

@Composable
fun ChatRoute(
    key: ChatKey,
    onBack: () -> Unit,
    onOpenSafetyNumber: () -> Unit,
    viewModel: ChatViewModel =
        hiltViewModel<ChatViewModel, ChatViewModel.Factory>(
            key = key.conversationId,
            creationCallback = { factory -> factory.create(key) },
        ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val messages = viewModel.messages.collectAsLazyPagingItems()
    val owner = LocalLifecycleOwner.current
    val newestId =
        messages.itemSnapshotList.items
            .firstOrNull()
            ?.id

    val ownerId = state.ownerId
    val peerActivity = rememberPeerActivity(viewModel, ownerId, state.conversation?.peer?.id)

    if (ownerId != null && state.conversation != null) {
        LifecycleResumeEffect(ownerId, key.conversationId, lifecycleOwner = owner) {
            val release = viewModel.activateConversation(ownerId)
            onPauseOrDispose { release() }
        }
    }

    LaunchedEffect(viewModel, owner, state.conversation?.unreadCount, newestId) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.onAction(ChatAction.MarkRead)
        }
    }

    ChatScreen(
        state = state,
        messages = messages,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenSafetyNumber = onOpenSafetyNumber,
        onRetryLoading = {
            viewModel.onAction(ChatAction.RetryLoading)
            messages.retry()
        },
        onVisibleIncoming = viewModel::queueVisibleReads,
        peerActivity = peerActivity,
    )
}
