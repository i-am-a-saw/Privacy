package com.iamasaw.privacy.feature.chatlist.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.navigation.AppNavKey
import com.iamasaw.privacy.feature.chatlist.ChatListRoute

fun EntryProviderScope<NavKey>.chatListEntries(
    onOpenConversation: (ConversationId) -> Unit,
    onManageContacts: () -> Unit,
) {
    entry<AppNavKey.Home> {
        ChatListRoute(
            onOpenConversation = onOpenConversation,
            onManageContacts = onManageContacts,
        )
    }
}
