package com.iamasaw.privacy.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iamasaw.privacy.core.model.PrivacyOption
import com.iamasaw.privacy.core.model.PrivacySettings

/** Collects stored choices from [viewModel] and forwards switch changes for saving. */
@Composable
fun PrivacySettingsRoute(
    onBack: () -> Unit,
    viewModel: PrivacySettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()

    PrivacySettingsScreen(
        settings,
        saving,
        saveFailed,
        viewModel::set,
        onBack,
    )
}

@Composable
internal fun PrivacySettingsScreen(
    settings: PrivacySettings?,
    saving: Boolean,
    saveFailed: Boolean,
    onChange: (PrivacyOption, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.privacy_back))
        }

        Text(
            text = stringResource(R.string.privacy_title),
            style = MaterialTheme.typography.headlineMedium,
        )

        if (saveFailed) {
            Text(
                text = stringResource(R.string.privacy_save_failed),
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (settings == null) {
            CircularProgressIndicator()
        } else {
            PrivacySwitch(
                title = stringResource(R.string.privacy_read_receipts),
                description = stringResource(R.string.privacy_read_receipts_description),
                checked = settings.shareReadReceipts,
                enabled = !saving,
                onChange = { onChange(PrivacyOption.READ_RECEIPTS, it) },
            )
            PrivacySwitch(
                title = stringResource(R.string.privacy_typing),
                description = stringResource(R.string.privacy_typing_description),
                checked = settings.shareTyping,
                enabled = !saving,
                onChange = { onChange(PrivacyOption.TYPING, it) },
            )
            PrivacySwitch(
                title = stringResource(R.string.privacy_presence),
                description = stringResource(R.string.privacy_presence_description),
                checked = settings.sharePresence,
                enabled = !saving,
                onChange = { onChange(PrivacyOption.PRESENCE, it) },
            )
            PrivacySwitch(
                title = stringResource(R.string.privacy_previews),
                description = stringResource(R.string.privacy_previews_description),
                checked = settings.showNotificationPreviews,
                enabled = !saving,
                onChange = { onChange(PrivacyOption.NOTIFICATION_PREVIEWS, it) },
            )
        }
    }
}

/** Makes the label and visual switch a single toggle target. */
@Composable
private fun PrivacySwitch(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onChange,
                ).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }

        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
        )
    }
}
