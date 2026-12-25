package com.iamasaw.privacy.feature.chat.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.iamasaw.privacy.core.model.Message
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.ui.DayHeader
import com.iamasaw.privacy.core.ui.MessageBubble
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

@Composable
internal fun ChatMessageItem(
    message: Message,
    older: Message?,
    ownerId: UserId,
    retrying: Boolean,
    onRetry: (() -> Unit)?,
) {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val locale = configuration.locales[0]

    val timeFormat =
        remember(configuration) {
            DateFormat.getTimeFormat(context)
        }
    val dayFormat =
        remember(locale) {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        }

    val zone = ZoneId.systemDefault()
    val time = message.serverCreatedAt ?: message.localCreatedAt
    val day = time.atZone(zone).toLocalDate()
    val olderDay =
        older?.let {
            (it.serverCreatedAt ?: it.localCreatedAt).atZone(zone).toLocalDate()
        }

    Column {
        if (day != olderDay) DayHeader(day.format(dayFormat))

        MessageBubble(
            message = message,
            isOutgoing = message.senderId == ownerId,
            timeLabel = timeFormat.format(Date.from(time)),
            onRetry = if (retrying) null else onRetry,
        )
    }
}
