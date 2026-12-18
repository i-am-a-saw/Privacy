package com.iamasaw.privacy.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.data.repository.PrivacySettingsRepository
import com.iamasaw.privacy.core.model.PrivacyOption
import com.iamasaw.privacy.core.model.PrivacySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Observes stored privacy choices and saves one switch change at a time. */
@HiltViewModel
class PrivacySettingsViewModel
    @Inject
    constructor(
        private val repository: PrivacySettingsRepository,
    ) : ViewModel() {
        val settings: StateFlow<PrivacySettings?> =
            repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        private val mutableSaving = MutableStateFlow(false)
        val saving = mutableSaving.asStateFlow()

        private val mutableSaveFailed = MutableStateFlow(false)
        val saveFailed = mutableSaveFailed.asStateFlow()

        /** Saves [enabled] for [option] and exposes a failure if the write cannot finish. */
        fun set(
            option: PrivacyOption,
            enabled: Boolean,
        ) {
            if (!mutableSaving.compareAndSet(expect = false, update = true)) return

            mutableSaveFailed.value = false
            viewModelScope.launch {
                try {
                    mutableSaveFailed.value = repository.set(option, enabled) is AppResult.Failure
                } finally {
                    mutableSaving.value = false
                }
            }
        }
    }
