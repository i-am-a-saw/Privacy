package com.iamasaw.privacy.core.notifications

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Notification
import android.app.PendingIntent
import android.app.PendingIntent.FLAG_IMMUTABLE
import android.app.PendingIntent.FLAG_UPDATE_CURRENT
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import com.iamasaw.privacy.core.model.ConversationId
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class MessageNotifier
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        fun show(
            conversation: ConversationNotification,
            hideMessageContent: Boolean = true,
        ) {
            if (conversation.messages.isEmpty()) return
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val manager = NotificationManagerCompat.from(context)
            if (manager.areNotificationsEnabled()) {
                NotificationChannels.register(context)

                manager.notify(
                    "chat:${conversation.conversationId.value}",
                    CONVERSATION_NOTIFICATION_ID,
                    buildConversationNotification(conversation, hideMessageContent),
                )
                manager.notify(SUMMARY_NOTIFICATION_ID, buildSummaryNotification())
            }
        }

        internal fun buildConversationNotification(
            conversation: ConversationNotification,
            hideMessageContent: Boolean,
        ): Notification {
            val appName = context.getString(R.string.notifications_title)
            val genericText = context.getString(R.string.notifications_new_message)
            val sortedMessages = conversation.messages.sortedBy { it.sentAtEpochMillis }

            val previews =
                if (hideMessageContent) {
                    listOf(
                        NotificationMessage(
                            senderName = appName,
                            text = genericText,
                            sentAtEpochMillis = sortedMessages.last().sentAtEpochMillis,
                        ),
                    )
                } else {
                    sortedMessages.takeLast(MAX_PREVIEWS)
                }

            val latest = previews.last()
            val self = Person.Builder().setName(context.getString(R.string.notifications_you)).build()
            val style = NotificationCompat.MessagingStyle(self).setGroupConversation(false)

            for (preview in previews) {
                val sender = Person.Builder().setName(preview.senderName).build()
                style.addMessage(
                    NotificationCompat.MessagingStyle.Message(
                        preview.text,
                        preview.sentAtEpochMillis,
                        sender,
                    ),
                )
            }

            val contentIntent = createContentIntent(conversation.conversationId)

            return messageBuilder()
                .setContentTitle(latest.senderName)
                .setContentText(latest.text)
                .setWhen(latest.sentAtEpochMillis)
                .setStyle(style)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setGroup(GROUP_KEY)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(buildPublicVersion(genericText, contentIntent))
                .build()
        }

        internal fun buildSummaryNotification(): Notification {
            val appName = context.getString(R.string.notifications_title)
            val genericText = context.getString(R.string.notifications_summary)

            return messageBuilder()
                .setContentTitle(appName)
                .setContentText(genericText)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setGroup(GROUP_KEY)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(createContentIntent(null))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(buildPublicVersion(genericText, createContentIntent(null)))
                .build()
        }

        private fun buildPublicVersion(
            text: String,
            contentIntent: PendingIntent?,
        ): Notification =
            messageBuilder()
                .setContentTitle(context.getString(R.string.notifications_title))
                .setContentText(text)
                .setContentIntent(contentIntent)
                .setVisibility(VISIBILITY_PUBLIC)
                .build()

        private fun messageBuilder(): NotificationCompat.Builder =
            NotificationCompat
                .Builder(context, NotificationChannels.MESSAGES)
                .setSmallIcon(R.drawable.ic_notification_message)

        private fun createContentIntent(conversationId: ConversationId?): PendingIntent? {
            val launcherIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null

            val intent =
                if (conversationId == null) {
                    launcherIntent
                } else {
                    NotificationTap.chatIntent(launcherIntent, conversationId)
                }

            return PendingIntent.getActivity(
                context,
                0,
                intent,
                FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE,
            )
        }

        private companion object {
            const val GROUP_KEY = "com.iamasaw.privacy.notifications.MESSAGES"
            const val MAX_PREVIEWS = 5
            const val CONVERSATION_NOTIFICATION_ID = 1
            const val SUMMARY_NOTIFICATION_ID = 2
        }
    }
