package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.User
import kotlinx.coroutines.flow.Flow

/** Stores and observes contacts saved on this device. */
interface ContactRepository {
    /** Emits the saved contact list whenever it changes. */
    fun observeAll(): Flow<List<User>>

    /** Saves [user] as a contact or updated the existing contact with the same ID. */
    suspend fun saveContact(user: User): AppResult<Unit>
}
