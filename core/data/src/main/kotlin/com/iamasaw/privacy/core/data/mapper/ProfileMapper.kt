package com.iamasaw.privacy.core.data.mapper

import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.ProfileDto

/** Converts a server profile to a [User], using the username when the display name is absent. */
fun ProfileDto.toUser(): User =
    User(
        id = UserId(id),
        username = username,
        displayName = displayName ?: username,
        avatarPath = avatarPath,
    )
