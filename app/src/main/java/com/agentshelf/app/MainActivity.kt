package com.agentshelf.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agentshelf.app.data.AppShellStore
import com.agentshelf.app.data.MiniAppStore
import com.agentshelf.app.data.OllamaMiniAppGenerator
import com.agentshelf.app.data.SharedPreferencesKeyValueStore
import com.agentshelf.app.ui.AgentShelfApp
import com.agentshelf.app.ui.AgentShelfViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = getSharedPreferences(MiniAppStore.PREFERENCES_NAME, MODE_PRIVATE)
        val keyValueStore = SharedPreferencesKeyValueStore(preferences)
        val store = MiniAppStore(keyValueStore)
        val shellStore = AppShellStore(keyValueStore)
        val schema = assets.open("catalog.json").bufferedReader().use { it.readText() }
        val generator = OllamaMiniAppGenerator(schema)
        setContent {
            val shelfViewModel: AgentShelfViewModel = viewModel(
                factory = AgentShelfViewModel.factory(store, shellStore, generator),
            )
            AgentShelfApp(shelfViewModel)
        }
    }
}
