package com.iamasaw.privacy.core.common.di

import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.common.time.DefaultClock
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Installs the production [Clock] binding in Hilt's application component. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ClockModule {
    /** Uses [DefaultClock] wherever a [Clock] is injected. */
    @Binds
    abstract fun bindsClock(clock: DefaultClock): Clock
}
