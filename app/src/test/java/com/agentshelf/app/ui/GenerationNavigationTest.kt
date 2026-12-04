package com.agentshelf.app.ui

import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.SavedMiniApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GenerationNavigationTest {
    private val generated = SavedMiniApp("app.new", "{}", MiniAppDefinition("New", emptyList()))

    @Test
    fun appliedEditUpdatesShelfWithoutInterruptingAnotherEditor() {
        val original = generated.copy(rawDefinition = "original")
        val preview = RevisionPreview(original.id, "original", "{}", generated.definition, emptyList(), "Update")
        val other = preview.copy(appId = "app.other")
        val state = ShelfUiState(apps = listOf(original), selectedAppId = other.appId,
            editPreview = other, isEditDialogOpen = true, editInstruction = "Keep typing")
        assertEquals(state.copy(apps = listOf(generated)), state.withAppliedRevision(generated, preview))
    }

    @Test
    fun opensGeneratedAppFromCreate() {
        val state = ShelfUiState(destination = HostDestination.CREATE, isGenerating = true)
            .withGeneratedApp(generated)
        assertEquals(HostDestination.READER, state.destination)
        assertEquals(generated.id, state.selectedAppId)
        assertFalse(state.isGenerating)
    }

    @Test
    fun backgroundCompletionPreservesCurrentDestinationAndReader() {
        for (destination in listOf(HostDestination.READER, HostDestination.SETTINGS, HostDestination.SHELF)) {
            val selection = if (destination == HostDestination.READER) "app.previous" else null
            val state = ShelfUiState(destination = destination, selectedAppId = selection)
                .withGeneratedApp(generated)
            assertEquals(destination, state.destination)
            assertEquals(selection, state.selectedAppId)
            assertEquals(listOf(generated), state.apps)
        }
    }
}
