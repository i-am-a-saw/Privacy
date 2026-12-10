package com.iamasaw.privacy.ui

import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.iamasaw.privacy.R

private const val NOTIFICATION_PROMPT_PREFS = "notification_permission_prompt"
private const val NOTIFICATION_OFFER_SHOWN = "offer_shown"

@Composable
internal fun rememberNotificationPermissionOffer(): () -> Unit {
    val context = LocalContext.current
    val prefs =
        context.applicationContext.getSharedPreferences(
            NOTIFICATION_PROMPT_PREFS,
            Context.MODE_PRIVATE,
        )
    var showOffer by rememberSaveable { mutableStateOf(false) }

    val launcher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission(), onResult = {})

    if (showOffer) {
        NotificationPermissionOfferDialog(onEnable = {
            showOffer = false
            if (needsNotificationPermission(context)) {
                launcher.launch(POST_NOTIFICATIONS)
            }
        }, onDismiss = {
            showOffer = false
        })
    }

    return {
        if (needsNotificationPermission(context) &&
            !prefs.getBoolean(
                NOTIFICATION_OFFER_SHOWN,
                false,
            )
        ) {
            prefs.edit { putBoolean(NOTIFICATION_OFFER_SHOWN, true) }
            showOffer = true
        }
    }
}

private fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
        context,
        POST_NOTIFICATIONS,
    ) != PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationPermissionOfferDialog(
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier,
    ) {
        Surface(
            modifier =
                Modifier
                    .wrapContentWidth()
                    .wrapContentHeight(),
            shape = RoundedCornerShape(8.dp),
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.notification_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.notification_permission_message),
                    style = MaterialTheme.typography.bodyMedium,
                )

                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = onDismiss,
                    ) {
                        Text(
                            stringResource(R.string.notification_permission_later),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    TextButton(
                        onClick = onEnable,
                    ) {
                        Text(
                            stringResource(R.string.notification_permission_continue),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}
