package com.agentshelf.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agentshelf.app.data.AppShellStore
import com.agentshelf.app.data.MiniAppStore
import com.agentshelf.app.data.NewsRepository
import com.agentshelf.app.data.OllamaMiniAppGenerator
import com.agentshelf.app.data.ReminderScheduler
import com.agentshelf.app.data.SharedPreferencesKeyValueStore
import com.agentshelf.app.ui.AgentShelfApp
import com.agentshelf.app.ui.AgentShelfViewModel

class MainActivity : ComponentActivity() {
    private val notificationAppId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        notificationAppId.value = intent.getStringExtra(EXTRA_OPEN_APP_ID)
        intent.removeExtra(EXTRA_OPEN_APP_ID)
        val preferences = getSharedPreferences(MiniAppStore.PREFERENCES_NAME, MODE_PRIVATE)
        val keyValueStore = SharedPreferencesKeyValueStore(preferences)
        val store = MiniAppStore(keyValueStore)
        val shellStore = AppShellStore(keyValueStore)
        val newsRepository = NewsRepository(keyValueStore)
        val reminderScheduler = ReminderScheduler(applicationContext, keyValueStore)
        val schema = assets.open("catalog.json").bufferedReader().use { it.readText() }
        val generator = OllamaMiniAppGenerator(schema)
        setContent {
            val shelfViewModel: AgentShelfViewModel = viewModel(
                factory = AgentShelfViewModel.factory(
                    store = store,
                    shellStore = shellStore,
                    generator = generator,
                    newsRepository = newsRepository,
                    reminderScheduler = reminderScheduler,
                ),
            )
            val appIdToOpen by notificationAppId
            LaunchedEffect(appIdToOpen) {
                if (appIdToOpen != null) {
                    shelfViewModel.openFromNotification(appIdToOpen.orEmpty())
                    notificationAppId.value = null
                }
            }
            AgentShelfApp(shelfViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationAppId.value = intent.getStringExtra(EXTRA_OPEN_APP_ID)
        intent.removeExtra(EXTRA_OPEN_APP_ID)
    }

    companion object {
        const val EXTRA_OPEN_APP_ID = "open.app.id"
    }
}
