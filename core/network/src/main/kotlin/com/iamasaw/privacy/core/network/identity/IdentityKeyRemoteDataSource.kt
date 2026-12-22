package com.iamasaw.privacy.core.network.identity

import com.iamasaw.privacy.core.network.dto.IdentityKeyDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import javax.inject.Inject

/** Publishes the local account's public keys and reads peer keys visible to that account. */
class IdentityKeyRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) {
        /** Inserts or replaces the current account's public [keys] as one row. */
        suspend fun publish(keys: IdentityKeyDto) {
            check(client.auth.currentUserOrNull()?.id == keys.userId) {
                "Identity publication requires the matching signed-in account"
            }

            client.postgrest["identity_keys"].upsert(keys) {
                onConflict = "user_id"
            }
        }

        /** Reads the public key pair for [userId], or returns null when no row is visible to the caller. */
        suspend fun fetch(userId: String): IdentityKeyDto? =
            client.postgrest["identity_keys"]
                .select(columns = Columns.raw("user_id,agreement_key,signing_key,algorithm")) {
                    filter { eq("user_id", userId) }
                }.decodeSingleOrNull<IdentityKeyDto>()
    }
