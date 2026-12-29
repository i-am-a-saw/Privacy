package com.iamasaw.privacy

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.iamasaw.privacy.core.notifications.NotificationChannels
import com.iamasaw.privacy.sync.SyncCoordinator
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltAndroidApp
class MessengerApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var syncCoordinator: Lazy<SyncCoordinator>

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.register(this)
        startupScope.launch {
            val coordinator = syncCoordinator.get()
            withContext(Dispatchers.Main.immediate) {
                coordinator.start()
            }
        }
    }
}
