package com.agentshelf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agentshelf.app.data.AgentShelfRepository
import com.agentshelf.app.model.CatalogRelease
import com.agentshelf.app.model.CatalogSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val catalog: CatalogSnapshot = CatalogSnapshot(),
    val query: String = "",
    val category: String? = null,
) {
    val categories: List<String> = catalog.releases.mapNotNull { it.category }.distinct().sorted()
    val visibleReleases: List<CatalogRelease> = catalog.releases.filter { release ->
        (query.isBlank() || listOf(release.brief, release.packageName, release.releaseNotes)
            .any { it.contains(query, ignoreCase = true) }) &&
            (category == null || release.category == category)
    }
}

class DiscoverViewModel(private val repository: AgentShelfRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    private val category = MutableStateFlow<String?>(null)
    val uiState = combine(repository.catalog, query, category) { catalog, query, category ->
        DiscoverUiState(catalog, query, category)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    init {
        viewModelScope.launch { repository.refreshCatalog() }
    }

    fun updateQuery(value: String) { query.value = value }
    fun selectCategory(value: String?) { category.value = value }
    fun refresh() { viewModelScope.launch { repository.refreshCatalog() } }
}
