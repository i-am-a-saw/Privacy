package com.iamasaw.privacy.core.network.realtime

import android.util.Log
import com.iamasaw.privacy.core.model.PeerChatActivity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Exchanges Presence and typing activity on the private channel for the open chat.
 *
 * Serializes chat sessions so the previous channel finishes cleanup before a new session joins.
 */
@Singleton
class ChatPresenceConnection
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) {
        private val sessionMutex = Mutex()

        /**
         * Observes activity from [peerId] in [conversationId] while collected.
         *
         * Tracks [ownerId] if [publishPresence] is enabled and broadcasts throttled [typingEdits].
         * Clears activity on failure and closes the channel when collection stops.
         */
        fun observePeer(
            conversationId: String,
            ownerId: String,
            peerId: String,
            typingEdits: Flow<Unit>,
            publishPresence: Boolean,
        ): Flow<PeerChatActivity> =
            flow {
                sessionMutex.withLock {
                    client.auth.awaitInitialization()

                    emitAll(
                        chatSession(conversationId, ownerId, peerId, typingEdits, publishPresence)
                            .retryWhen { cause, attempt ->
                                if (cause !is IOException) return@retryWhen false

                                emit(PeerChatActivity())
                                delay(reconnectDelayMillis(attempt).milliseconds)
                                true
                            },
                    )
                }
            }.catch {
                Log.w(TAG, "Chat presence stopped")
                emit(PeerChatActivity())
            }.distinctUntilChanged()

        /**
         * Observes [peerId] and relays [typingEdits] through one private chat channel.
         *
         * Registers both callbacks before joining. Publishes local Presence only when
         * [publishPresence] is enabled.
         */
        @OptIn(SupabaseInternal::class)
        private fun chatSession(
            conversationId: String,
            ownerId: String,
            peerId: String,
            typingEdits: Flow<Unit>,
            publishPresence: Boolean,
        ): Flow<PeerChatActivity> =
            channelFlow {
                if (client.auth.currentUserOrNull()?.id != ownerId) return@channelFlow

                val channel =
                    client.channel("chat:$conversationId") {
                        isPrivate = true
                        presence {
                            key = UUID.randomUUID().toString()
                        }
                    }

                val peerKeys = mutableSetOf<String>()
                val peerInChat = MutableStateFlow(false)
                val receivedTyping = Channel<Unit>(Channel.CONFLATED)

                val presenceCallbackId =
                    channel.callbackManager.addPresenceCallback { change ->
                        peerKeys.removeAll(change.leaves.keys)

                        change.joins.forEach { (key, presence) ->
                            val userId = (presence.state[USER_ID_FIELD] as? JsonPrimitive)?.contentOrNull

                            if (userId == peerId) {
                                peerKeys.add(key)
                            } else {
                                peerKeys.remove(key)
                            }
                        }

                        peerInChat.value = peerKeys.isNotEmpty()
                    }

                val typingCallbackId =
                    channel.callbackManager.addBroadcastCallback(TYPING_EVENT) { payload ->
                        val userId = (payload[USER_ID_FIELD] as? JsonPrimitive)?.contentOrNull
                        if (userId == peerId) {
                            receivedTyping.trySend(Unit)
                        }
                    }

                val activityCollector =
                    launch {
                        combine(peerInChat, receivedTyping.receiveAsFlow().typingVisibility()) { present, typing ->
                            PeerChatActivity(inChat = present, isTyping = typing)
                        }.collect { send(it) }
                    }

                try {
                    joinAndTrack(channel, ownerId, publishPresence)
                    coroutineScope {
                        launch {
                            typingEdits.throttleTyping().collect {
                                broadcastTyping(channel, ownerId)
                            }
                        }
                        awaitDisconnect(channel)
                    }
                } finally {
                    activityCollector.cancel()
                    channel.callbackManager.removeCallbackById(presenceCallbackId)
                    channel.callbackManager.removeCallbackById(typingCallbackId)
                    receivedTyping.cancel()
                    closeChannel(channel)
                }
            }

        /**
         * Joins [channel] and tracks [ownerId] if [publishPresence] is enabled.
         *
         * @throws IOException if joining and optional Presence publishing exceed the timeout.
         */
        private suspend fun joinAndTrack(
            channel: RealtimeChannel,
            ownerId: String,
            publishPresence: Boolean,
        ) {
            val joined =
                withTimeoutOrNull(JOIN_TIMEOUT_MILLIS.milliseconds) {
                    channel.subscribe(blockUntilSubscribed = true)
                    if (publishPresence) {
                        channel.track(
                            buildJsonObject {
                                put(USER_ID_FIELD, ownerId)
                            },
                        )
                    }
                    true
                } ?: false

            if (!joined) throw IOException("Chat presence join timed out")
        }

        /** Broadcasts a typing signal for [ownerId] while [channel] is subscribed. */
        private suspend fun broadcastTyping(
            channel: RealtimeChannel,
            ownerId: String,
        ) {
            if (channel.status.value != RealtimeChannel.Status.SUBSCRIBED ||
                client.realtime.status.value != Realtime.Status.CONNECTED
            ) {
                return
            }

            channel.broadcast(
                event = TYPING_EVENT,
                message =
                    buildJsonObject {
                        put(USER_ID_FIELD, ownerId)
                    },
            )
        }

        /**
         * Waits until [channel] or its WebSocket disconnects.
         *
         * @throws IOException when the connection drops, so the observer can retry.
         */
        private suspend fun awaitDisconnect(channel: RealtimeChannel) {
            combine(client.realtime.status, channel.status) { socket, subscription ->
                socket == Realtime.Status.CONNECTED && subscription == RealtimeChannel.Status.SUBSCRIBED
            }.first { connected -> !connected }

            throw IOException("Chat presence disconnected")
        }

        /**
         * Removes [channel] from the Realtime client, including when collection was cancelled.
         *
         * Sends a leave request for a join that is still in progress on a connected socket.
         */
        private suspend fun closeChannel(channel: RealtimeChannel) {
            withContext(NonCancellable) {
                try {
                    if (channel.status.value == RealtimeChannel.Status.SUBSCRIBING &&
                        client.realtime.status.value == Realtime.Status.CONNECTED
                    ) {
                        withTimeoutOrNull(CLEANUP_TIMEOUT_MILLIS.milliseconds) {
                            channel.unsubscribe()
                        }
                    }
                } finally {
                    withTimeoutOrNull(CLEANUP_TIMEOUT_MILLIS.milliseconds) {
                        client.realtime.removeChannel(channel)
                    }
                }
            }
        }

        /** Defines the chat event name, payload field, and connection timeouts. */
        private companion object {
            const val TAG = "ChatPresenceConnection"
            const val USER_ID_FIELD = "user_id"
            const val TYPING_EVENT = "typing"
            const val JOIN_TIMEOUT_MILLIS = 15_000L
            const val CLEANUP_TIMEOUT_MILLIS = 5_000L
        }
    }
