package com.agentshelf.app.data

import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppComponent
import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.MiniAppItem
import com.agentshelf.app.model.MiniAppScreen
import com.agentshelf.app.model.StudioImageSources
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class MiniAppValidationException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

data class ValidatedMiniAppEdit(
    val rawDefinition: String,
    val definition: MiniAppDefinition,
    val originControlIds: List<List<String?>>,
)

object MiniAppValidator {
    const val MAX_DEFINITION_BYTES = 64_000
    const val MAX_TITLE_LENGTH = 60
    const val MAX_LABEL_LENGTH = 240
    const val MAX_BODY_LENGTH = 4_000
    const val MAX_SOURCE_LENGTH = 120
    const val MAX_DATE_LENGTH = 80
    const val MAX_ITEM_TITLE_LENGTH = 160
    const val MAX_ITEM_DETAIL_LENGTH = 500
    const val MAX_ITEM_VALUE_LENGTH = 80
    const val MAX_ITEM_STATUS_LENGTH = 80
    const val MAX_ITEMS = 24
    const val MAX_COLUMNS = 6
    const val MAX_ROWS = 24
    const val MAX_TABLE_CELL_LENGTH = 160
    const val MAX_OPTIONS = 12
    const val MAX_OPTION_LENGTH = 120
    const val MIN_REMINDER_MINUTES = 1
    const val MAX_REMINDER_MINUTES = 10_080
    const val MAX_SCREENS = 6
    const val MAX_COMPONENTS_PER_SCREEN = 12
    const val MAX_TOTAL_COMPONENTS = 72
    const val MAX_ORIGIN_ID_LENGTH = 120

    private val json = Json {
        isLenient = false
        ignoreUnknownKeys = false
    }
    private val rootKeys = setOf("title", "screens")
    private val screenKeys = setOf("title", "components")
    private val baseComponentKeys = setOf("type", "label")
    private val itemKeys = setOf("title", "detail", "value", "status")
    private const val ORIGIN_FIELD = "originId"
    private val liveClaimPattern = Regex("\\blive\\b", RegexOption.IGNORE_CASE)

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
        document.requireAllowedKeys(rootKeys + "coverSourceId", "definition")
        val cover = document.requireOptionalText("coverSourceId", "Cover image", 40)
        if (cover != null && !StudioImageSources.isSupported(cover)) {
            throw MiniAppValidationException("Unknown cover image.")
        }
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
                parseComponent(componentElement, componentIndex, screenIndex)
            }
            MiniAppScreen(screenTitle, parsedComponents)
        }
        if (totalComponents > MAX_TOTAL_COMPONENTS) {
            throw MiniAppValidationException("The mini app has too many components (maximum $MAX_TOTAL_COMPONENTS).")
        }
        return MiniAppDefinition(title, parsedScreens, cover)
    }

    fun validateEdit(
        raw: String,
        previousDefinition: MiniAppDefinition,
        previousControlIds: List<List<String>>,
    ): ValidatedMiniAppEdit {
        if (raw.isBlank()) {
            throw MiniAppValidationException("The model returned an empty edit.")
        }
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_DEFINITION_BYTES) {
            throw MiniAppValidationException("The edited definition is too large.")
        }
        val root = try {
            json.parseToJsonElement(raw)
        } catch (error: Exception) {
            throw MiniAppValidationException("The model returned malformed JSON. Retry the edit.", error)
        }
        val document = root.requireObject("The edited definition must be a JSON object.")
        val screens = document["screens"] as? JsonArray
            ?: throw MiniAppValidationException("The edited definition needs a screens list.")

        val previousById = buildMap {
            previousDefinition.screens.forEachIndexed { screenIndex, screen ->
                screen.components.forEachIndexed { componentIndex, component ->
                    val id = previousControlIds.getOrNull(screenIndex)?.getOrNull(componentIndex)
                    if (!id.isNullOrBlank()) put(id, component.type)
                }
            }
        }
        val usedOrigins = mutableSetOf<String>()
        val originsByPosition = mutableListOf<MutableList<String?>>()
        val strippedScreens = screens.mapIndexed { screenIndex, screenElement ->
            val screen = screenElement.requireObject("Screen ${screenIndex + 1} must be an object.")
            val components = screen["components"] as? JsonArray
                ?: throw MiniAppValidationException("Screen ${screenIndex + 1} needs a components list.")
            val origins = mutableListOf<String?>()
            val strippedComponents = components.mapIndexed { componentIndex, componentElement ->
                val component = componentElement.requireObject(
                    "Component ${componentIndex + 1} on screen ${screenIndex + 1} must be an object.",
                )
                val typeName = component.requireText("type", "Component type", 30)
                val type = ComponentType.fromWireName(typeName)
                    ?: throw MiniAppValidationException("Unsupported component \"$typeName\".")
                val origin = component.requireOptionalText(
                    name = ORIGIN_FIELD,
                    description = "Component origin",
                    maxLength = MAX_ORIGIN_ID_LENGTH,
                )
                if (origin != null) {
                    val previousType = previousById[origin]
                        ?: throw MiniAppValidationException("The edit references an unknown previous component.")
                    if (previousType != type) {
                        throw MiniAppValidationException(
                            "The edit changes a ${previousType.wireName} into a ${type.wireName} while keeping its identity.",
                        )
                    }
                    if (!usedOrigins.add(origin)) {
                        throw MiniAppValidationException("The edit reuses the same previous component more than once.")
                    }
                }
                origins.add(origin)
                JsonObject(component.filterKeys { it != ORIGIN_FIELD })
            }
            originsByPosition.add(origins)
            JsonObject(
                screen.filterKeys { it != "components" } + (
                    "components" to JsonArray(strippedComponents)
                    ),
            )
        }
        val strippedDocument = JsonObject(
            document.filterKeys { it != "screens" } + ("screens" to JsonArray(strippedScreens)),
        )
        val strippedRaw = strippedDocument.toString()
        return ValidatedMiniAppEdit(
            rawDefinition = strippedRaw,
            definition = validate(strippedRaw),
            originControlIds = originsByPosition,
        )
    }

    private fun parseComponent(element: JsonElement, componentIndex: Int, screenIndex: Int): MiniAppComponent {
        val description = "Component ${componentIndex + 1} on screen ${screenIndex + 1}"
        val component = element.requireObject("$description must be an object.")
        val typeName = component.requireText("type", "Component type", 30)
        val type = ComponentType.fromWireName(typeName)
            ?: throw MiniAppValidationException("Unsupported component \"$typeName\".")
        component.requireAllowedKeys(allowedComponentKeys(type), description)
        val label = component.requireText("label", "Component label", MAX_LABEL_LENGTH)

        return when (type) {
            ComponentType.HEADING,
            ComponentType.TEXT,
            ComponentType.COUNTER,
            ComponentType.CHECK,
            ComponentType.NOTE,
            ComponentType.PROGRESS,
            -> MiniAppComponent(type = type, label = label)

            ComponentType.LIST,
            ComponentType.FIXTURES,
            ComponentType.SCORES,
            ComponentType.STATS,
            ComponentType.TIMELINE,
            -> {
                val items = component.requireItems(description)
                if (type == ComponentType.FIXTURES || type == ComponentType.SCORES) {
                    val claimsLive = liveClaimPattern.containsMatchIn(label) ||
                        items.any { item -> item.status?.let(liveClaimPattern::containsMatchIn) == true }
                    if (claimsLive) {
                        throw MiniAppValidationException(
                            "Fixtures and scores cannot claim live status. Use Scheduled, Final or Entered manually.",
                        )
                    }
                }
                MiniAppComponent(type = type, label = label, items = items)
            }

            ComponentType.ARTICLE -> MiniAppComponent(
                type = type,
                label = label,
                body = component.requireText("body", "Article body", MAX_BODY_LENGTH),
                source = component.requireText("source", "Article source", MAX_SOURCE_LENGTH),
                date = component.requireText("date", "Article date", MAX_DATE_LENGTH),
            )

            ComponentType.TABLE -> {
                val columns = component.requireStringArray(
                    name = "columns",
                    description = "Table columns",
                    minSize = 1,
                    maxSize = MAX_COLUMNS,
                    maxStringLength = MAX_TABLE_CELL_LENGTH,
                    allowDuplicates = false,
                )
                val rows = component.requireTableRows(columns.size)
                MiniAppComponent(type = type, label = label, columns = columns, rows = rows)
            }

            ComponentType.SINGLE_CHOICE -> MiniAppComponent(
                type = type,
                label = label,
                options = component.requireStringArray(
                    name = "options",
                    description = "Single-choice options",
                    minSize = 2,
                    maxSize = MAX_OPTIONS,
                    maxStringLength = MAX_OPTION_LENGTH,
                    allowDuplicates = false,
                ),
            )

            ComponentType.NEWS -> {
                val sourceId = component.requireText("sourceId", "News source id", 40)
                if (NewsSources.byId(sourceId) == null) {
                    throw MiniAppValidationException(
                        "Unsupported news source \"$sourceId\". Use ${NewsSources.all.joinToString { it.id }}.",
                    )
                }
                MiniAppComponent(type = type, label = label, sourceId = sourceId)
            }

            ComponentType.REMINDER -> {
                val minutes = component.requireInt("minutes", "Reminder delay")
                if (minutes !in MIN_REMINDER_MINUTES..MAX_REMINDER_MINUTES) {
                    throw MiniAppValidationException(
                        "Reminder delay must be $MIN_REMINDER_MINUTES to $MAX_REMINDER_MINUTES minutes.",
                    )
                }
                MiniAppComponent(type = type, label = label, minutes = minutes)
            }

            ComponentType.IMAGE -> {
                val sourceId = component.requireText("sourceId", "Image source id", 40)
                if (!StudioImageSources.isSupported(sourceId)) {
                    throw MiniAppValidationException(
                        "Unsupported image source \"$sourceId\". Use ${StudioImageSources.all.joinToString()}.",
                    )
                }
                MiniAppComponent(type = type, label = label, sourceId = sourceId)
            }
        }
    }

    private fun allowedComponentKeys(type: ComponentType): Set<String> = when (type) {
        ComponentType.HEADING,
        ComponentType.TEXT,
        ComponentType.COUNTER,
        ComponentType.CHECK,
        ComponentType.NOTE,
        ComponentType.PROGRESS,
        -> baseComponentKeys

        ComponentType.LIST,
        ComponentType.FIXTURES,
        ComponentType.SCORES,
        ComponentType.STATS,
        ComponentType.TIMELINE,
        -> baseComponentKeys + "items"

        ComponentType.ARTICLE -> baseComponentKeys + setOf("body", "source", "date")
        ComponentType.TABLE -> baseComponentKeys + setOf("columns", "rows")
        ComponentType.SINGLE_CHOICE -> baseComponentKeys + "options"
        ComponentType.NEWS -> baseComponentKeys + "sourceId"
        ComponentType.REMINDER -> baseComponentKeys + "minutes"
        ComponentType.IMAGE -> baseComponentKeys + "sourceId"
    }

    private fun JsonObject.requireItems(description: String): List<MiniAppItem> {
        val items = requireArray("items", "$description items")
        if (items.size !in 1..MAX_ITEMS) {
            throw MiniAppValidationException("$description needs 1 to $MAX_ITEMS items.")
        }
        return items.mapIndexed { index, element ->
            val item = element.requireObject("Item ${index + 1} in $description must be an object.")
            item.requireAllowedKeys(itemKeys, "item ${index + 1} in $description")
            MiniAppItem(
                title = item.requireText("title", "Item title", MAX_ITEM_TITLE_LENGTH),
                detail = item.requireOptionalText("detail", "Item detail", MAX_ITEM_DETAIL_LENGTH),
                value = item.requireOptionalText("value", "Item value", MAX_ITEM_VALUE_LENGTH),
                status = item.requireOptionalText("status", "Item status", MAX_ITEM_STATUS_LENGTH),
            )
        }
    }

    private fun JsonObject.requireTableRows(columnCount: Int): List<List<String>> {
        val rows = requireArray("rows", "Table rows")
        if (rows.size !in 1..MAX_ROWS) {
            throw MiniAppValidationException("A table needs 1 to $MAX_ROWS rows.")
        }
        return rows.mapIndexed { rowIndex, element ->
            val row = element as? JsonArray
                ?: throw MiniAppValidationException("Table row ${rowIndex + 1} must be a list.")
            if (row.size != columnCount) {
                throw MiniAppValidationException(
                    "Table row ${rowIndex + 1} has ${row.size} cells but the table has $columnCount columns.",
                )
            }
            row.mapIndexed { cellIndex, cell ->
                cell.requireTextValue("Table cell ${cellIndex + 1} in row ${rowIndex + 1}", MAX_TABLE_CELL_LENGTH)
            }
        }
    }

    private fun JsonObject.requireStringArray(
        name: String,
        description: String,
        minSize: Int,
        maxSize: Int,
        maxStringLength: Int,
        allowDuplicates: Boolean,
    ): List<String> {
        val array = requireArray(name, description)
        if (array.size !in minSize..maxSize) {
            throw MiniAppValidationException("$description needs $minSize to $maxSize entries.")
        }
        val values = array.mapIndexed { index, element ->
            element.requireTextValue("$description entry ${index + 1}", maxStringLength)
        }
        if (!allowDuplicates && values.distinct().size != values.size) {
            throw MiniAppValidationException("$description cannot contain duplicates.")
        }
        return values
    }

    private fun JsonElement.requireTextValue(description: String, maxLength: Int): String {
        val primitive = this as? JsonPrimitive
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

    private fun JsonElement.requireObject(message: String): JsonObject = this as? JsonObject
        ?: throw MiniAppValidationException(message)

    private fun JsonObject.requireExactKeys(expected: Set<String>, description: String) {
        requireAllowedKeys(expected, description)
        val missing = expected - keys
        if (missing.isNotEmpty()) {
            throw MiniAppValidationException("The $description is missing field \"${missing.sorted().first()}\".")
        }
    }

    private fun JsonObject.requireAllowedKeys(expected: Set<String>, description: String) {
        val unexpected = keys - expected
        if (unexpected.isNotEmpty()) {
            throw MiniAppValidationException("The $description contains unsupported field \"${unexpected.sorted().first()}\".")
        }
    }

    private fun JsonObject.requireText(name: String, description: String, maxLength: Int): String {
        val element = this[name]
            ?: throw MiniAppValidationException("$description is required.")
        return element.requireTextValue(description, maxLength)
    }

    private fun JsonObject.requireOptionalText(name: String, description: String, maxLength: Int): String? {
        if (!containsKey(name)) return null
        return requireText(name, description, maxLength)
    }

    private fun JsonObject.requireInt(name: String, description: String): Int {
        val primitive = this[name] as? JsonPrimitive
        if (primitive == null || primitive.isString) {
            throw MiniAppValidationException("$description must be a whole number.")
        }
        return primitive.content.toIntOrNull()
            ?: throw MiniAppValidationException("$description must be a whole number.")
    }

    private fun JsonObject.requireArray(name: String, description: String): JsonArray {
        return this[name] as? JsonArray
            ?: throw MiniAppValidationException("$description must be a list.")
    }
}
