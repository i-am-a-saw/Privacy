package com.iamasaw.privacy.feature.chat.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.iamasaw.privacy.core.designsystem.component.ErrorState
import com.iamasaw.privacy.core.designsystem.component.LoadingIndicator
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.feature.chat.R
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce

@OptIn(FlowPreview::class)
@Composable
internal fun ChatMessageList(
    messages: LazyPagingItems<Message>,
    ownerId: UserId,
    retrying: Set<MessageId>,
    onRetryMessage: ((MessageId) -> Unit)?,
    onVisibleIncoming: suspend (UserId, Set<MessageId>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val reportVisible by rememberUpdatedState(onVisibleIncoming)
    val newest = messages.itemSnapshotList.items.firstOrNull()

    LaunchedEffect(listState, messages, ownerId, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow {
                visibleIncomingIds(listState.layoutInfo.visibleItemsInfo, messages, ownerId)
            }.debounce(READ_RECEIPT_DEBOUNCE_MS)
                .collect { ids ->
                    if (ids.isNotEmpty()) reportVisible(ownerId, ids)
                }
        }
    }

    LaunchedEffect(newest?.id) {
        if (
            newest != null &&
            (newest.senderId == ownerId || listState.firstVisibleItemIndex <= 1)
        ) {
            listState.scrollToItem(0)
        }
    }

    if (messages.itemCount == 0) {
        EmptyHistory(messages.loadState.refresh, modifier.fillMaxSize(), messages::retry)
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        reverseLayout = true,
    ) {
        items(
            count = messages.itemCount,
            key = messages.itemKey { "message:${it.id.value}" },
        ) { index ->
            val message = messages[index] ?: return@items
            val older =
                if (index + 1 < messages.itemCount) {
                    messages.peek(index + 1)
                } else {
                    null
                }

            ChatMessageItem(
                message = message,
                older = older,
                ownerId = ownerId,
                retrying = message.id in retrying,
                onRetry = onRetryMessage?.let { retry -> { retry(message.id) } },
            )
        }

        if (messages.loadState.append is LoadState.Loading) {
            item(key = "older-loading") {
                LoadingIndicator()
            }
        }

        if (
            messages.loadState.append is LoadState.Error ||
            messages.loadState.refresh is LoadState.Error
        ) {
            item(key = "history-error") {
                TextButton(onClick = messages::retry) {
                    Text(stringResource(R.string.chat_history_retry))
                }
            }
        }
    }
}

private const val READ_RECEIPT_DEBOUNCE_MS = 300L

private fun visibleIncomingIds(
    visibleItems: List<LazyListItemInfo>,
    messages: LazyPagingItems<Message>,
    ownerId: UserId,
): Set<MessageId> =
    visibleItems
        .mapNotNull { item ->
            val message = if (item.index in 0 until messages.itemCount) messages.peek(item.index) else null
            message
                ?.takeIf { it.senderId != ownerId && item.key == "message:${it.id.value}" }
                ?.id
        }.toSet()

@Composable
private fun EmptyHistory(
    state: LoadState,
    modifier: Modifier,
    onRetry: () -> Unit,
) {
    when (state) {
        is LoadState.Loading -> {
            LoadingIndicator(modifier.fillMaxSize())
        }

        is LoadState.Error -> {
            ErrorState(
                stringResource(R.string.chat_history_retry),
                modifier = modifier,
                onRetry = onRetry,
            )
        }

        else -> {
            Box(modifier, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.chat_empty))
            }
        }
    }
}
