package com.agentshelf.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.agentshelf.app.data.AppearancePreference
import com.agentshelf.app.data.AppShellStore
import com.agentshelf.app.data.MiniAppGenerationException
import com.agentshelf.app.data.MiniAppGenerator
import com.agentshelf.app.data.MiniAppStore
import com.agentshelf.app.data.NewsRepository
import com.agentshelf.app.data.ReminderScheduler
import com.agentshelf.app.data.SessionKind
import com.agentshelf.app.model.SavedMiniApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class HostDestination {
    WELCOME,
    SHELF,
    CREATE,
    READER,
    SETTINGS,
}

data class ShelfUiState(
    val apps: List<SavedMiniApp> = emptyList(),
    val selectedAppId: String? = null,
    val brief: String = "",
    val modelName: String = MiniAppStore.DEFAULT_MODEL,
    val isGenerating: Boolean = false,
    val error: String? = null,
    val session: SessionKind = SessionKind.NONE,
    val appearance: AppearancePreference = AppearancePreference.SYSTEM,
    val destination: HostDestination = HostDestination.WELCOME,
) {
    internal fun withGeneratedApp(app: SavedMiniApp): ShelfUiState {
        val openReader = destination == HostDestination.CREATE
        return copy(
            apps = (apps + app).sortedBy { it.definition.title.lowercase() },
            selectedAppId = if (openReader) app.id else selectedAppId,
            destination = if (openReader) HostDestination.READER else destination,
            brief = "",
            isGenerating = false,
        )
    }
}

class AgentShelfViewModel(
    private val store: MiniAppStore,
    private val shellStore: AppShellStore,
    private val generator: MiniAppGenerator,
    val newsRepository: NewsRepository,
    val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    private var generation: Job? = null
    private var pendingNotificationAppId: String? = null

    var uiState by mutableStateOf(
        run {
            val session = shellStore.session()
            ShelfUiState(
                apps = store.loadApps(),
                modelName = store.modelName(),
                session = session,
                appearance = shellStore.appearance(),
                destination = if (session == SessionKind.NONE) HostDestination.WELCOME else HostDestination.SHELF,
            )
        },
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
                .onFailure { error ->
                    uiState = uiState.copy(error = error.message ?: "Couldn’t save the model name.")
                }
        }
    }

    fun setAppearance(appearance: AppearancePreference) {
        shellStore.saveAppearance(appearance)
        uiState = uiState.copy(appearance = appearance)
    }

    fun continueAsGuest() {
        completeSignIn(SessionKind.GUEST)
    }

    fun completeDeviceSignIn() {
        completeSignIn(SessionKind.DEVICE)
    }

    private fun completeSignIn(session: SessionKind) {
        val pendingAppId = pendingNotificationAppId?.takeIf { id -> uiState.apps.any { it.id == id } }
        pendingNotificationAppId = null
        shellStore.saveSession(session)
        uiState = uiState.copy(
            session = session,
            destination = if (pendingAppId == null) HostDestination.SHELF else HostDestination.READER,
            selectedAppId = pendingAppId,
            error = null,
        )
    }

    fun openFromNotification(appId: String) {
        if (uiState.apps.none { it.id == appId }) return
        if (uiState.session == SessionKind.NONE) {
            pendingNotificationAppId = appId
        } else {
            uiState = uiState.copy(selectedAppId = appId, destination = HostDestination.READER, error = null)
        }
    }

    fun signOut() {
        generation?.cancel()
        shellStore.saveSession(SessionKind.NONE)
        uiState = uiState.copy(
            session = SessionKind.NONE,
            isGenerating = false,
            destination = HostDestination.WELCOME,
            selectedAppId = null,
            brief = "",
            error = null,
        )
        pendingNotificationAppId = null
    }

    fun openShelf() {
        if (uiState.session != SessionKind.NONE) {
            uiState = uiState.copy(destination = HostDestination.SHELF, selectedAppId = null, error = null)
        }
    }

    fun openCreate() {
        if (uiState.session != SessionKind.NONE) {
            uiState = uiState.copy(destination = HostDestination.CREATE, selectedAppId = null, error = null)
        }
    }

    fun openSettings() {
        if (uiState.session != SessionKind.NONE) {
            uiState = uiState.copy(destination = HostDestination.SETTINGS, selectedAppId = null, error = null)
        }
    }

    fun selectApp(id: String) {
        if (uiState.apps.any { it.id == id }) {
            uiState = uiState.copy(selectedAppId = id, destination = HostDestination.READER, error = null)
        }
    }

    fun closeApp() {
        uiState = uiState.copy(selectedAppId = null, destination = HostDestination.SHELF)
    }

    fun navigateBack() {
        when (uiState.destination) {
            HostDestination.READER -> closeApp()
            HostDestination.CREATE,
            HostDestination.SETTINGS,
            -> openShelf()
            HostDestination.WELCOME,
            HostDestination.SHELF,
            -> Unit
        }
    }

    fun dismissError() {
        uiState = uiState.copy(error = null)
    }

    fun createMiniApp() {
        if (uiState.isGenerating || uiState.session == SessionKind.NONE) return
        val brief = uiState.brief.trim()
        val modelName = uiState.modelName.trim()
        if (brief.isEmpty()) {
            uiState = uiState.copy(error = "Describe what you want to build first.")
            return
        }
        if (modelName.isEmpty()) {
            uiState = uiState.copy(error = "Choose a local Ollama model in Settings first.")
            return
        }

        uiState = uiState.copy(isGenerating = true, error = null)
        generation = viewModelScope.launch {
            try {
                val generated = withContext(Dispatchers.IO) { generator.generate(brief, modelName) }
                val id = MiniAppStore.APP_PREFIX + UUID.randomUUID()
                val saved = withContext(Dispatchers.IO) { store.saveApp(id, generated.rawDefinition) }
                uiState = uiState.withGeneratedApp(saved)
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

        fun factory(
            store: MiniAppStore,
            shellStore: AppShellStore,
            generator: MiniAppGenerator,
            newsRepository: NewsRepository,
            reminderScheduler: ReminderScheduler,
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(AgentShelfViewModel::class.java))
                    return AgentShelfViewModel(
                        store,
                        shellStore,
                        generator,
                        newsRepository,
                        reminderScheduler,
                    ) as T
                }
            }
        }
    }
}
