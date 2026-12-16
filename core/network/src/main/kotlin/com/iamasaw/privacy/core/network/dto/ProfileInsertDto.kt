package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The fields used to create a profile on the server. [id] is the authenticated account's ID. */
@Serializable
data class ProfileInsertDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String?,
    @SerialName("avatar_path") val avatarPath: String? = null,
)
