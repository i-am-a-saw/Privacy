package com.iamasaw.privacy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iamasaw.privacy.core.designsystem.theme.MessengerTheme
import com.iamasaw.privacy.core.notifications.NotificationTap
import com.iamasaw.privacy.ui.MessengerApp
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val viewModel = appViewModel

        if (savedInstanceState == null) {
            handleNotificationIntent(intent)
        }

        splashScreen.setKeepOnScreenCondition {
            viewModel.shouldKeepSplashScreen()
        }

        enableEdgeToEdge()

        setContent {
            val appState by viewModel.appState.collectAsStateWithLifecycle()
            val startUpError by viewModel.startupError.collectAsStateWithLifecycle()
            val notificationConversationId by viewModel.notificationConversationId.collectAsStateWithLifecycle()

            MessengerTheme {
                MessengerApp(
                    appState = appState,
                    startupError = startUpError,
                    onRetry = viewModel::refreshProfile,
                    notificationConversationId = notificationConversationId,
                    consumeNotificationBackStack = viewModel::consumeNotificationBackStack,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return

        val rawId = intent.getStringExtra(NotificationTap.EXTRA_CONVERSATION_ID) ?: return

        val id =
            runCatching {
                UUID.fromString(rawId).toString()
            }.getOrNull()

        if (id != null && rawId.equals(id, ignoreCase = true)) {
            appViewModel.requestNotificationChat(id)
        }
    }
}
