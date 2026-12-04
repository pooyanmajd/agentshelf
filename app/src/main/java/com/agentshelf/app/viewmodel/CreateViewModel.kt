package com.agentshelf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agentshelf.app.data.AgentShelfRepository
import com.agentshelf.app.model.RequestsSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CreateUiState(
    val requests: RequestsSnapshot = RequestsSnapshot(),
    val brief: String = "",
    val category: String = "",
    val isSubmitting: Boolean = false,
    val message: String? = null,
)

class CreateViewModel(private val repository: AgentShelfRepository) : ViewModel() {
    private val brief = MutableStateFlow("")
    private val category = MutableStateFlow("")
    private val submitting = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    val uiState = combine(repository.requests, brief, category, submitting, message) {
            requests, brief, category, submitting, message ->
        CreateUiState(
            requests = requests,
            brief = brief,
            category = category,
            isSubmitting = submitting,
            message = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CreateUiState())

    init { viewModelScope.launch { repository.refreshRequests() } }

    fun updateBrief(value: String) { brief.value = value.take(1000) }
    fun updateCategory(value: String) { category.value = value }
    fun create() {
        if (brief.value.isBlank() || submitting.value) return
        viewModelScope.launch {
            submitting.value = true
            repository.createRequest(brief.value.trim(), category.value.trim().ifBlank { null })
                .onSuccess {
                    brief.value = ""
                    message.value = "Request queued. A publisher can claim it now."
                }
                .onFailure { message.value = it.message ?: "Could not create request" }
            submitting.value = false
        }
    }
    fun cancel(id: String) {
        viewModelScope.launch {
            repository.cancelRequest(id)
                .onSuccess { message.value = "Request cancelled." }
                .onFailure { message.value = it.message ?: "Could not cancel request" }
        }
    }
    fun clearMessage() { message.value = null }
    fun refresh() { viewModelScope.launch { repository.refreshRequests() } }
}
