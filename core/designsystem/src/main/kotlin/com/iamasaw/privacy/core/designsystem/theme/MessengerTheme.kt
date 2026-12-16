package com.iamasaw.privacy.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/** Material 3 light color scheme with the app's primary, secondary, and error colors. */
private val LightColors =
    lightColorScheme(
        primary = Teal40,
        secondary = Slate40,
        error = Red40,
    )

/** Material 3 dark color scheme with the app's primary, secondary, and error colors. */
private val DarkColors =
    darkColorScheme(
        primary = Teal80,
        secondary = Slate80,
        error = Red80,
    )

/**
 * Applies the app's Material 3 colors and typography to [content]. Follows
 * the device theme by default, and callers can override it with [darkTheme].
 */
@Composable
fun MessengerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MessengerTypography,
        content = content,
    )
}
