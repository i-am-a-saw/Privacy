package com.iamasaw.privacy.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object NotificationChannels {
    const val MESSAGES = "messages"
    const val OTHER = "other"

    fun register(context: Context) {
        val notificationManager =
            context.getSystemService(NotificationManager::class.java) ?: return

        val messageChannel =
            NotificationChannel(
                MESSAGES,
                context.getString(R.string.notifications_channel_messages),
                NotificationManager.IMPORTANCE_HIGH,
            )

        val otherChannel =
            NotificationChannel(
                OTHER,
                context.getString(R.string.notifications_channel_other),
                NotificationManager.IMPORTANCE_DEFAULT,
            )

        notificationManager.createNotificationChannel(messageChannel)
        notificationManager.createNotificationChannel(otherChannel)
    }
}
