package com.iamasaw.privacy.core.network.identity

import com.iamasaw.privacy.core.network.dto.IdentityKeyInsertDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import javax.inject.Inject

/** Publishes the signed-in account's public identity key to Supabase. */
class IdentityKeyRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) {
        /** Inserts or replaces the current account's public [keys] as one row. */
        suspend fun publish(keys: IdentityKeyInsertDto) {
            check(client.auth.currentUserOrNull()?.id == keys.userId) {
                "Identity publication requires the matching signed-in account"
            }

            client.postgrest["identity_keys"].upsert(keys) {
                onConflict = "user_id"
            }
        }
    }
