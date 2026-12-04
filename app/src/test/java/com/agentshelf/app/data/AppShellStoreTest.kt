package com.agentshelf.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppShellStoreTest {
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

    @Test
    fun startsWithoutASessionAndUsesSystemAppearance() {
        val store = AppShellStore(MemoryStore())

        assertEquals(SessionKind.NONE, store.session())
        assertEquals(AppearancePreference.SYSTEM, store.appearance())
    }

    @Test
    fun persistsGuestAndDeviceSessionsAcrossStoreInstances() {
        val backing = MemoryStore()
        val first = AppShellStore(backing)
        first.saveSession(SessionKind.GUEST)

        assertEquals(SessionKind.GUEST, AppShellStore(backing).session())

        first.saveSession(SessionKind.DEVICE)
        assertEquals(SessionKind.DEVICE, AppShellStore(backing).session())
    }

    @Test
    fun persistsAppearanceAndCanClearSessionOnSignOut() {
        val backing = MemoryStore()
        val store = AppShellStore(backing)
        store.saveAppearance(AppearancePreference.DARK)
        store.saveSession(SessionKind.DEVICE)

        assertEquals(AppearancePreference.DARK, AppShellStore(backing).appearance())

        store.saveSession(SessionKind.NONE)
        assertEquals(SessionKind.NONE, AppShellStore(backing).session())
        assertEquals(AppearancePreference.DARK, AppShellStore(backing).appearance())
    }

    @Test
    fun ignoresUnknownStoredValues() {
        val store = AppShellStore(
            MemoryStore(
                mapOf(
                    AppShellStore.SESSION_KEY to "unknown-session",
                    AppShellStore.APPEARANCE_KEY to "unknown-appearance",
                ),
            ),
        )

        assertEquals(SessionKind.NONE, store.session())
        assertEquals(AppearancePreference.SYSTEM, store.appearance())
    }
}
