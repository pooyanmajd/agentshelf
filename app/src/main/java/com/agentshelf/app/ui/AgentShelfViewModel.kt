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
import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.MiniAppRevisionSummary
import com.agentshelf.app.model.SavedMiniApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

data class RevisionPreview(
    val appId: String,
    val baseRawDefinition: String,
    val rawDefinition: String,
    val definition: MiniAppDefinition,
    val originControlIds: List<List<String?>>,
    val instruction: String,
)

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
    val editInstruction: String = "",
    val isEditDialogOpen: Boolean = false,
    val isEditing: Boolean = false,
    val isApplyingEdit: Boolean = false,
    val editPreview: RevisionPreview? = null,
    val editError: String? = null,
    val revisionHistory: List<MiniAppRevisionSummary> = emptyList(),
    val showRevisionHistory: Boolean = false,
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
    private var editJob: Job? = null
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
        clearEditState()
        if (uiState.session == SessionKind.NONE) {
            pendingNotificationAppId = appId
        } else {
            uiState = uiState.copy(selectedAppId = appId, destination = HostDestination.READER, error = null)
        }
    }

    fun signOut() {
        generation?.cancel()
        clearEditState()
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
            clearEditState()
            uiState = uiState.copy(destination = HostDestination.SHELF, selectedAppId = null, error = null)
        }
    }

    fun openCreate() {
        if (uiState.session != SessionKind.NONE) {
            clearEditState()
            uiState = uiState.copy(destination = HostDestination.CREATE, selectedAppId = null, error = null)
        }
    }

    fun openSettings() {
        if (uiState.session != SessionKind.NONE) {
            clearEditState()
            uiState = uiState.copy(destination = HostDestination.SETTINGS, selectedAppId = null, error = null)
        }
    }

    fun selectApp(id: String) {
        if (uiState.apps.any { it.id == id }) {
            clearEditState()
            uiState = uiState.copy(selectedAppId = id, destination = HostDestination.READER, error = null)
        }
    }

    fun closeApp() {
        clearEditState()
        uiState = uiState.copy(selectedAppId = null, destination = HostDestination.SHELF)
    }

    fun navigateBack() {
        when {
            uiState.showRevisionHistory -> closeRevisionHistory()
            uiState.isEditDialogOpen && !uiState.isApplyingEdit -> cancelEdit()
            uiState.isEditDialogOpen -> Unit
            uiState.destination == HostDestination.READER -> closeApp()
            uiState.destination == HostDestination.CREATE ||
                uiState.destination == HostDestination.SETTINGS -> openShelf()
            else -> Unit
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
                val saved = withContext(Dispatchers.IO) { store.saveApp(id, generated.rawDefinition, brief) }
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

    fun openEditWithAi() {
        if (selectedApp == null) return
        editJob?.cancel()
        uiState = uiState.copy(
            isEditDialogOpen = true,
            editInstruction = "",
            isEditing = false,
            isApplyingEdit = false,
            editPreview = null,
            editError = null,
        )
    }

    fun updateEditInstruction(instruction: String) {
        uiState = uiState.copy(editInstruction = instruction.take(MiniAppStore.MAX_INSTRUCTION_LENGTH))
    }

    fun requestEdit() {
        if (uiState.isEditing || uiState.isApplyingEdit) return
        val app = selectedApp ?: return
        val instruction = uiState.editInstruction.trim()
        val modelName = uiState.modelName.trim()
        if (instruction.isEmpty()) {
            uiState = uiState.copy(editError = "Describe what to add, remove or reorganize.")
            return
        }
        if (modelName.isEmpty()) {
            uiState = uiState.copy(editError = "Choose a local Ollama model in Settings first.")
            return
        }

        uiState = uiState.copy(isEditing = true, editPreview = null, editError = null)
        editJob = viewModelScope.launch {
            try {
                val generated = withContext(Dispatchers.IO) {
                    generator.revise(app.rawDefinition, app.controlIds, instruction, modelName)
                }
                val current = selectedApp
                if (current == null || current.id != app.id || current.rawDefinition != app.rawDefinition) {
                    uiState = uiState.copy(
                        isEditing = false,
                        editPreview = null,
                        editError = "This mini app changed while the edit was being prepared. Review it again.",
                    )
                } else {
                    uiState = uiState.copy(
                        isEditing = false,
                        editPreview = RevisionPreview(
                            appId = app.id,
                            baseRawDefinition = app.rawDefinition,
                            rawDefinition = generated.rawDefinition,
                            definition = generated.definition,
                            originControlIds = generated.originControlIds,
                            instruction = instruction,
                        ),
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                uiState = uiState.copy(isEditing = false, editError = friendlyError(error))
            }
        }
    }

    fun applyEditPreview() {
        val preview = uiState.editPreview ?: return
        if (uiState.isApplyingEdit) return
        val current = selectedApp
        if (current == null || current.id != preview.appId || current.rawDefinition != preview.baseRawDefinition) {
            uiState = uiState.copy(
                editPreview = null,
                editError = "This mini app changed before the preview was applied. Review it again.",
            )
            return
        }
        uiState = uiState.copy(isApplyingEdit = true, editError = null)
        editJob = viewModelScope.launch {
            try {
                val saved = withContext(Dispatchers.IO) {
                    store.applyRevision(
                        appId = preview.appId,
                        expectedRawDefinition = preview.baseRawDefinition,
                        rawDefinition = preview.rawDefinition,
                        instruction = preview.instruction,
                        originControlIds = preview.originControlIds,
                    )
                }
                cancelRemindersThatNoLongerMatch(current, saved)
                val history = withContext(Dispatchers.IO) { store.revisionHistorySummaries(saved.id) }
                uiState = uiState.copy(
                    apps = uiState.apps.map { app -> if (app.id == saved.id) saved else app }
                        .sortedBy { app -> app.definition.title.lowercase() },
                    selectedAppId = saved.id,
                    revisionHistory = history,
                    isEditDialogOpen = false,
                    isEditing = false,
                    isApplyingEdit = false,
                    editInstruction = "",
                    editPreview = null,
                    editError = null,
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                val conflict = error.message.orEmpty().contains("changed", ignoreCase = true)
                uiState = uiState.copy(
                    isApplyingEdit = false,
                    editPreview = if (conflict) null else uiState.editPreview,
                    editError = error.message ?: "Couldn’t apply these changes.",
                )
            }
        }
    }

    fun discardEditPreview() {
        uiState = uiState.copy(editPreview = null, editError = null)
    }

    fun cancelEdit() {
        if (uiState.isApplyingEdit) return
        editJob?.cancel()
        editJob = null
        uiState = uiState.copy(
            isEditDialogOpen = false,
            isEditing = false,
            isApplyingEdit = false,
            editInstruction = "",
            editPreview = null,
            editError = null,
        )
    }

    fun openRevisionHistory() {
        val app = selectedApp ?: return
        uiState = uiState.copy(showRevisionHistory = true)
        viewModelScope.launch {
            val history = withContext(Dispatchers.IO) { store.revisionHistorySummaries(app.id) }
            if (selectedApp?.id == app.id && uiState.showRevisionHistory) {
                uiState = uiState.copy(revisionHistory = history)
            }
        }
    }

    fun closeRevisionHistory() {
        uiState = uiState.copy(showRevisionHistory = false)
    }

    fun readValue(appId: String, screenIndex: Int, componentIndex: Int, controlId: String): String? {
        return store.readValue(appId, screenIndex, componentIndex, controlId)
    }

    fun writeValue(appId: String, controlId: String, value: String) {
        runCatching {
            store.writeValue(appId, controlId, value)
        }.onFailure { error ->
            uiState = uiState.copy(error = error.message ?: "Couldn’t save that value.")
        }
    }

    private fun clearEditState() {
        editJob?.cancel()
        editJob = null
        uiState = uiState.copy(
            isEditDialogOpen = false,
            isEditing = false,
            isApplyingEdit = false,
            editInstruction = "",
            editPreview = null,
            editError = null,
            showRevisionHistory = false,
        )
    }

    private fun cancelRemindersThatNoLongerMatch(old: SavedMiniApp, new: SavedMiniApp) {
        for (screenIndex in old.definition.screens.indices) {
            val screen = old.definition.screens[screenIndex]
            for (componentIndex in screen.components.indices) {
                val component = screen.components[componentIndex]
                if (component.type != ComponentType.REMINDER) continue
                val newComponent = new.definition.screens.getOrNull(screenIndex)
                    ?.components
                    ?.getOrNull(componentIndex)
                val sameReminder = newComponent?.type == ComponentType.REMINDER &&
                    old.controlId(screenIndex, componentIndex) == new.controlId(screenIndex, componentIndex)
                if (!sameReminder) {
                    runCatching {
                        reminderScheduler.cancel(old.id, screenIndex, componentIndex)
                    }
                }
            }
        }
    }

    private fun friendlyError(error: Exception): String {
        return when (error) {
            is MiniAppGenerationException -> error.message ?: "Couldn’t generate this mini app."
            else -> error.message?.takeIf { it.isNotBlank() }
                ?: "Couldn’t generate this mini app. Retry with the local Ollama service running."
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
