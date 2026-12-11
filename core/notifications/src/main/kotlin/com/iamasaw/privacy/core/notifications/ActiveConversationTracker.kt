package com.iamasaw.privacy.core.notifications

import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.UserId
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ActiveConversationTracker
    @Inject
    constructor() {
        private data class ActiveChat(
            val owner: UserId,
            val conversationId: ConversationId,
        )

        private val active = AtomicReference<ActiveChat?>(null)

        fun activate(
            owner: UserId,
            conversationId: ConversationId,
        ): () -> Unit {
            val chat =
                ActiveChat(
                    owner,
                    conversationId,
                )

            active.set(chat)

            return {
                active.compareAndSet(
                    chat,
                    null,
                )
            }
        }

        fun isActive(
            owner: UserId,
            conversationId: ConversationId,
        ): Boolean = active.get() == ActiveChat(owner, conversationId)
    }
