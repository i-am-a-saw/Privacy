package com.iamasaw.privacy.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** A profile saved as a contact on this device. The remote [userId] is the primary key,
 * so saving the same user updates the existing contact. */
@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey
    @ColumnInfo(name = "user_id")
    val userId: String,
    val username: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "avatar_path")
    val avatarPath: String? = null,
)
