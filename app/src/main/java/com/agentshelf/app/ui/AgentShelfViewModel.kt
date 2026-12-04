package com.agentshelf.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.agentshelf.app.data.MiniAppGenerationException
import com.agentshelf.app.data.MiniAppGenerator
import com.agentshelf.app.data.MiniAppStore
import com.agentshelf.app.model.SavedMiniApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ShelfUiState(
    val apps: List<SavedMiniApp> = emptyList(),
    val selectedAppId: String? = null,
    val brief: String = "",
    val modelName: String = MiniAppStore.DEFAULT_MODEL,
    val isGenerating: Boolean = false,
    val error: String? = null,
    val showModelSettings: Boolean = false,
)

class AgentShelfViewModel(
    private val store: MiniAppStore,
    private val generator: MiniAppGenerator,
) : ViewModel() {
    var uiState by mutableStateOf(
        ShelfUiState(
            apps = store.loadApps(),
            modelName = store.modelName(),
        ),
    )
        private set

    val selectedApp: SavedMiniApp?
        get() = uiState.selectedAppId?.let { id -> uiState.apps.firstOrNull { it.id == id } }

    fun updateBrief(brief: String) {
        uiState = uiState.copy(brief = brief.take(MAX_BRIEF_LENGTH))
    }

    fun updateModelName(modelName: String) {
        val normalized = modelName.take(MAX_MODEL_LENGTH)
        uiState = uiState.copy(modelName = normalized)
        if (normalized.isNotBlank()) {
            runCatching { store.saveModelName(normalized) }
        }
    }

    fun toggleModelSettings() {
        uiState = uiState.copy(showModelSettings = !uiState.showModelSettings)
    }

    fun selectApp(id: String) {
        if (uiState.apps.any { it.id == id }) {
            uiState = uiState.copy(selectedAppId = id)
        }
    }

    fun closeApp() {
        uiState = uiState.copy(selectedAppId = null)
    }

    fun dismissError() {
        uiState = uiState.copy(error = null)
    }

    fun createMiniApp() {
        if (uiState.isGenerating) return
        val brief = uiState.brief.trim()
        val modelName = uiState.modelName.trim()
        if (brief.isEmpty()) {
            uiState = uiState.copy(error = "Describe what you want to build first.")
            return
        }
        if (modelName.isEmpty()) {
            uiState = uiState.copy(error = "Choose a local Ollama model first.", showModelSettings = true)
            return
        }

        uiState = uiState.copy(isGenerating = true, error = null)
        viewModelScope.launch {
            try {
                val generated = withContext(Dispatchers.IO) { generator.generate(brief, modelName) }
                val id = MiniAppStore.APP_PREFIX + UUID.randomUUID()
                withContext(Dispatchers.IO) { store.saveApp(id, generated.rawDefinition) }
                val apps = withContext(Dispatchers.IO) { store.loadApps() }
                uiState = uiState.copy(
                    apps = apps,
                    selectedAppId = id,
                    brief = "",
                    isGenerating = false,
                    error = null,
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                uiState = uiState.copy(
                    isGenerating = false,
                    error = friendlyError(error),
                )
            }
        }
    }

    fun readValue(appId: String, screenIndex: Int, componentIndex: Int): String? {
        return store.readValue(appId, screenIndex, componentIndex)
    }

    fun writeValue(appId: String, screenIndex: Int, componentIndex: Int, value: String) {
        runCatching {
            store.writeValue(appId, screenIndex, componentIndex, value)
        }.onFailure { error ->
            uiState = uiState.copy(error = error.message ?: "Couldn’t save that value.")
        }
    }

    private fun friendlyError(error: Exception): String {
        return when (error) {
            is MiniAppGenerationException -> error.message ?: "Couldn’t generate this mini app."
            else -> error.message?.takeIf { it.isNotBlank() }?.let { "Couldn’t create this mini app. $it" }
                ?: "Couldn’t create this mini app. Retry with the local Ollama service running."
        }
    }

    companion object {
        private const val MAX_BRIEF_LENGTH = 1_000
        private const val MAX_MODEL_LENGTH = 100

        fun factory(store: MiniAppStore, generator: MiniAppGenerator): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(AgentShelfViewModel::class.java))
                    return AgentShelfViewModel(store, generator) as T
                }
            }
        }
    }
}
