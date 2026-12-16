package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A conversation returned by Supabase, with its ID, type, creator, creation time, and member rows. */
@Serializable
data class ConversationDto(
    val id: String,
    val type: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("created_by") val createdy: String,
    val members: List<ConversationMemberDto>,
)

/**
 * A member of a server conversation. [userId] identifies the member, and [profile] contains the
 * profile fields when available.
 */
@Serializable
data class ConversationMemberDto(
    @SerialName("user_id") val userId: String,
    val profile: ProfileDto?,
)
