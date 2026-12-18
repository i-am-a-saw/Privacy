package com.iamasaw.privacy.core.data.repository

import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.model.PrivacyOption
import com.iamasaw.privacy.core.model.PrivacySettings
import kotlinx.coroutines.flow.Flow

/** Reads and updates privacy choices for the current account on this installation. */
interface PrivacySettingsRepository {
    /** Observes the effective privacy choices used by the UI and background work. */
    val settings: Flow<PrivacySettings>

    /** Persists [enabled] for [option] and applies any associated account cleanup. */
    suspend fun set(
        option: PrivacyOption,
        enabled: Boolean,
    ): AppResult<Unit>
}
