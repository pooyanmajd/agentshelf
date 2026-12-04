package com.agentshelf.app.data

import android.content.SharedPreferences
import com.agentshelf.app.model.SavedMiniApp

interface KeyValueStore {
    fun getString(key: String): String?
    fun values(): Map<String, String>
    fun putString(key: String, value: String)
    fun remove(key: String)
}

class SharedPreferencesKeyValueStore(
    private val preferences: SharedPreferences,
) : KeyValueStore {
    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun values(): Map<String, String> = preferences.all.mapNotNull { (key, value) ->
        if (value is String) key to value else null
    }.toMap()

    override fun putString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        preferences.edit().remove(key).apply()
    }
}

class MiniAppStore(
    private val keyValueStore: KeyValueStore,
) {
    fun loadApps(): List<SavedMiniApp> = keyValueStore.values()
        .asSequence()
        .filter { (key, _) -> key.startsWith(APP_PREFIX) }
        .mapNotNull { (key, raw) ->
            runCatching {
                SavedMiniApp(key, raw, MiniAppValidator.validate(raw))
            }.getOrNull()
        }
        .sortedBy { it.definition.title.lowercase() }
        .toList()

    fun saveApp(id: String, rawDefinition: String): SavedMiniApp {
        require(id.startsWith(APP_PREFIX)) { "Mini app ids must start with $APP_PREFIX" }
        val definition = MiniAppValidator.validate(rawDefinition)
        keyValueStore.putString(id, rawDefinition)
        return SavedMiniApp(id, rawDefinition, definition)
    }

    fun modelName(default: String = DEFAULT_MODEL): String {
        return keyValueStore.getString(MODEL_KEY)?.trim()?.takeIf { it.isNotEmpty() } ?: default
    }

    fun saveModelName(modelName: String) {
        val normalized = modelName.trim()
        require(normalized.length in 1..100) { "Model name must be 1 to 100 characters." }
        keyValueStore.putString(MODEL_KEY, normalized)
    }

    fun readValue(appId: String, screenIndex: Int, componentIndex: Int): String? {
        return keyValueStore.getString(stateKey(appId, screenIndex, componentIndex))
    }

    fun writeValue(appId: String, screenIndex: Int, componentIndex: Int, value: String) {
        require(value.length <= MAX_STATE_VALUE_LENGTH) { "Saved values are limited to $MAX_STATE_VALUE_LENGTH characters." }
        keyValueStore.putString(stateKey(appId, screenIndex, componentIndex), value)
    }

    fun stateKey(appId: String, screenIndex: Int, componentIndex: Int): String {
        require(screenIndex >= 0 && componentIndex >= 0)
        return "$STATE_PREFIX$appId.$screenIndex.$componentIndex"
    }

    companion object {
        const val PREFERENCES_NAME = "mini-apps-v1"
        const val DEFAULT_MODEL = "qwen3.6:35b"
        const val APP_PREFIX = "app."
        const val STATE_PREFIX = "state."
        const val MODEL_KEY = "model"
        const val MAX_STATE_VALUE_LENGTH = 4_000
    }
}
