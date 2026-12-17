package com.iamasaw.privacy.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.iamasaw.privacy.core.model.UserId

/**
 * Returns whether [peerId] is present in the chat shown by [viewModel].
 *
 * Collects Presence once [ownerId] and [peerId] are known and the chat is resumed.
 * Resets to `false` when collection stops or the conversation or account changes.
 */
@Composable
internal fun rememberPeerInChat(
    viewModel: ChatViewModel,
    ownerId: UserId?,
    peerId: UserId?,
): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    return key(viewModel, lifecycle, ownerId, peerId) {
        val peerInChat by produceState(initialValue = false) {
            if (ownerId == null || peerId == null) return@produceState

            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    viewModel.observePeerPresence(ownerId, peerId).collect { present ->
                        value = present
                    }
                } finally {
                    value = false
                }
            }
        }

        peerInChat
    }
}
