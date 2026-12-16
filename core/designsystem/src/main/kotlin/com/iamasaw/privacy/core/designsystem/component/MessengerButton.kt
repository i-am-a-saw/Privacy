package com.iamasaw.privacy.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.iamasaw.privacy.core.designsystem.theme.MessengerTheme

/** Displays [text] on a Material button and calls [onClick] when tapped while [enabled]. */
@Composable
fun MessengerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(onClick = onClick, modifier = modifier, enabled = enabled) {
        Text(text)
    }
}

/** Previews the same button in the app's light and dark themes. */
@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MessengerButtonPreview() {
    MessengerTheme {
        MessengerButton(text = "Continue", onClick = {})
    }
}
