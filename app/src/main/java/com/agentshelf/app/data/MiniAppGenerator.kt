package com.agentshelf.app.data

import com.agentshelf.app.model.GeneratedMiniApp
import kotlinx.serialization.json.Json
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
}

class MiniAppGenerationException(message: String, cause: Throwable? = null) : Exception(message, cause)

class OllamaMiniAppGenerator(
    private val schema: String,
    private val endpoint: String = "http://127.0.0.1:11434/api/chat",
) : MiniAppGenerator {
    private val json = Json { isLenient = false }

    override fun generate(idea: String, modelName: String): GeneratedMiniApp {
        val brief = idea.trim()
        if (brief.isEmpty()) throw MiniAppGenerationException("Describe what you want to build first.")
        if (modelName.isBlank()) throw MiniAppGenerationException("Choose a local Ollama model first.")

        val requestBody = buildRequest(brief, modelName.trim()).toString()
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
            val content = OllamaResponseParser.extractContent(response)
            val definition = try {
                MiniAppValidator.validate(content)
            } catch (error: MiniAppValidationException) {
                throw MiniAppGenerationException(error.message ?: "The model returned an invalid definition.", error)
            }
            return GeneratedMiniApp(content, definition)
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

    private fun buildRequest(idea: String, modelName: String): JsonObject {
        val instructions = """
            You design small, useful mini apps for an Android host called AgentShelf.
            Use 1 to 4 screens and give every screen a clear purpose.
            Use only the host components in the supplied schema. Support the user's subject, not only sports.
            heading, text, progress, counter, check and note use label only. counter, check, note, progress and single-choice keep user values in the host.
            list, fixtures, scores, stats and timeline use items with title and optional detail, value and status.
            article requires label, body, source and date. table requires columns and rows with the same number of cells in every row.
            single-choice requires 2 to 12 options. news requires sourceId bbc-sport or bbc-news and must not include invented headlines.
            reminder requires minutes from 1 to 10080. The host asks the user before scheduling it.
            Never claim a fixture, score or headline is live. Put time-sensitive content in news, fixtures or scores with honest status text.
            Prefer a concise, usable composition over filling the limits. Use concise labels in the same language as the brief.
            Return only one JSON object matching the supplied schema. Do not use Markdown fences or extra commentary.
        """.trimIndent()
        return buildJsonObject {
            put("model", modelName)
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", instructions)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", idea)
                })
            }
            put("format", json.parseToJsonElement(schema))
            put("stream", false)
            put("think", false)
            putJsonObject("options") {
                put("temperature", 0.2)
            }
        }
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
