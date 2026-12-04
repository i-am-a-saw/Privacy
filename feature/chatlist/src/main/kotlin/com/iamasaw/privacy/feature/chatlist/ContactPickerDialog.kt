package com.iamasaw.privacy.feature.chatlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.iamasaw.privacy.core.common.error.AppError
import com.iamasaw.privacy.core.designsystem.component.ErrorState
import com.iamasaw.privacy.core.designsystem.component.LoadingIndicator
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.ui.Avatar

@Composable
internal fun ContactPickerDialog(
    state: ContactPickerUiState,
    onSelect: (UserId) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .padding(16.dp),
            ) {
                Text(
                    stringResource(R.string.chatlist_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                )

                when {
                    state.loading -> {
                        LoadingIndicator()
                    }

                    state.failed -> {
                        ErrorState(
                            message = stringResource(R.string.chatlist_picker_error),
                            onRetry = onRetry,
                        )
                    }

                    state.contacts.isEmpty() -> {
                        Text(stringResource(R.string.chatlist_picker_empty))
                    }

                    else -> {
                        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                            items(state.contacts, key = { it.id.value }) { user ->
                                ListItem(
                                    modifier =
                                        Modifier.clickable(
                                            enabled = state.startingUserId == null,
                                        ) {
                                            onSelect(user.id)
                                        },
                                    headlineContent = { Text(user.displayName) },
                                    supportingContent = { Text("@${user.username}") },
                                    leadingContent = { Avatar(user.displayName) },
                                )
                            }
                        }
                    }
                }

                if (state.startingUserId != null) {
                    Text(stringResource(R.string.chatlist_starting))
                }

                state.error?.let { error ->
                    Text(
                        stringResource(
                            if (error == AppError.NoNetwork) {
                                R.string.chatlist_start_offline
                            } else {
                                R.string.chatlist_start_error
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.chatlist_close))
                }
            }
        }
    }
}
