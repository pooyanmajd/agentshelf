package com.agentshelf.app.data

import androidx.core.content.edit
import android.content.SharedPreferences
import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppComponent
import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.MiniAppRevision
import com.agentshelf.app.model.MiniAppRevisionSummary
import com.agentshelf.app.model.SavedMiniApp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.UUID

interface KeyValueStore {
    fun getString(key: String): String?
    fun values(): Map<String, String>
    fun putString(key: String, value: String)
    fun remove(key: String)

    fun write(changes: Map<String, String>, removals: Set<String> = emptySet()) {
        changes.forEach(::putString)
        removals.forEach(::remove)
    }
}

class SharedPreferencesKeyValueStore(
    private val preferences: SharedPreferences,
) : KeyValueStore {
    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun values(): Map<String, String> = preferences.all.mapNotNull { (key, value) ->
        if (value is String) key to value else null
    }.toMap()

    override fun putString(key: String, value: String) {
        preferences.edit { putString(key, value) }
    }

    override fun remove(key: String) {
        preferences.edit { remove(key) }
    }

    override fun write(changes: Map<String, String>, removals: Set<String>) {
        if (changes.isEmpty() && removals.isEmpty()) return
        val editor = preferences.edit()
        changes.forEach { (key, value) -> editor.putString(key, value) }
        removals.forEach { key -> editor.remove(key) }
        check(editor.commit()) { "Couldn’t save AgentShelf changes." }
    }
}

class MiniAppStore(
    private val keyValueStore: KeyValueStore,
) {
    private val json = Json { isLenient = false }

    fun loadApps(): List<SavedMiniApp> = keyValueStore.values()
        .asSequence()
        .filter { (key, _) -> key.startsWith(APP_PREFIX) }
        .mapNotNull { (key, raw) ->
            runCatching {
                val definition = MiniAppValidator.validate(raw)
                SavedMiniApp(key, raw, definition, controlIds(key, definition))
            }.getOrNull()
        }
        .sortedBy { it.definition.title.lowercase() }
        .toList()

    fun saveApp(
        id: String,
        rawDefinition: String,
        instruction: String = "Initial generation",
    ): SavedMiniApp {
        require(id.startsWith(APP_PREFIX)) { "Mini app ids must start with $APP_PREFIX" }
        val definition = MiniAppValidator.validate(rawDefinition)
        val ids = definition.screens.map { screen -> screen.components.map { UUID.randomUUID().toString() } }
        val revision = MiniAppRevision(
            id = UUID.randomUUID().toString(),
            instruction = normalizedInstruction(instruction, allowEmpty = true).ifEmpty { "Initial generation" },
            rawDefinition = rawDefinition,
            createdAt = System.currentTimeMillis(),
        )
        keyValueStore.write(
            changes = mapOf(
                id to rawDefinition,
                controlLedgerKey(id) to encodeControlIds(ids),
                revisionHistoryKey(id) to encodeRevisions(listOf(revision)),
            ),
        )
        return SavedMiniApp(id, rawDefinition, definition, ids)
    }

    @Synchronized
    fun applyRevision(
        appId: String,
        expectedRawDefinition: String,
        rawDefinition: String,
        instruction: String,
        originControlIds: List<List<String?>> = emptyList(),
        createdAt: Long = System.currentTimeMillis(),
    ): SavedMiniApp {
        val currentRaw = keyValueStore.getString(appId)
            ?: throw IllegalStateException("This mini app is no longer saved.")
        if (currentRaw != expectedRawDefinition) {
            throw IllegalStateException("This mini app changed while the edit was being prepared. Review it again.")
        }
        val oldDefinition = MiniAppValidator.validate(currentRaw)
        val newDefinition = MiniAppValidator.validate(rawDefinition)
        val oldControlIds = controlIds(appId, oldDefinition)
        val migratingLegacy = keyValueStore.getString(controlLedgerKey(appId)).isNullOrBlank()
        val resolved = resolveControls(
            oldDefinition = oldDefinition,
            oldControlIds = oldControlIds,
            newDefinition = newDefinition,
            requestedOrigins = originControlIds,
        )
        val changes = linkedMapOf(
            appId to rawDefinition,
            controlLedgerKey(appId) to encodeControlIds(resolved.controlIds),
        )
        val removals = linkedSetOf<String>()
        val oldByControlId = buildMap {
            oldDefinition.screens.forEachIndexed { screenIndex, screen ->
                screen.components.forEachIndexed { componentIndex, component ->
                    put(oldControlIds[screenIndex][componentIndex], OldControl(screenIndex, componentIndex, component))
                }
            }
        }

        newDefinition.screens.forEachIndexed { screenIndex, screen ->
            screen.components.forEachIndexed { componentIndex, component ->
                val origin = resolved.origins[screenIndex][componentIndex] ?: return@forEachIndexed
                val old = oldByControlId[origin] ?: return@forEachIndexed
                if (!old.component.type.keepsUserValue || old.component.type != component.type) {
                    return@forEachIndexed
                }
                val value = keyValueStore.getString(controlStateKey(appId, origin))
                    ?: if (origin.startsWith(LEGACY_CONTROL_PREFIX)) {
                        keyValueStore.getString(stateKey(appId, old.screenIndex, old.componentIndex))
                    } else {
                        null
                    }
                    ?: return@forEachIndexed
                changes[controlStateKey(appId, resolved.controlIds[screenIndex][componentIndex])] = value
            }
        }

        if (migratingLegacy) {
            oldByControlId.forEach { (controlId, old) ->
                removals += stateKey(appId, old.screenIndex, old.componentIndex)
                if (controlId.startsWith(LEGACY_CONTROL_PREFIX)) {
                    removals += controlStateKey(appId, controlId)
                }
            }
        }

        val revision = MiniAppRevision(
            id = UUID.randomUUID().toString(),
            instruction = normalizedInstruction(instruction),
            rawDefinition = rawDefinition,
            createdAt = createdAt,
        )
        val existingHistory = revisionHistory(appId)
        val initialLegacyHistory = if (migratingLegacy && existingHistory.isEmpty()) {
            listOf(
                MiniAppRevision(
                    id = UUID.randomUUID().toString(),
                    instruction = "Initial generation",
                    rawDefinition = currentRaw,
                    createdAt = createdAt,
                ),
            )
        } else {
            emptyList()
        }
        val history = (existingHistory + initialLegacyHistory + revision).takeLast(MAX_REVISIONS)
        changes[revisionHistoryKey(appId)] = encodeRevisions(history)
        keyValueStore.write(changes, removals)
        return SavedMiniApp(appId, rawDefinition, newDefinition, resolved.controlIds)
    }

    fun revisionHistory(appId: String): List<MiniAppRevision> {
        val raw = keyValueStore.getString(revisionHistoryKey(appId)) ?: return emptyList()
        return runCatching {
            json.parseToJsonElement(raw).jsonObject["revisions"]?.jsonArray?.mapNotNull { element ->
                val revision = element.jsonObject
                MiniAppRevision(
                    id = revision.requiredString("id"),
                    instruction = revision.requiredString("instruction"),
                    rawDefinition = revision.requiredString("rawDefinition"),
                    createdAt = revision.getValue("createdAt").jsonPrimitive.content.toLong(),
                )
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun revisionHistorySummaries(appId: String): List<MiniAppRevisionSummary> {
        return revisionHistory(appId).map { revision ->
            MiniAppRevisionSummary(revision.id, revision.instruction, revision.createdAt)
        }
    }

    fun controlIds(appId: String, definition: MiniAppDefinition): List<List<String>> {
        val stored = decodeControlIds(keyValueStore.getString(controlLedgerKey(appId)))
        val used = mutableSetOf<String>()
        return definition.screens.mapIndexed { screenIndex, screen ->
            screen.components.mapIndexed { componentIndex, _ ->
                val candidate = stored[screenIndex to componentIndex]
                if (!candidate.isNullOrBlank() && used.add(candidate)) {
                    candidate
                } else {
                    legacyControlId(screenIndex, componentIndex)
                }
            }
        }
    }

    fun modelName(default: String = DEFAULT_MODEL): String {
        return keyValueStore.getString(MODEL_KEY)?.trim()?.takeIf { it.isNotEmpty() } ?: default
    }

    fun saveModelName(modelName: String) {
        val normalized = modelName.trim()
        require(normalized.length in 1..100) { "Model name must be 1 to 100 characters." }
        keyValueStore.putString(MODEL_KEY, normalized)
    }

    fun readValue(appId: String, screenIndex: Int, componentIndex: Int, controlId: String): String? {
        val saved = keyValueStore.getString(controlStateKey(appId, controlId))
        if (saved != null) return saved
        if (!controlId.startsWith(LEGACY_CONTROL_PREFIX)) return null
        return keyValueStore.getString(stateKey(appId, screenIndex, componentIndex))
    }

    fun writeValue(appId: String, controlId: String, value: String) {
        require(value.length <= MAX_STATE_VALUE_LENGTH) { "Saved values are limited to $MAX_STATE_VALUE_LENGTH characters." }
        keyValueStore.putString(controlStateKey(appId, controlId), value)
    }

    fun stateKey(appId: String, screenIndex: Int, componentIndex: Int): String {
        require(screenIndex >= 0 && componentIndex >= 0)
        return "$STATE_PREFIX$appId.$screenIndex.$componentIndex"
    }

    fun controlStateKey(appId: String, controlId: String): String {
        require(controlId.isNotBlank())
        return "$CONTROL_STATE_PREFIX$appId.$controlId"
    }

    private fun controlLedgerKey(appId: String): String = "$CONTROL_LEDGER_PREFIX$appId"

    private fun revisionHistoryKey(appId: String): String = "$REVISION_PREFIX$appId"

    private fun normalizedInstruction(instruction: String, allowEmpty: Boolean = false): String {
        val normalized = instruction.trim()
        if (!allowEmpty) require(normalized.isNotEmpty()) { "Describe the changes you want first." }
        require(normalized.length <= MAX_INSTRUCTION_LENGTH) {
            "Edit instructions are limited to $MAX_INSTRUCTION_LENGTH characters."
        }
        return normalized
    }

    private fun encodeControlIds(ids: List<List<String>>): String = buildJsonObject {
        put("version", 1)
        putJsonArray("controls") {
            ids.forEachIndexed { screenIndex, screen ->
                screen.forEachIndexed { componentIndex, id ->
                    add(buildJsonObject {
                        put("screen", screenIndex)
                        put("component", componentIndex)
                        put("id", id)
                    })
                }
            }
        }
    }.toString()

    private fun decodeControlIds(raw: String?): Map<Pair<Int, Int>, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.parseToJsonElement(raw).jsonObject["controls"]?.jsonArray?.mapNotNull { element ->
                val control = element.jsonObject
                val screen = control.getValue("screen").jsonPrimitive.content.toInt()
                val component = control.getValue("component").jsonPrimitive.content.toInt()
                val id = control.requiredString("id")
                if (screen >= 0 && component >= 0 && id.isNotBlank()) (screen to component) to id else null
            }?.toMap().orEmpty()
        }.getOrDefault(emptyMap())
    }

    private fun encodeRevisions(revisions: List<MiniAppRevision>): String = buildJsonObject {
        put("version", 1)
        putJsonArray("revisions") {
            revisions.forEach { revision ->
                add(buildJsonObject {
                    put("id", revision.id)
                    put("instruction", revision.instruction)
                    put("rawDefinition", revision.rawDefinition)
                    put("createdAt", revision.createdAt)
                })
            }
        }
    }.toString()

    private fun JsonObject.requiredString(name: String): String {
        return (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw IllegalArgumentException("Missing $name")
    }

    private fun resolveControls(
        oldDefinition: MiniAppDefinition,
        oldControlIds: List<List<String>>,
        newDefinition: MiniAppDefinition,
        requestedOrigins: List<List<String?>>,
    ): ResolvedControls {
        val oldById = buildMap {
            oldDefinition.screens.forEachIndexed { screenIndex, screen ->
                screen.components.forEachIndexed { componentIndex, component ->
                    put(oldControlIds[screenIndex][componentIndex], component)
                }
            }
        }
        val requested = mutableSetOf<String>()
        newDefinition.screens.forEachIndexed { screenIndex, screen ->
            screen.components.forEachIndexed { componentIndex, component ->
                val origin = requestedOrigins.getOrNull(screenIndex)?.getOrNull(componentIndex) ?: return@forEachIndexed
                val previous = oldById[origin]
                    ?: throw IllegalArgumentException("The edit references an unknown previous component.")
                require(previous.type == component.type) {
                    "The edit changes a ${previous.type.wireName} into a ${component.type.wireName} while keeping its identity."
                }
                require(requested.add(origin)) {
                    "The edit reuses the same previous component more than once."
                }
            }
        }

        val oldByFingerprint = mutableMapOf<String, MutableList<String>>()
        oldDefinition.screens.forEachIndexed { screenIndex, screen ->
            screen.components.forEachIndexed { componentIndex, component ->
                oldByFingerprint.getOrPut(component.identityFingerprint()) { mutableListOf() }
                    .add(oldControlIds[screenIndex][componentIndex])
            }
        }
        val newFingerprintCounts = mutableMapOf<String, Int>()
        newDefinition.screens.forEach { screen ->
            screen.components.forEach { component ->
                val fingerprint = component.identityFingerprint()
                newFingerprintCounts[fingerprint] = (newFingerprintCounts[fingerprint] ?: 0) + 1
            }
        }
        val usedOrigins = requested.toMutableSet()
        val origins = newDefinition.screens.mapIndexed { screenIndex, screen ->
            screen.components.mapIndexed { componentIndex, component ->
                val explicit = requestedOrigins.getOrNull(screenIndex)?.getOrNull(componentIndex)
                if (explicit != null) {
                    explicit
                } else {
                    val fingerprint = component.identityFingerprint()
                    val matches = oldByFingerprint[fingerprint].orEmpty().filter { it !in usedOrigins }
                    if (matches.size == 1 && newFingerprintCounts[fingerprint] == 1) {
                        matches.single().also(usedOrigins::add)
                    } else {
                        null
                    }
                }
            }
        }
        val usedIds = mutableSetOf<String>()
        val ids = origins.map { screen ->
            screen.map { origin ->
                val reusable = origin?.takeUnless { it.startsWith(LEGACY_CONTROL_PREFIX) }
                if (reusable != null && usedIds.add(reusable)) reusable
                else generateSequence { UUID.randomUUID().toString() }.first(usedIds::add)
            }
        }
        return ResolvedControls(ids, origins)
    }

    private fun MiniAppComponent.identityFingerprint(): String {
        val normalizedLabel = label.trim().lowercase().replace(Regex("\\s+"), " ")
        return buildString {
            append(type.wireName)
            append('|')
            append(normalizedLabel)
            if (type == ComponentType.REMINDER) append("|minutes=").append(minutes)
            if (type == ComponentType.SINGLE_CHOICE) append("|options=").append(options.joinToString("\u001f"))
            if (type == ComponentType.IMAGE) append("|source=").append(sourceId)
        }
    }

    private fun legacyControlId(screenIndex: Int, componentIndex: Int): String {
        return "$LEGACY_CONTROL_PREFIX$screenIndex:$componentIndex"
    }

    private data class OldControl(
        val screenIndex: Int,
        val componentIndex: Int,
        val component: MiniAppComponent,
    )

    private data class ResolvedControls(
        val controlIds: List<List<String>>,
        val origins: List<List<String?>>,
    )

    companion object {
        const val PREFERENCES_NAME = "mini-apps-v1"
        const val DEFAULT_MODEL = "qwen3.6:35b"
        const val APP_PREFIX = "app."
        const val STATE_PREFIX = "state."
        const val CONTROL_STATE_PREFIX = "control."
        const val CONTROL_LEDGER_PREFIX = "studio.controls."
        const val LEGACY_CONTROL_PREFIX = "legacy:"
        const val REVISION_PREFIX = "studio.revisions."
        const val MODEL_KEY = "model"
        const val MAX_STATE_VALUE_LENGTH = 4_000
        const val MAX_INSTRUCTION_LENGTH = 2_000
        const val MAX_REVISIONS = 50
    }
}
