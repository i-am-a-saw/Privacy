package com.iamasaw.privacy.feature.chat.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.iamasaw.privacy.core.navigation.AppNavKey.ChatKey
import com.iamasaw.privacy.feature.chat.ChatRoute

fun EntryProviderScope<NavKey>.chatEntries(
    onBack: (ChatKey) -> Unit,
    onOpenSafetyNumber: (ChatKey) -> Unit,
) {
    entry<ChatKey> { key ->
        ChatRoute(
            key = key,
            onBack = { onBack(key) },
            onOpenSafetyNumber = { onOpenSafetyNumber(key) },
        )
    }
}
