package com.iamasaw.privacy.core.model

/** A user profile with a unique username, a display name, and an optional avatar path. */
data class User(
    val id: UserId,
    val username: String,
    val displayName: String,
    val avatarPath: String?,
)
