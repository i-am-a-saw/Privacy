package com.iamasaw.privacy.core.network.realtime

import android.util.Log
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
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
 * Publishes the signed-in user's Presence and observes the peer on a private chat channel.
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
         * Returns a cold flow that tracks [ownerId] in [conversationId] while collected.
         *
         * Emits whether [peerId] has at least one connection in the chat. Emits `false` on a
         * connection failure and retries I/O failures. Cancelling collection closes the channel.
         */
        fun observePeer(
            conversationId: String,
            ownerId: String,
            peerId: String,
        ): Flow<Boolean> =
            flow {
                sessionMutex.withLock {
                    client.auth.awaitInitialization()

                    emitAll(
                        presenceSession(conversationId, ownerId, peerId).retryWhen { cause, attempt ->
                            if (cause !is IOException) return@retryWhen false

                            emit(false)
                            delay(reconnectDelayMillis(attempt).milliseconds)
                            true
                        },
                    )
                }
            }.catch {
                Log.w(TAG, "Chat presence stopped")
                emit(false)
            }.distinctUntilChanged()

        /**
         * Runs one chat subscription and reports whether any of [peerId]'s connections are present.
         *
         * Registers the Presence callback before joining because Supabase Kotlin 3.2.2 uses
         * registered callbacks to decide whether to enable Presence in the join payload.
         */
        @OptIn(SupabaseInternal::class)
        private fun presenceSession(
            conversationId: String,
            ownerId: String,
            peerId: String,
        ): Flow<Boolean> =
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

                val callbackId =
                    channel.callbackManager.addPresenceCallback { change ->
                        peerKeys.removeAll(change.leaves.keys)

                        change.joins.forEach { (key, presence) ->
                            val userId = (presence.state[PRESENCE_USER_ID] as? JsonPrimitive)?.contentOrNull

                            if (userId == peerId) {
                                peerKeys.add(key)
                            } else {
                                peerKeys.remove(key)
                            }
                        }

                        trySend(peerKeys.isNotEmpty())
                    }

                try {
                    joinAndTrack(channel, ownerId)
                    awaitDisconnect(channel)
                } finally {
                    channel.callbackManager.removeCallbackById(callbackId)
                    closeChannel(channel)
                }
            }

        /**
         * Joins [channel] and publishes [ownerId] as this connection's Presence payload.
         *
         * @throws IOException if joining and publishing exceed the timeout.
         */
        private suspend fun joinAndTrack(
            channel: RealtimeChannel,
            ownerId: String,
        ) {
            val joined =
                withTimeoutOrNull(JOIN_TIMEOUT_MILLIS.milliseconds) {
                    channel.subscribe(blockUntilSubscribed = true)
                    channel.track(
                        buildJsonObject {
                            put(PRESENCE_USER_ID, ownerId)
                        },
                    )
                    true
                } ?: false

            if (!joined) throw IOException("Chat presence join timed out")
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

        /** Defines the Presence payload field and bounds the time spent joining or leaving. */
        private companion object {
            const val TAG = "ChatPresenceConnection"
            const val PRESENCE_USER_ID = "user_id"
            const val JOIN_TIMEOUT_MILLIS = 15_000L
            const val CLEANUP_TIMEOUT_MILLIS = 5_000L
        }
    }
