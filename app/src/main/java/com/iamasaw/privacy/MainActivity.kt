package com.iamasaw.privacy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iamasaw.privacy.core.designsystem.theme.MessengerTheme
import com.iamasaw.privacy.core.notifications.NotificationTap
import com.iamasaw.privacy.ui.MessengerApp
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID

private const val PENDING_NOTIFICATION_ID = "pending_startup_notification_id"

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()
    private var gateViewModel by mutableStateOf<AppViewModel?>(null)
    private var pendingNotificationConversationId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        pendingNotificationConversationId = savedInstanceState?.getString(PENDING_NOTIFICATION_ID)
        if (savedInstanceState == null) {
            handleNotificationIntent(intent)
        }

        enableEdgeToEdge()

        setContent {
            val viewModel = gateViewModel
            val appState = viewModel?.appState?.collectAsStateWithLifecycle()?.value ?: AppState.Loading
            val startupError = viewModel?.startupError?.collectAsStateWithLifecycle()?.value
            val notificationConversationId =
                viewModel?.notificationConversationId?.collectAsStateWithLifecycle()?.value

            MessengerTheme {
                MessengerApp(
                    appState = appState,
                    startupError = startupError,
                    onRetry = { viewModel?.refreshProfile() },
                    notificationConversationId = notificationConversationId,
                    consumeNotificationBackStack = { viewModel?.consumeNotificationBackStack(it) },
                )
            }
        }

        window.decorView.doOnPreDraw { decorView ->
            decorView.post {
                if (!isFinishing && !isDestroyed) {
                    attachGateViewModel()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PENDING_NOTIFICATION_ID, pendingNotificationConversationId)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    /** Starts the app gate after the launch UI has had a chance to draw. */
    private fun attachGateViewModel() {
        val viewModel = appViewModel
        pendingNotificationConversationId?.let(viewModel::requestNotificationChat)
        pendingNotificationConversationId = null
        gateViewModel = viewModel
    }

    private fun handleNotificationIntent(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return

        val rawId = intent.getStringExtra(NotificationTap.EXTRA_CONVERSATION_ID) ?: return

        val id =
            runCatching {
                UUID.fromString(rawId).toString()
            }.getOrNull()

        if (id != null && rawId.equals(id, ignoreCase = true)) {
            val viewModel = gateViewModel
            if (viewModel == null) {
                pendingNotificationConversationId = id
            } else {
                viewModel.requestNotificationChat(id)
            }
        }
    }
}
