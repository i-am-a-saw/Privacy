package com.iamasaw.privacy.core.network.profile

import com.iamasaw.privacy.core.network.dto.ProfileDto
import com.iamasaw.privacy.core.network.dto.ProfileInsertDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

/** Reads and creates profiles in Supabase. Uses a server function for exact username lookups. */
class SupabaseProfileRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) : ProfileRemoteDataSource {
        /**
         * Uses the signed-in account's ID to insert a profile with [username], [displayName], and
         * [avatarPath]. Returns the row saved by Supabase.
         */
        override suspend fun createProfile(
            username: String,
            displayName: String?,
            avatarPath: String?,
        ): ProfileDto {
            val userId =
                checkNotNull(client.auth.currentUserOrNull()?.id) {
                    "No authenticated user"
                }

            return client.postgrest["profiles"]
                .insert(ProfileInsertDto(userId, username, displayName, avatarPath)) {
                    select()
                }.decodeSingle<ProfileDto>()
        }

        /** Calls the username lookup function with [username] and decodes its matching profile when present. */
        override suspend fun findByUsername(username: String): ProfileDto? =
            client.postgrest
                .rpc(
                    function = "find_profile_by_username",
                    parameters =
                        buildJsonObject {
                            put("lookup_username", username)
                        },
                ).decodeSingleOrNull<ProfileDto>()

        /**
         * Queries the profiles table for the current account's ID. Returns null when the account has
         * yet to create a profile.
         */
        override suspend fun fetchOwnProfile(): ProfileDto? {
            val userId =
                checkNotNull(client.auth.currentUserOrNull()?.id) {
                    "No authenticated user"
                }

            return client.postgrest["profiles"]
                .select {
                    filter { eq("id", userId) }
                }.decodeSingleOrNull<ProfileDto>()
        }
    }
