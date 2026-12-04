package com.agentshelf.app

import com.agentshelf.app.model.CatalogRelease
import com.agentshelf.app.model.CatalogSnapshot
import com.agentshelf.app.viewmodel.DiscoverUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscoverUiStateTest {
    private val notes = CatalogRelease(
        "rel_1", "com.example.notes", 1, "1.0", "Quick notes", "a", "b", "now",
        "Private notes", "Productivity",
    )
    private val timer = notes.copy(
        id = "rel_2", packageName = "com.example.timer", category = "Utilities", brief = "Focus timer",
    )

    @Test
    fun filtersBySearchAndCategory() {
        val state = DiscoverUiState(CatalogSnapshot(releases = listOf(notes, timer)), query = "focus", category = "Utilities")
        assertEquals(listOf(timer), state.visibleReleases)
    }

    @Test
    fun exposesDistinctSortedCategories() {
        val state = DiscoverUiState(CatalogSnapshot(releases = listOf(timer, notes)))
        assertEquals(listOf("Productivity", "Utilities"), state.categories)
    }
}
