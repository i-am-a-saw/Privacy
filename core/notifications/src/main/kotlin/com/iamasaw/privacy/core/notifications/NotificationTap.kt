package com.iamasaw.privacy.core.notifications

import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
import android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
import android.net.Uri
import com.iamasaw.privacy.core.model.ConversationId

object NotificationTap {
    const val EXTRA_CONVERSATION_ID = "com.iamasaw.privacy.extra.CONVERSATION_ID"

    internal fun chatIntent(
        launcherIntent: Intent,
        conversationId: ConversationId,
    ): Intent =

        Intent(launcherIntent)
            .addFlags(FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP)
            .setData(
                Uri
                    .Builder()
                    .scheme("privacy")
                    .authority("notification")
                    .appendPath("chat")
                    .appendPath(conversationId.value)
                    .build(),
            ).putExtra(EXTRA_CONVERSATION_ID, conversationId.value)
}
