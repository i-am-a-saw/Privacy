package com.iamasaw.privacy.core.network.message

import com.iamasaw.privacy.core.network.dto.MessageCursorDto
import com.iamasaw.privacy.core.network.dto.MessageDto
import com.iamasaw.privacy.core.network.dto.MessageInsertDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** Saves outgoing messages in Supabase and fetches messages after the inbox sync cursor. */
class SupabaseMessageRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) : MessageRemoteDataSource {
        /**
         * Inserts [message] using its existing ID. If a previous attempt already saved that ID,
         * fetches the existing row so the caller can finish processing the send.
         */
        override suspend fun insert(message: MessageInsertDto): MessageDto {
            val inserted =
                client.postgrest["messages"]
                    .upsert(message) {
                        onConflict = "id"
                        ignoreDuplicates = true
                        select()
                    }.decodeSingleOrNull<MessageDto>()

            return inserted ?: client.postgrest["messages"]
                .select {
                    filter {
                        eq("id", message.id)
                    }
                }.decodeSingle<MessageDto>()
        }

        /**
         * Passes [cursor]'s server timestamp and message ID to the inbox fetch function. Accepts a
         * [pageSize] from 1 to 200 and returns the resulting page in server order.
         */
        override suspend fun fetchSince(
            cursor: MessageCursorDto?,
            pageSize: Int,
        ): List<MessageDto> {
            require(pageSize in 1..MAX_PAGE_SIZE) {
                "Page size must be in 1 and $MAX_PAGE_SIZE"
            }

            return client.postgrest
                .rpc(
                    function = "fetch_messages_since",
                    parameters =
                        buildJsonObject {
                            put("after_created_at", cursor?.createdAt)
                            put("after_id", cursor?.id)
                            put("page_size", pageSize)
                        },
                ).decodeList<MessageDto>()
        }

        /** Holds the largest page size accepted by the inbox fetch function. */
        private companion object {
            const val MAX_PAGE_SIZE = 200
        }
    }
