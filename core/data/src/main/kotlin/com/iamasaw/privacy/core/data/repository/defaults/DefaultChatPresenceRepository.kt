package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.data.repository.ChatPresenceRepository
import com.iamasaw.privacy.core.data.repository.PrivacySettingsRepository
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.PeerChatActivity
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.realtime.ChatPresenceConnection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject
import javax.inject.Singleton

/** Applies the local sharing choices to the private chat activity connection. */
@Singleton
class DefaultChatPresenceRepository
    @Inject
    internal constructor(
        private val connection: ChatPresenceConnection,
        private val privacy: PrivacySettingsRepository,
    ) : ChatPresenceRepository {
        /**
         * Observes [peer] and shares [owner]'s activity according to the current settings.
         *
         * A Presence change rejoins the channel so the previous tracked state is removed.
         * A typing change starts or stops forwarding [typingEdits] on the existing session.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observePeer(
            conversationId: ConversationId,
            owner: UserId,
            peer: UserId,
            typingEdits: Flow<Unit>,
        ): Flow<PeerChatActivity> {
            val allowedEdits =
                privacy.settings
                    .map { it.shareTyping }
                    .distinctUntilChanged()
                    .flatMapLatest { allowed -> if (allowed) typingEdits else emptyFlow() }
                    .buffer(0)

            return privacy.settings
                .map { it.sharePresence }
                .distinctUntilChanged()
                .flatMapLatest { publishPresence ->
                    connection
                        .observePeer(
                            conversationId.value,
                            owner.value,
                            peer.value,
                            allowedEdits,
                            publishPresence,
                        ).onStart { emit(PeerChatActivity()) }
                }
        }
    }
