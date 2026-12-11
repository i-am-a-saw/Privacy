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

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {
    @Binds
    abstract fun bindAuthRemoteDataSource(impl: SupabaseAuthRemoteDataSource): AuthRemoteDataSource

    @Binds
    abstract fun bindProfileRemoteDataSource(impl: SupabaseProfileRemoteDataSource): ProfileRemoteDataSource

    @Binds
    abstract fun bindConversations(impl: SupabaseConversationRemoteDataSource): ConversationRemoteDataSource

    @Binds
    abstract fun bindMessages(impl: SupabaseMessageRemoteDataSource): MessageRemoteDataSource

    @Binds
    abstract fun bindReceipt(impl: SupabaseReceiptRemoteDataSource): ReceiptRemoteDataSource
}
