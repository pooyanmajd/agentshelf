package com.agentshelf.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    }

    @Test
    fun keepsValueStateIndependentAcrossApps() {
        val store = MiniAppStore(MemoryStore())
        store.writeValue("app.football", 0, 0, "3")
        store.writeValue("app.plants", 0, 0, "true")

        assertEquals("3", store.readValue("app.football", 0, 0))
        assertEquals("true", store.readValue("app.plants", 0, 0))
        assertNull(store.readValue("app.football", 0, 1))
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
        assertEquals("2", store.readValue("app.legacy", 0, 0))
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
}
