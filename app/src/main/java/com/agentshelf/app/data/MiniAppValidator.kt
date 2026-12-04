package com.agentshelf.app.data

import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppComponent
import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.MiniAppScreen
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class MiniAppValidationException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

object MiniAppValidator {
    const val MAX_DEFINITION_BYTES = 64_000
    const val MAX_TITLE_LENGTH = 60
    const val MAX_LABEL_LENGTH = 240
    const val MAX_SCREENS = 6
    const val MAX_COMPONENTS_PER_SCREEN = 12
    const val MAX_TOTAL_COMPONENTS = 72

    private val json = Json {
        isLenient = false
        ignoreUnknownKeys = false
    }
    private val rootKeys = setOf("title", "screens")
    private val screenKeys = setOf("title", "components")
    private val componentKeys = setOf("type", "label")

    fun validate(raw: String): MiniAppDefinition {
        if (raw.isBlank()) {
            throw MiniAppValidationException("The model returned an empty definition.")
        }
        val byteCount = raw.toByteArray(Charsets.UTF_8).size
        if (byteCount > MAX_DEFINITION_BYTES) {
            throw MiniAppValidationException("The definition is too large (${byteCount} bytes, maximum $MAX_DEFINITION_BYTES).")
        }

        val root = try {
            json.parseToJsonElement(raw)
        } catch (error: Exception) {
            throw MiniAppValidationException("The model returned malformed JSON. Retry to generate a fresh definition.", error)
        }

        val document = root.requireObject("The definition must be a JSON object.")
        document.requireExactKeys(rootKeys, "definition")
        val title = document.requireText("title", "App title", MAX_TITLE_LENGTH)
        val screens = document.requireArray("screens", "screens")
        if (screens.size !in 1..MAX_SCREENS) {
            throw MiniAppValidationException("A mini app needs 1 to $MAX_SCREENS screens.")
        }

        var totalComponents = 0
        val parsedScreens = screens.mapIndexed { screenIndex, element ->
            val screen = element.requireObject("Screen ${screenIndex + 1} must be an object.")
            screen.requireExactKeys(screenKeys, "screen ${screenIndex + 1}")
            val screenTitle = screen.requireText("title", "Screen title", MAX_TITLE_LENGTH)
            val components = screen.requireArray("components", "components on screen ${screenIndex + 1}")
            if (components.size !in 1..MAX_COMPONENTS_PER_SCREEN) {
                throw MiniAppValidationException("Each screen needs 1 to $MAX_COMPONENTS_PER_SCREEN components.")
            }
            totalComponents += components.size
            val parsedComponents = components.mapIndexed { componentIndex, componentElement ->
                val component = componentElement.requireObject(
                    "Component ${componentIndex + 1} on screen ${screenIndex + 1} must be an object.",
                )
                component.requireExactKeys(componentKeys, "component ${componentIndex + 1} on screen ${screenIndex + 1}")
                val typeName = component.requireText("type", "Component type", 20)
                val type = ComponentType.fromWireName(typeName)
                    ?: throw MiniAppValidationException(
                        "Unsupported component \"$typeName\". Use text, counter, check, or note.",
                    )
                MiniAppComponent(
                    type = type,
                    label = component.requireText("label", "Component label", MAX_LABEL_LENGTH),
                )
            }
            MiniAppScreen(screenTitle, parsedComponents)
        }
        if (totalComponents > MAX_TOTAL_COMPONENTS) {
            throw MiniAppValidationException("The mini app has too many components (maximum $MAX_TOTAL_COMPONENTS).")
        }
        return MiniAppDefinition(title, parsedScreens)
    }

    private fun JsonElement.requireObject(message: String): JsonObject = this as? JsonObject
        ?: throw MiniAppValidationException(message)

    private fun JsonObject.requireExactKeys(expected: Set<String>, description: String) {
        val unexpected = keys - expected
        if (unexpected.isNotEmpty()) {
            throw MiniAppValidationException("The $description contains unsupported field \"${unexpected.sorted().first()}\".")
        }
        val missing = expected - keys
        if (missing.isNotEmpty()) {
            throw MiniAppValidationException("The $description is missing field \"${missing.sorted().first()}\".")
        }
    }

    private fun JsonObject.requireText(name: String, description: String, maxLength: Int): String {
        val primitive = this[name] as? JsonPrimitive
        if (primitive == null || !primitive.isString) {
            throw MiniAppValidationException("$description must be text.")
        }
        val value = primitive.content.trim()
        if (value.isEmpty()) {
            throw MiniAppValidationException("$description cannot be empty.")
        }
        if (value.length > maxLength) {
            throw MiniAppValidationException("$description is too long (maximum $maxLength characters).")
        }
        return value
    }

    private fun JsonObject.requireArray(name: String, description: String): JsonArray {
        return this[name] as? JsonArray
            ?: throw MiniAppValidationException("$description must be a list.")
    }
}
