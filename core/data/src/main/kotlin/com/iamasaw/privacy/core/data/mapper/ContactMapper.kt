package com.iamasaw.privacy.core.data.mapper

import com.iamasaw.privacy.core.database.entity.ContactEntity
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId

/** Converts this user profile to a row for the device's contact list. */
fun User.toContactEntity(): ContactEntity =
    ContactEntity(
        userId = id.value,
        username = username,
        displayName = displayName,
        avatarPath = avatarPath,
    )

/** Restores a saved contact as a [User] with a typed ID. */
fun ContactEntity.toUser(): User =
    User(
        id = UserId(userId),
        username = username,
        displayName = displayName,
        avatarPath = avatarPath,
    )
