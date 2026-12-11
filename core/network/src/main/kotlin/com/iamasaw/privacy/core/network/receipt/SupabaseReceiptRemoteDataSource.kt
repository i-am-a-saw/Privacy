package com.iamasaw.privacy.core.network.receipt

import com.iamasaw.privacy.core.network.dto.MessageReceiptDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

class SupabaseReceiptRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) : ReceiptRemoteDataSource {
        override suspend fun acknowledge(
            messageIds: List<String>,
            kind: String,
        ) {
            client.postgrest.rpc(
                function = "ack_messages",
                parameters =
                    buildJsonObject {
                        put("ids", JsonArray(messageIds.map { JsonPrimitive(it) }))
                        put("kind", kind)
                    },
            )
        }

        override suspend fun fetchForMessage(messageIds: List<String>): List<MessageReceiptDto> =
            if (messageIds.isEmpty()) {
                emptyList()
            } else {
                client.postgrest["message_receipts"]
                    .select {
                        filter {
                            isIn("message_id", messageIds)
                        }
                    }.decodeList<MessageReceiptDto>()
            }
    }
