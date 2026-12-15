package com.iamasaw.privacy.core.data.repository.defaults

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.mapper.runCatchingApp
import com.iamasaw.privacy.core.data.mapper.toContactEntity
import com.iamasaw.privacy.core.data.mapper.toUser
import com.iamasaw.privacy.core.data.repository.ContactRepository
import com.iamasaw.privacy.core.database.dao.ContactDao
import com.iamasaw.privacy.core.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores device contacts in Room and exposes them as [User] profiles. */
@Singleton
class DefaultContactRepository
    @Inject
    constructor(
        private val contactDao: ContactDao,
    ) : ContactRepository {
        /** Observes Room contact rows and maps each list to [User] profiles. */
        override fun observeAll(): Flow<List<User>> =
            contactDao.observeAll().map { contacts ->
                contacts.map { it.toUser() }
            }

        /** Inserts or updates the Room contract row for [user]. */
        override suspend fun saveContact(user: User): AppResult<Unit> =
            runCatchingApp {
                contactDao.upsert(user.toContactEntity())
            }
    }
