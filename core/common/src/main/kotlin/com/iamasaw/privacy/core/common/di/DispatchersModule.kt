package com.iamasaw.privacy.core.common.di

import com.iamasaw.privacy.core.common.dispatcher.Dispatcher
import com.iamasaw.privacy.core.common.dispatcher.MessengerDispatchers
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Provides the app's qualified coroutine dispatchers for injection. */
@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {
    /** Provides [Dispatchers.IO] for blocking I/O. */
    @Provides
    @Dispatcher(MessengerDispatchers.IO)
    fun providesIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    /** Provides [Dispatchers.Default] for CPU-bound work. */
    @Provides
    @Dispatcher(MessengerDispatchers.DEFAULT)
    fun providesDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}
