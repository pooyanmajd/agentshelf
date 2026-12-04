package com.agentshelf.app.data

enum class SessionKind {
    NONE,
    GUEST,
    DEVICE,
    ;

    companion object {
        fun fromStored(value: String?): SessionKind = entries.firstOrNull { it.name == value } ?: NONE
    }
}

enum class AppearancePreference {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    companion object {
        fun fromStored(value: String?): AppearancePreference = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

class AppShellStore(
    private val keyValueStore: KeyValueStore,
) {
    fun session(): SessionKind = SessionKind.fromStored(keyValueStore.getString(SESSION_KEY))

    fun saveSession(session: SessionKind) {
        keyValueStore.putString(SESSION_KEY, session.name)
    }

    fun appearance(): AppearancePreference =
        AppearancePreference.fromStored(keyValueStore.getString(APPEARANCE_KEY))

    fun saveAppearance(appearance: AppearancePreference) {
        keyValueStore.putString(APPEARANCE_KEY, appearance.name)
    }

    companion object {
        const val SESSION_KEY = "shell.session"
        const val APPEARANCE_KEY = "shell.appearance"
    }
}
