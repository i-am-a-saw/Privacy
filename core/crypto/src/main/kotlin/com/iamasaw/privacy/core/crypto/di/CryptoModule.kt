package com.iamasaw.privacy.core.crypto.di

import com.iamasaw.privacy.core.crypto.CipherRegistry
import com.iamasaw.privacy.core.crypto.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.NoOpCipher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Provides the message body codec and cipher registry through Hilt. */
@Module
@InstallIn(SingletonComponent::class)
object CryptoModule {
    /** Provides the shared [MessageBodyCodec] for encoding and decoding message bodies. */
    @Provides
    @Singleton
    fun bindMessageBodyCodec(): MessageBodyCodec = MessageBodyCodec()

    /** Provides the shared [CipherRegistry] with [NoOpCipher] as its only registration. */
    @Provides
    @Singleton
    fun bindCipherRegistry(): CipherRegistry =
        CipherRegistry(
            ciphers = listOf(NoOpCipher()),
        )
}
