package com.iamasaw.privacy.core.network.device

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

class SupabaseDeviceRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) {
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
