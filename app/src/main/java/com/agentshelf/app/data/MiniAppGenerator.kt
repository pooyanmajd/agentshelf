package com.agentshelf.app.data

import com.agentshelf.app.model.GeneratedMiniApp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

interface MiniAppGenerator {
    fun generate(idea: String, modelName: String): GeneratedMiniApp

    fun revise(
        currentDefinition: String,
        currentControlIds: List<List<String>>,
        instruction: String,
        modelName: String,
    ): GeneratedMiniApp
}

class MiniAppGenerationException(message: String, cause: Throwable? = null) : Exception(message, cause)

class OllamaMiniAppGenerator(
    private val schema: String,
    private val endpoint: String = "http://127.0.0.1:11434/api/chat",
) : MiniAppGenerator {
    private val json = Json { isLenient = false }
    private val editSchema: String by lazy { buildEditSchema(schema) }

    override fun generate(idea: String, modelName: String): GeneratedMiniApp {
        val brief = idea.trim()
        if (brief.isEmpty()) throw MiniAppGenerationException("Describe what you want to build first.")
        val instructions = """
            You design small, useful mini apps for an Android host called AgentShelf.
            Use 1 to 4 screens and give every screen a clear purpose. Select a relevant coverSourceId.
            Design for the task: pair a useful at-a-glance summary with actions or details. Use image components for subjects where an illustration helps.
            Use only the host components in the supplied schema. Support the user's subject, not only sports.
            heading, text, progress, counter, check and note use label only. counter, check, note, progress and single-choice keep user values in the host.
            list, fixtures, scores, stats and timeline use items with title and optional detail, value and status.
            article requires label, body, source and date. table requires columns and rows with the same number of cells in every row.
            single-choice requires 2 to 12 options. news requires sourceId bbc-sport or bbc-news and must not include invented headlines.
            image requires a sourceId from stadium, botanical, newsroom, mountains, ocean, city, library, kitchen or space. Its label is the accessible description.
            reminder requires minutes from 1 to 10080. The host asks the user before scheduling it.
            Never claim a fixture, score or headline is live. Put time-sensitive content in news, fixtures or scores with honest status text.
            Prefer a concise, usable composition over filling the limits. Use concise labels in the same language as the brief.
            Return only one JSON object matching the supplied schema. Do not use Markdown fences or extra commentary.
        """.trimIndent()
        val content = request(instructions, brief, modelName, schema)
        val definition = try {
            MiniAppValidator.validate(content)
        } catch (error: MiniAppValidationException) {
            throw MiniAppGenerationException(error.message ?: "The model returned an invalid definition.", error)
        }
        return GeneratedMiniApp(content, definition)
    }

    override fun revise(
        currentDefinition: String,
        currentControlIds: List<List<String>>,
        instruction: String,
        modelName: String,
    ): GeneratedMiniApp {
        val current = runCatching { MiniAppValidator.validate(currentDefinition) }
            .getOrElse { error ->
                throw MiniAppGenerationException(
                    error.message ?: "This mini app definition cannot be edited.",
                    error,
                )
            }
        val request = instruction.trim()
        if (request.isEmpty()) throw MiniAppGenerationException("Describe the changes you want first.")
        val instructions = """
            You revise an existing AgentShelf mini app. Return the complete revised JSON definition, not a patch.
            Follow the user's requested additions, removals and reorganization. Preserve useful unrelated content.
            Preserve the current cover unless asked to change it. Use coverSourceId to change the cover. Keep the same general app identity while applying the request. Use only the host components in the supplied schema.
            Keep existing controls and their concise labels unless the request asks to change or remove them.
            Every existing component in the input includes an originId. In the output, copy that originId only when the
            component continues the same existing component, even if its label changes or it moves. Omit originId for a
            genuinely new component. Never invent an originId, reuse one, or change an existing component's type while
            keeping its originId. originId is host metadata, not a control value.
            Do not invent live scores or news. Images must use the host-owned source IDs in the schema.
            Return one to six screens, each with one to twelve components, and stay within the overall limits.
            Return only one JSON object matching the supplied schema. Do not use Markdown fences or extra commentary.
        """.trimIndent()
        val user = """
            Current mini app definition with host origin references:
            ${annotateDefinition(currentDefinition, currentControlIds)}

            Requested changes:
            $request
        """.trimIndent()
        val content = request(instructions, user, modelName, editSchema)
        val edit = try {
            MiniAppValidator.validateEdit(content, current, currentControlIds)
        } catch (error: MiniAppValidationException) {
            throw MiniAppGenerationException(error.message ?: "The model returned an invalid edit.", error)
        }
        return GeneratedMiniApp(edit.rawDefinition, edit.definition, edit.originControlIds)
    }

    private fun request(
        systemInstructions: String,
        userContent: String,
        modelName: String,
        responseSchema: String,
    ): String {
        if (modelName.isBlank()) throw MiniAppGenerationException("Choose a local Ollama model first.")
        val requestBody = buildRequest(systemInstructions, userContent, modelName.trim(), responseSchema).toString()
        val connection = try {
            URI(endpoint).toURL().openConnection() as HttpURLConnection
        } catch (error: Exception) {
            throw MiniAppGenerationException("Ollama is not available at 127.0.0.1:11434.", error)
        }

        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.useCaches = false
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { output ->
                output.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                connection.errorStream?.use { it.readUtf8Limited(MAX_ERROR_CHARS) }
                throw MiniAppGenerationException(
                    "Ollama returned HTTP $status. Check that the local service is running and model \"${modelName.trim()}\" is installed.",
                )
            }

            val response = connection.inputStream.use { it.readUtf8Limited(MAX_HTTP_RESPONSE_CHARS) }
            return OllamaResponseParser.extractContent(response)
        } catch (error: MiniAppGenerationException) {
            throw error
        } catch (error: Exception) {
            throw MiniAppGenerationException(
                "Couldn’t reach Ollama at 127.0.0.1:11434. Start the local service and check the model name, then retry.",
                error,
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun buildRequest(
        systemInstructions: String,
        userContent: String,
        modelName: String,
        responseSchema: String,
    ): JsonObject {
        return buildJsonObject {
            put("model", modelName)
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemInstructions)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userContent)
                })
            }
            put("format", json.parseToJsonElement(responseSchema))
            put("stream", false)
            put("think", false)
            putJsonObject("options") {
                put("temperature", 0.2)
            }
        }
    }

    private fun annotateDefinition(rawDefinition: String, controlIds: List<List<String>>): String {
        val root = json.parseToJsonElement(rawDefinition).jsonObject
        val screens = root["screens"] as? JsonArray ?: return rawDefinition
        val annotatedScreens = screens.mapIndexed { screenIndex, screenElement ->
            val screen = screenElement.jsonObject
            val components = screen["components"] as? JsonArray ?: return@mapIndexed screen
            val annotatedComponents = components.mapIndexed { componentIndex, componentElement ->
                val component = componentElement.jsonObject
                val origin = controlIds.getOrNull(screenIndex)?.getOrNull(componentIndex)
                if (origin.isNullOrBlank()) component
                else JsonObject(component + (ORIGIN_FIELD to JsonPrimitive(origin)))
            }
            JsonObject(screen + ("components" to JsonArray(annotatedComponents)))
        }
        return JsonObject(root + ("screens" to JsonArray(annotatedScreens))).toString()
    }

    private fun buildEditSchema(source: String): String {
        val root = json.parseToJsonElement(source).jsonObject
        val properties = root["properties"]?.jsonObject ?: return source
        val screens = properties["screens"]?.jsonObject ?: return source
        val screen = screens["items"]?.jsonObject ?: return source
        val screenProperties = screen["properties"]?.jsonObject ?: return source
        val components = screenProperties["components"]?.jsonObject ?: return source
        val component = components["items"]?.jsonObject ?: return source
        val variants = component["oneOf"] as? JsonArray ?: return source
        val updatedVariants = variants.map { variant ->
            val componentVariant = variant.jsonObject
            val variantProperties = componentVariant["properties"]?.jsonObject ?: return@map componentVariant
            val updatedProperties = JsonObject(
                variantProperties + (
                    ORIGIN_FIELD to buildJsonObject {
                        put("type", "string")
                        put("maxLength", MiniAppValidator.MAX_ORIGIN_ID_LENGTH)
                    }
                    ),
            )
            JsonObject(componentVariant + ("properties" to updatedProperties))
        }
        val updatedComponent = JsonObject(component + ("oneOf" to JsonArray(updatedVariants)))
        val updatedComponents = JsonObject(components + ("items" to updatedComponent))
        val updatedScreenProperties = JsonObject(screenProperties + ("components" to updatedComponents))
        val updatedScreen = JsonObject(screen + ("properties" to updatedScreenProperties))
        val updatedScreens = JsonObject(screens + ("items" to updatedScreen))
        val updatedRootProperties = JsonObject(properties + ("screens" to updatedScreens))
        return JsonObject(root + ("properties" to updatedRootProperties)).toString()
    }

    private fun InputStream.readUtf8Limited(maxChars: Int): String {
        val reader = bufferedReader(Charsets.UTF_8)
        val buffer = CharArray(8_192)
        val result = StringBuilder()
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            result.append(buffer, 0, count)
            if (result.length > maxChars) {
                throw MiniAppGenerationException("The model response was too large.")
            }
        }
        return result.toString()
    }

    companion object {
        private const val ORIGIN_FIELD = "originId"
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 180_000
        private const val MAX_HTTP_RESPONSE_CHARS = 1_000_000
        private const val MAX_ERROR_CHARS = 8_000
    }
}

internal object OllamaResponseParser {
    private val json = Json { isLenient = false }

    fun extractContent(response: String): String {
        val document = try {
            json.parseToJsonElement(response).jsonObject
        } catch (error: Exception) {
            throw MiniAppGenerationException("Ollama returned an unreadable response.", error)
        }
        val message = document["message"] as? JsonObject
        val content = (message?.get("content") as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (content.isNullOrBlank()) {
            throw MiniAppGenerationException("Ollama returned no mini app definition.")
        }
        return content
    }
}
