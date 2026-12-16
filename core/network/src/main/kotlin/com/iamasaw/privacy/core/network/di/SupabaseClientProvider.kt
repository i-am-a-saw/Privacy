package com.iamasaw.privacy.core.network.di

import com.iamasaw.privacy.core.network.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import javax.inject.Singleton

/** Registers the shared Supabase client used by the app's remote data sources. */
@Module
@InstallIn(SingletonComponent::class)
object SupabaseClientProvider {
    /**
     * Creates the shared client with the URL and publishable key for the current build flavor.
     * Requires both values and configures Auth, PostgREST, Realtime, Storage, and Functions.
     */
    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient {
        val url = BuildConfig.SUPABASE_URL
        val key = BuildConfig.SUPABASE_PUBLISHABLE_KEY

        require(url.isNotBlank()) { "Supabase URL is not configured" }
        require(key.isNotBlank()) { "Supabase publishable key is not configured" }

        return createSupabaseClient(
            supabaseUrl = url,
            supabaseKey = key,
        ) {
            install(Auth) {
                enableLifecycleCallbacks = false
            }
            install(Postgrest)
            install(Realtime)
            install(Storage)
            install(Functions)
        }
    }
}
