package com.iamasaw.privacy.core.network.device

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/**
 * Registers this installation with Supabase so the server can deliver push notifications to the
 * signed-in account.
 */
class SupabaseDeviceRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) {
        /**
         * Sends this installation's Firebase Cloud Messaging [token] to the server. The server
         * updates the account's push registration to use that token.
         */
        suspend fun register(token: String) {
            client.postgrest.rpc(
                function = "register_device",
                parameters =
                    buildJsonObject {
                        put("fcm_token", token)
                    },
            )
        }
    }
