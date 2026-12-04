package com.agentshelf.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MiniAppStoreTest {
    private class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
        val values = initial.toMutableMap()
        override fun getString(key: String): String? = values[key]
        override fun values(): Map<String, String> = values.toMap()
        override fun putString(key: String, value: String) {
            values[key] = value
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    private val football = """
        {"title":"Match Day","screens":[{"title":"Score","components":[{"type":"counter","label":"Home"}]}]}
    """.trimIndent()

    private val plants = """
        {"title":"Plant Care","screens":[{"title":"Today","components":[{"type":"check","label":"Water basil"}]}]}
    """.trimIndent()

    @Test
    fun savesAndReopensDefinitions() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        store.saveApp("app.football", football)

        val reopened = MiniAppStore(backing).loadApps()

        assertEquals(1, reopened.size)
        assertEquals("Match Day", reopened.single().definition.title)
        assertEquals(football, reopened.single().rawDefinition)
        assertEquals(1, reopened.single().controlIds.single().size)
    }

    @Test
    fun keepsValueStateIndependentAcrossApps() {
        val store = MiniAppStore(MemoryStore())
        store.writeValue("app.football", "legacy:0:0", "3")
        store.writeValue("app.plants", "legacy:0:0", "true")

        assertEquals("3", store.readValue("app.football", 0, 0, "legacy:0:0"))
        assertEquals("true", store.readValue("app.plants", 0, 0, "legacy:0:0"))
        assertNull(store.readValue("app.football", 0, 1, "legacy:0:1"))
    }

    @Test
    fun usesLegacyV1DefinitionAndValueKeys() {
        val backing = MemoryStore(
            mapOf(
                "app.legacy" to football,
                "state.app.legacy.0.0" to "2",
                "model" to "legacy-model",
            ),
        )
        val store = MiniAppStore(backing)

        assertEquals("Match Day", store.loadApps().single().definition.title)
        assertEquals("2", store.readValue("app.legacy", 0, 0, "legacy:0:0"))
        assertEquals("legacy-model", store.modelName())
        assertEquals("state.app.legacy.0.0", store.stateKey("app.legacy", 0, 0))
    }

    @Test
    fun skipsCorruptSavedDefinitionsInsteadOfCrashingTheShelf() {
        val backing = MemoryStore(mapOf("app.good" to football, "app.bad" to "{"))
        val apps = MiniAppStore(backing).loadApps()

        assertEquals(listOf("Match Day"), apps.map { it.definition.title })
    }

    @Test
    fun sortsAppsByTitle() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        store.saveApp("app.football", football)
        store.saveApp("app.plants", plants)

        assertEquals(listOf("Match Day", "Plant Care"), store.loadApps().map { it.definition.title })
    }

    @Test
    fun movesValuesWithTheirControlsAcrossRevision() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp(
            "app.garden",
            """
            {"title":"Garden","screens":[{"title":"Today","components":[
              {"type":"check","label":"Water basil"},
              {"type":"counter","label":"Pots"},
              {"type":"note","label":"Leaf notes"}
            ]}]}
            """.trimIndent(),
        )
        val basilId = original.controlId(0, 0)
        val potsId = original.controlId(0, 1)
        val notesId = original.controlId(0, 2)
        store.writeValue(original.id, basilId, "true")
        store.writeValue(original.id, potsId, "4")
        store.writeValue(original.id, notesId, "New leaf")

        val revised = store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Garden","screens":[{"title":"Today","components":[
                  {"type":"check","label":"Check soil"},
                  {"type":"note","label":"Leaf notes"},
                  {"type":"check","label":"Water basil"},
                  {"type":"counter","label":"Pots"}
                ]}]}
            """.trimIndent(),
            instruction = "Add a soil check and move the edits",
            createdAt = 10L,
        )

        assertNull(store.readValue(revised.id, 0, 0, revised.controlId(0, 0)))
        assertEquals("New leaf", store.readValue(revised.id, 0, 1, revised.controlId(0, 1)))
        assertEquals("true", store.readValue(revised.id, 0, 2, revised.controlId(0, 2)))
        assertEquals("4", store.readValue(revised.id, 0, 3, revised.controlId(0, 3)))
    }

    @Test
    fun migratesLegacyIndexedValuesOnlyToExactMatchingControls() {
        val backing = MemoryStore(
            mapOf(
                "app.legacy" to """
                    {"title":"Legacy","screens":[{"title":"Today","components":[
                      {"type":"check","label":"Water basil"},
                      {"type":"counter","label":"Pots"}
                    ]}]}
                """.trimIndent(),
                "state.app.legacy.0.0" to "true",
                "state.app.legacy.0.1" to "7",
            ),
        )
        val store = MiniAppStore(backing)
        val original = store.loadApps().single()

        val revised = store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Legacy","screens":[{"title":"Today","components":[
                  {"type":"counter","label":"Pots"},
                  {"type":"check","label":"Water basil"}
                ]}]}
            """.trimIndent(),
            instruction = "Put the counter first",
            createdAt = 20L,
        )

        assertEquals("7", store.readValue(revised.id, 0, 0, revised.controlId(0, 0)))
        assertEquals("true", store.readValue(revised.id, 0, 1, revised.controlId(0, 1)))
        assertNull(backing.values["state.app.legacy.0.0"])
        assertNull(backing.values["state.app.legacy.0.1"])
        assertEquals(
            listOf("Initial generation", "Put the counter first"),
            store.revisionHistory(original.id).map { it.instruction },
        )
    }

    @Test
    fun doesNotTransferValuesBetweenAmbiguousDuplicateControls() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp(
            "app.duplicates",
            """
            {"title":"Duplicates","screens":[{"title":"Today","components":[
              {"type":"check","label":"Done"},
              {"type":"check","label":"Done"}
            ]}]}
            """.trimIndent(),
        )
        store.writeValue(original.id, original.controlId(0, 0), "first")
        store.writeValue(original.id, original.controlId(0, 1), "second")

        val revised = store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Duplicates","screens":[{"title":"Today","components":[
                  {"type":"check","label":"Done"},
                  {"type":"check","label":"Done"}
                ]}]}
            """.trimIndent(),
            instruction = "Reorder the duplicate checks",
            createdAt = 30L,
        )

        assertNull(store.readValue(revised.id, 0, 0, revised.controlId(0, 0)))
        assertNull(store.readValue(revised.id, 0, 1, revised.controlId(0, 1)))
    }

    @Test
    fun preservesNoteValueWhenItsLabelIsRenamedWithAValidatedOrigin() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp(
            "app.note-rename",
            """
            {"title":"Notes","screens":[{"title":"Today","components":[
              {"type":"note","label":"Leaf notes"}
            ]}]}
            """.trimIndent(),
        )
        val noteId = original.controlId(0, 0)
        store.writeValue(original.id, noteId, "New leaf")

        val revised = store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Notes","screens":[{"title":"Today","components":[
                  {"type":"note","label":"Plant observations"}
                ]}]}
            """.trimIndent(),
            instruction = "Rename the note",
            originControlIds = listOf(listOf(noteId)),
            createdAt = 25L,
        )

        assertEquals("New leaf", store.readValue(revised.id, 0, 0, revised.controlId(0, 0)))
    }

    @Test
    fun preservesBothValuesWhenDuplicateLabelsAreReorderedWithOrigins() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp(
            "app.duplicate-origins",
            """
            {"title":"Duplicates","screens":[{"title":"Today","components":[
              {"type":"check","label":"Done"},
              {"type":"check","label":"Done"}
            ]}]}
            """.trimIndent(),
        )
        val firstId = original.controlId(0, 0)
        val secondId = original.controlId(0, 1)
        store.writeValue(original.id, firstId, "true")
        store.writeValue(original.id, secondId, "false")

        val revised = store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Duplicates","screens":[{"title":"Today","components":[
                  {"type":"check","label":"Done"},
                  {"type":"check","label":"Done"}
                ]}]}
            """.trimIndent(),
            instruction = "Reorder the duplicate checks",
            originControlIds = listOf(listOf(secondId, firstId)),
            createdAt = 35L,
        )

        assertEquals("false", store.readValue(revised.id, 0, 0, revised.controlId(0, 0)))
        assertEquals("true", store.readValue(revised.id, 0, 1, revised.controlId(0, 1)))
    }

    @Test
    fun legacyReplacementCannotReadTheRemovedPositionalValue() {
        val backing = MemoryStore(
            mapOf(
                "app.legacy-replacement" to """
                    {"title":"Legacy","screens":[{"title":"Today","components":[
                      {"type":"note","label":"Old notes"}
                    ]}]}
                """.trimIndent(),
                "state.app.legacy-replacement.0.0" to "Stale note",
            ),
        )
        val store = MiniAppStore(backing)
        val original = store.loadApps().single()

        val revised = store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Legacy","screens":[{"title":"Today","components":[
                  {"type":"counter","label":"Cups"}
                ]}]}
            """.trimIndent(),
            instruction = "Replace the note with a counter",
            createdAt = 45L,
        )

        assertNull(store.readValue(revised.id, 0, 0, revised.controlId(0, 0)))
        assertNull(backing.values["state.app.legacy-replacement.0.0"])
    }

    @Test
    fun persistsRevisionInstructionsAcrossStoreInstances() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp("app.notes", plants, instruction = "Make a plant app")
        store.applyRevision(
            appId = original.id,
            expectedRawDefinition = original.rawDefinition,
            rawDefinition = """
                {"title":"Plant Care","screens":[{"title":"Today","components":[
                  {"type":"check","label":"Water basil"},
                  {"type":"note","label":"Observations"}
                ]}]}
            """.trimIndent(),
            instruction = "Add a note for observations",
            createdAt = 40L,
        )

        val history = MiniAppStore(backing).revisionHistory(original.id)

        assertEquals(listOf("Make a plant app", "Add a note for observations"), history.map { it.instruction })
        assertEquals(40L, history.last().createdAt)
    }

    @Test
    fun rejectsConflictWithoutChangingDefinitionHistoryOrValues() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp("app.conflict", football)
        store.writeValue(original.id, original.controlId(0, 0), "3")
        val historyBefore = store.revisionHistory(original.id)

        assertThrows(IllegalStateException::class.java) {
            store.applyRevision(
                appId = original.id,
                expectedRawDefinition = "{\"title\":\"Stale\"}",
                rawDefinition = plants,
                instruction = "Replace everything",
                createdAt = 50L,
            )
        }

        assertEquals(original.rawDefinition, backing.values[original.id])
        assertEquals(historyBefore, store.revisionHistory(original.id))
        assertEquals("3", store.readValue(original.id, 0, 0, original.controlId(0, 0)))
    }

    @Test
    fun rejectsInvalidRevisionBeforePersistingAnything() {
        val backing = MemoryStore()
        val store = MiniAppStore(backing)
        val original = store.saveApp("app.invalid-revision", football)
        val before = backing.values.toMap()

        assertThrows(MiniAppValidationException::class.java) {
            store.applyRevision(
                appId = original.id,
                expectedRawDefinition = original.rawDefinition,
                rawDefinition = "{\"title\":\"Broken\"",
                instruction = "Break the definition",
                createdAt = 60L,
            )
        }

        assertEquals(before, backing.values)
    }

}
