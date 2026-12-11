package com.iamasaw.privacy.sync.push

import android.content.Context
import androidx.core.content.edit
import com.iamasaw.privacy.core.model.MessageId
import com.iamasaw.privacy.core.model.UserId
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PushDeviceState
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val preferences =
            context.getSharedPreferences("push_device_state", Context.MODE_PRIVATE)

        @Synchronized
        fun registeredOwner(): UserId? =
            preferences
                .getString(
                    REGISTERED_OWNER,
                    null,
                )?.let { UserId(it) }

        @Synchronized
        fun rememberRegistration(owner: UserId) {
            if (owner != registeredOwner()) {
                preferences.edit {
                    putString(REGISTERED_OWNER, owner.value)
                    remove(HANDLED_IDS)
                }
            }
        }

        @Synchronized
        fun wasHandled(
            owner: UserId,
            messageId: MessageId,
        ): Boolean =
            owner == registeredOwner() && preferences
                .getString(
                    HANDLED_IDS,
                    null,
                )?.split(", ")
                ?.contains(messageId.value) ?: false

        @Synchronized
        fun rememberHandled(
            owner: UserId,
            messageId: MessageId,
        ) {
            if (owner != registeredOwner()) return

            val handledMessages =
                preferences
                    .getString(
                        HANDLED_IDS,
                        "",
                    )?.split(", ")
                    ?.filterNot { it.isEmpty() }
                    ?.toMutableList()

            handledMessages?.removeAll { it == messageId.value }
            handledMessages?.add(messageId.value)

            preferences.edit {
                putString(
                    HANDLED_IDS,
                    handledMessages?.takeLast(MAX_HANDLED_IDS)?.joinToString(", "),
                )
            }
        }

        private companion object {
            const val REGISTERED_OWNER = "registered_owner"
            const val HANDLED_IDS = "handled_ids"
            const val MAX_HANDLED_IDS = 100
        }
    }
