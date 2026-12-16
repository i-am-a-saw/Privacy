package com.iamasaw.privacy.core.network.auth

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

private const val SIGN_OUT_TIMEOUT_MILLIS = 5_000L

/** Uses Supabase Auth to request and verify phone codes and manage the session on this device. */
class SupabaseAuthRemoteDataSource
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) : AuthRemoteDataSource {
        /** Returns the Supabase client's stream of authentication status updates. */
        override val sessionStatus: StateFlow<SessionStatus>
            get() = client.auth.sessionStatus

        /**
         * Asks Supabase to send a one-time code to [phone]. Allows Supabase to create an account for
         * a new number.
         */
        override suspend fun requestCode(phone: String) {
            client.auth.signInWith(OTP) {
                this.phone = phone
                createUser = true
            }
        }

        /**
         * Submits [code] as the SMS verification token for [phone]. Supabase establishes the session
         * on success.
         */
        override suspend fun verifyCode(
            phone: String,
            code: String,
        ) {
            client.auth.verifyPhoneOtp(
                type = OtpType.Phone.SMS,
                phone = phone,
                token = code,
            )
        }

        /**
         * Waits for Auth to initialize, then attempts sign-out for this device with a five-second
         * timeout. Clears the saved session locally if the request succeeds, times out, or encounters
         * a network or REST error.
         */
        override suspend fun signOut() {
            client.auth.awaitInitialization()

            withTimeoutOrNull(SIGN_OUT_TIMEOUT_MILLIS.milliseconds) {
                try {
                    client.auth.signOut(SignOutScope.LOCAL)
                } catch (_: RestException) {
                    // Continue with local session cleanup.
                } catch (_: IOException) {
                    // Continue with local session cleanup.
                }
            }

            client.auth.clearSession()
        }
    }
