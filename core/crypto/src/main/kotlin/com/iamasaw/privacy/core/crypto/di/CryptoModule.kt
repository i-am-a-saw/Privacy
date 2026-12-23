package com.iamasaw.privacy.core.crypto.di

import com.iamasaw.privacy.core.crypto.body.MessageBodyCodec
import com.iamasaw.privacy.core.crypto.cipher.CipherRegistry
import com.iamasaw.privacy.core.crypto.cipher.NoOpCipher
import com.iamasaw.privacy.core.crypto.keys.wrapping.AndroidKeystoreKeyWrapper
import com.iamasaw.privacy.core.crypto.keys.wrapping.KeyWrapper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Provides the message body codec and cipher registry, and Android Keystore key wrapper. */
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

    /** Provides the shared [KeyWrapper] backed by Android Keystore. */
    @Provides
    @Singleton
    fun provideKeyWrapper(): KeyWrapper = AndroidKeystoreKeyWrapper()
}
