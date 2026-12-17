package com.iamasaw.privacy.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.UserId

/**
 * Returns Presence and typing activity for [peerId] in the chat shown by [viewModel].
 *
 * Starts collecting once [ownerId] and [peerId] are known and the chat is resumed. Clears the
 * activity when collection stops or the chat identity changes.
 */
@Composable
internal fun rememberPeerActivity(
    viewModel: ChatViewModel,
    ownerId: UserId?,
    peerId: UserId?,
): PeerChatActivity {
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    return key(viewModel, lifecycle, ownerId, peerId) {
        val peerActivity by produceState(initialValue = PeerChatActivity()) {
            if (ownerId == null || peerId == null) return@produceState

            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    viewModel.observePeerActivity(ownerId, peerId).collect { activity ->
                        value = activity
                    }
                } finally {
                    value = PeerChatActivity()
                }
            }
        }

        peerActivity
    }
}
