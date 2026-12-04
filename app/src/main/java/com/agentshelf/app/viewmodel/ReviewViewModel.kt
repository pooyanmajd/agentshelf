package com.agentshelf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agentshelf.app.data.AgentShelfRepository
import com.agentshelf.app.model.ReviewsSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReviewUiState(
    val reviews: ReviewsSnapshot = ReviewsSnapshot(),
    val reviewingId: String? = null,
    val feedback: String = "",
    val message: String? = null,
)

class ReviewViewModel(private val repository: AgentShelfRepository) : ViewModel() {
    private val reviewing = MutableStateFlow<String?>(null)
    private val feedback = MutableStateFlow("")
    private val message = MutableStateFlow<String?>(null)
    val uiState = combine(repository.reviews, reviewing, feedback, message) { reviews, reviewing, feedback, message ->
        ReviewUiState(reviews, reviewing, feedback, message)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    init { viewModelScope.launch { repository.refreshReviews() } }

    fun updateFeedback(value: String) { feedback.value = value }
    fun review(id: String, decision: String) {
        if (reviewing.value != null) return
        viewModelScope.launch {
            reviewing.value = id
            try {
                repository.review(id, decision, feedback.value.trim())
                    .onSuccess {
                        message.value = when (decision) {
                            "approve" -> "Approved and published to the catalog."
                            "reject" -> "Rejected with feedback."
                            else -> "Changes requested."
                        }
                        feedback.value = ""
                    }
                    .onFailure { message.value = it.message ?: "Review failed" }
            } finally {
                reviewing.value = null
            }
        }
    }
    fun refresh() { viewModelScope.launch { repository.refreshReviews() } }
    fun clearMessage() { message.value = null }
}
