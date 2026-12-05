package com.iamasaw.privacy.feature.chat.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.iamasaw.privacy.core.designsystem.component.ErrorState
import com.iamasaw.privacy.core.designsystem.component.LoadingIndicator
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.feature.chat.R

@Composable
internal fun ChatMessageList(
    messages: LazyPagingItems<Message>,
    ownerId: UserId,
    retrying: Set<MessageId>,
    onRetryMessage: (MessageId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val newest = messages.itemSnapshotList.items.firstOrNull()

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
                onRetry = { onRetryMessage(message.id) },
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
