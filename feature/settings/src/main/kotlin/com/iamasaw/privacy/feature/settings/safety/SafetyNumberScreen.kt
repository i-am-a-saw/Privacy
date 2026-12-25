package com.iamasaw.privacy.feature.settings.safety

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iamasaw.privacy.core.data.repository.SafetyNumberLookup
import com.iamasaw.privacy.core.model.SafetyNumber
import com.iamasaw.privacy.feature.settings.R

private const val DIGITS_PER_GROUP = 5
private const val GROUPS_PER_ROW = 4

/**
 * Connects the comparison and camera screens to the ViewModel for [conversationId].
 */
@Composable
fun SafetyNumberRoute(
    conversationId: String,
    onBack: () -> Unit,
    qrContent: @Composable (username: String, fingerprint: String) -> Unit,
    scanContent: @Composable (onScanned: (String, String) -> Unit) -> Unit,
    viewModel: SafetyNumberViewModel =
        hiltViewModel<SafetyNumberViewModel, SafetyNumberViewModel.Factory>(
            key = conversationId,
            creationCallback = { factory -> factory.create(conversationId) },
        ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var scanning by rememberSaveable(conversationId) { mutableStateOf(false) }

    BackHandler(enabled = scanning) {
        scanning = false
    }

    if (scanning) {
        Column(modifier = Modifier.fillMaxSize()) {
            TextButton(onClick = { scanning = false }, modifier = Modifier.padding(8.dp)) {
                Text(stringResource(R.string.safety_back_to_number))
            }

            Box(modifier = Modifier.weight(1f)) {
                scanContent { username, fingerprint ->
                    scanning = false
                    viewModel.verify(username, fingerprint)
                }
            }
        }
    } else {
        SafetyNumberScreen(
            state = state,
            onBack = onBack,
            onRetry = viewModel::load,
            onScan = { scanning = true },
            qrContent = qrContent,
        )
    }
}

/**
 * Shows the selected chat's comparison digits, QR code, and verification state.
 */
@Composable
internal fun SafetyNumberScreen(
    state: SafetyNumberUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onScan: () -> Unit,
    qrContent: @Composable (username: String, fingerprint: String) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(
                text = stringResource(R.string.privacy_back),
                modifier = Modifier.widthIn(min = ButtonDefaults.MinWidth),
                textAlign = TextAlign.Start,
            )
        }

        Text(
            text = stringResource(R.string.safety_title),
            style = MaterialTheme.typography.headlineMedium,
        )

        if (state.busy) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        when (val lookup = state.lookup) {
            is SafetyNumberLookup.Ready -> {
                SafetyNumberComparison(
                    lookup = lookup,
                    scanEnabled = !state.busy,
                    onScan = onScan,
                    qrContent = qrContent,
                )
            }

            SafetyNumberLookup.Missing -> {
                Text(stringResource(R.string.safety_keys_missing))
                TextButton(onClick = onRetry, enabled = !state.busy) {
                    Text(stringResource(R.string.safety_retry))
                }
            }

            SafetyNumberLookup.Changed -> {
                Text(stringResource(R.string.safety_keys_changed))
            }

            null -> {
                Unit
            }
        }

        state.error?.let { error ->
            val message =
                when (error) {
                    SafetyNumberError.LOAD -> R.string.safety_load_failed
                    SafetyNumberError.VERIFY -> R.string.safety_verify_failed
                    SafetyNumberError.MISMATCH -> R.string.safety_mismatch
                }

            Text(
                text = stringResource(message),
                color = MaterialTheme.colorScheme.error,
            )

            if (error == SafetyNumberError.LOAD) {
                TextButton(onClick = onRetry, enabled = !state.busy) {
                    Text(stringResource(R.string.safety_retry))
                }
            }
        }
    }

}

/**
 * Displays both ways to compare the usable safety number for [lookup].
 */
@Composable
private fun SafetyNumberComparison(
    lookup: SafetyNumberLookup.Ready,
    scanEnabled: Boolean,
    onScan: () -> Unit,
    qrContent: @Composable (username: String, fingerprint: String) -> Unit,
) {
    Text(
        text = lookup.peerName,
        style = MaterialTheme.typography.titleLarge,
    )
    Text(
        text = lookup.number.displayDigits(),
        style = MaterialTheme.typography.titleMedium,
        fontFamily = FontFamily.Monospace,
    )

    if (lookup.verified) {
        Text(stringResource(R.string.safety_verified))
    }

    Text(stringResource(R.string.safety_explanation))
    qrContent(lookup.ownerUsername, lookup.number.fingerprint)

    TextButton(onClick = onScan, enabled = scanEnabled) {
        Text(stringResource(R.string.safety_scan_peer))
    }
}

/** Groups the decimal safety number into rows for side-by-side comparison. */
private fun SafetyNumber.displayDigits(): String =
    digits
        .chunked(DIGITS_PER_GROUP)
        .chunked(GROUPS_PER_ROW)
        .joinToString("\n") { row -> row.joinToString(" ") }
