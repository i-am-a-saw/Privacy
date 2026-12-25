package com.iamasaw.privacy.feature.contacts

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iamasaw.privacy.feature.contacts.qr.QrRenderer
import kotlinx.coroutines.Dispatchers

/**
 * Holds the bitmap and loading state for a safety-number QR code.
 */
private data class SafetyQrImageState(
    val bitmap: Bitmap? = null,
    val loading: Boolean = true,
)

/**
 * Renders a version 2 QR code for [username] and the chat's [fingerprint].
 */
@Composable
fun SafetyNumberQrCode(
    username: String,
    fingerprint: String,
) {
    val renderer = remember { QrRenderer(Dispatchers.Default) }
    val state by produceState(SafetyQrImageState(), username, fingerprint) {
        value = SafetyQrImageState()
        value =
            SafetyQrImageState(
                bitmap = renderer.render(username, fingerprint),
                loading = false,
            )
    }

    val bitmap = state.bitmap
    when {
        bitmap != null -> {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.contacts_safety_qr_description, username),
                modifier =
                    Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f),
            )
        }

        state.loading -> {
            Text(stringResource(R.string.contacts_loading))
        }

        else -> {
            Text(
                text = stringResource(R.string.contacts_safety_qr_render_failed),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
