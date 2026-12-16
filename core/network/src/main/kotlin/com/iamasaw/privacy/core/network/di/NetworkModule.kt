package com.iamasaw.privacy.core.network.di

import com.iamasaw.privacy.core.network.auth.AuthRemoteDataSource
import com.iamasaw.privacy.core.network.auth.SupabaseAuthRemoteDataSource
import com.iamasaw.privacy.core.network.conversation.ConversationRemoteDataSource
import com.iamasaw.privacy.core.network.conversation.SupabaseConversationRemoteDataSource
import com.iamasaw.privacy.core.network.message.MessageRemoteDataSource
import com.iamasaw.privacy.core.network.message.SupabaseMessageRemoteDataSource
import com.iamasaw.privacy.core.network.profile.ProfileRemoteDataSource
import com.iamasaw.privacy.core.network.profile.SupabaseProfileRemoteDataSource
import com.iamasaw.privacy.core.network.receipt.ReceiptRemoteDataSource
import com.iamasaw.privacy.core.network.receipt.SupabaseReceiptRemoteDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Connects the app's remote data source interfaces to their Supabase implementations in Hilt. */
@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {
    /** Binds [impl] to handle phone sign-in, session state, and sign-out. */
    @Binds
    abstract fun bindAuthRemoteDataSource(impl: SupabaseAuthRemoteDataSource): AuthRemoteDataSource

    /** Binds [impl] to create and look up profiles on the server. */
    @Binds
    abstract fun bindProfileRemoteDataSource(impl: SupabaseProfileRemoteDataSource): ProfileRemoteDataSource

    /** Binds [impl] to open direct chats and fetch the account's conversations. */
    @Binds
    abstract fun bindConversations(impl: SupabaseConversationRemoteDataSource): ConversationRemoteDataSource

    /** Binds [impl] to send messages and fetch pages of inbox history. */
    @Binds
    abstract fun bindMessages(impl: SupabaseMessageRemoteDataSource): MessageRemoteDataSource

    /** Binds [impl] to send delivery and read receipts and fetch their current server state. */
    @Binds
    abstract fun bindReceipt(impl: SupabaseReceiptRemoteDataSource): ReceiptRemoteDataSource
}
