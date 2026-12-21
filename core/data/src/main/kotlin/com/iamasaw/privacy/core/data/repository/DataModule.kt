package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.data.repository.defaults.DefaultAuthRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultChatPresenceRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultContactRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultConversationRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultKeyRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultLocalDataRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultMessageRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultPrivacySettingsRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultProfileRepository
import com.iamasaw.privacy.core.data.repository.defaults.DefaultReceiptRepository
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Installs the app's repository bindings in Hilt's [SingletonComponent].
 * Declares the outbox scheduler optional so the sync module can supply it.
 * Binds repository interfaces and optional data-layer dependencies for the app
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    /** Binds [impl] as the [AuthRepository] for phone sign-in and session management. */
    @Binds
    abstract fun bindAuthRepository(impl: DefaultAuthRepository): AuthRepository

    /** Binds [impl] as the [ProfileRepository] for creating and looking up user profiles. */
    @Binds
    abstract fun bindProfileRepository(impl: DefaultProfileRepository): ProfileRepository

    /** Binds [impl] as the [ContactRepository] for contacts saved on this device. */
    @Binds
    abstract fun bindContactRepository(impl: DefaultContactRepository): ContactRepository

    /** Binds [impl] as the [LocalDataRepository] for account cleanup and sign-out recovery. */
    @Binds
    abstract fun bindLocalDataRepository(impl: DefaultLocalDataRepository): LocalDataRepository

    /** Binds [impl] as the [MessageRepository] for chat history, outgoing sends, and inbox sync. */
    @Binds
    abstract fun bindMessageRepository(impl: DefaultMessageRepository): MessageRepository

    /**
     * Declares the [OutboxScheduler] optional. The message repository receives it when
     * the sync module supplies a binding for background sending.
     */
    @BindsOptionalOf
    abstract fun optionalOutboxScheduler(): OutboxScheduler

    /** Binds [impl] as the [ConversationRepository] for chat summaries and direct chat creation. */
    @Binds
    abstract fun bindConversationRepository(impl: DefaultConversationRepository): ConversationRepository

    /** Binds [impl] as the [ReceiptRepository] for sending receipts and updating outgoing message status. */
    @Binds
    abstract fun bindReceiptRepository(impl: DefaultReceiptRepository): ReceiptRepository

    /** Binds chat Presence requests to the Realtime-backed repository. */
    @Binds
    abstract fun bindChatPresence(impl: DefaultChatPresenceRepository): ChatPresenceRepository

    /** Binds the DataStore-backed repository that supplies privacy choices. */
    @Binds
    abstract fun bindPrivacySettings(impl: DefaultPrivacySettingsRepository): PrivacySettingsRepository

    /** Binds [impl] to prepare and publish the signed-in account's identity keys. */
    @Binds
    abstract fun bindKeyRepository(impl: DefaultKeyRepository): KeyRepository
}
