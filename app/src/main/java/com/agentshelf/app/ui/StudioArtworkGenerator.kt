package com.agentshelf.app.ui

import android.content.Context
import com.agentshelf.app.data.MiniAppStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

internal data class GeneratedStudioArtwork(
    val raw: String,
    val scene: PosterScene,
)

internal data class CachedStudioArtwork(
    val raw: String,
    val scene: PosterScene,
)

internal class StudioArtworkGenerationException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

internal fun selectedStudioModel(context: Context): String {
    return context.getSharedPreferences(MiniAppStore.PREFERENCES_NAME, Context.MODE_PRIVATE)
        .getString(MiniAppStore.MODEL_KEY, MiniAppStore.DEFAULT_MODEL)
        ?.trim()
        .orEmpty()
}

internal class StudioArtworkCache(context: Context, appId: String, controlId: String) {
    private val controlScope = sha256("$appId/$controlId")
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    private fun sceneKey(sourceId: String, description: String) = controlScope + keyFor(sourceId, description)

    fun read(sourceId: String, description: String): CachedStudioArtwork? {
        val key = sceneKey(sourceId, description)
        val raw = preferences.getString(key, null) ?: return null
        return runCatching { CachedStudioArtwork(raw, PosterSceneParser.parse(raw)) }.getOrNull()
    }

    fun write(sourceId: String, description: String, artwork: GeneratedStudioArtwork) {
        require(artwork.raw.length <= PosterSceneParser.MAX_SCENE_CHARS)
        val key = sceneKey(sourceId, description)
        preferences.edit()
            .putString(key, artwork.raw)
            .putBoolean(visibilityKey(key), true)
            .apply()
    }

    fun isVisible(sourceId: String, description: String): Boolean {
        return preferences.getBoolean(visibilityKey(sceneKey(sourceId, description)), true)
    }

    fun setVisible(sourceId: String, description: String, visible: Boolean) {
        preferences.edit()
            .putBoolean(visibilityKey(sceneKey(sourceId, description)), visible)
            .apply()
    }

    companion object {
        internal fun keyFor(sourceId: String, description: String): String {
            val canonicalSource = sourceId.trim().lowercase(Locale.ROOT)
            val canonicalDescription = description.trim()
                .replace(WHITESPACE, " ")
                .lowercase(Locale.ROOT)
            return SCENE_PREFIX + sha256("v1\n$canonicalSource\n$canonicalDescription")
        }

        private fun visibilityKey(sceneKey: String): String = VISIBLE_PREFIX + sceneKey

        private fun sha256(value: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return bytes.joinToString(separator = "") { "%02x".format(it.toInt() and 0xff) }
        }

        private val WHITESPACE = Regex("\\s+")
        private const val PREFERENCES_NAME = "studio-artwork-v1"
        private const val SCENE_PREFIX = "scene."
        private const val VISIBLE_PREFIX = "visible."
    }
}

internal class StudioArtworkGenerator(
    private val endpoint: String = DEFAULT_ENDPOINT,
) {
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    fun cancel() {
        activeConnection?.disconnect()
    }

    fun generate(modelName: String, sourceId: String, description: String): GeneratedStudioArtwork {
        if (modelName.isBlank()) {
            throw StudioArtworkGenerationException("Choose a local Ollama model in Settings first.")
        }
        if (description.isBlank()) {
            throw StudioArtworkGenerationException("This image has no description to illustrate.")
        }
        val requestBody = buildRequest(modelName.trim(), sourceId, description).toString()
        val connection = try {
            URI(endpoint).toURL().openConnection() as HttpURLConnection
        } catch (error: Exception) {
            throw StudioArtworkGenerationException(
                "Local Ollama is offline or unreachable at 127.0.0.1:11434.",
                error,
            )
        }

        activeConnection = connection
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
                val detail = when (status) {
                    HttpURLConnection.HTTP_NOT_FOUND ->
                        "The selected model may not be installed. Check Settings and Ollama."
                    429 -> "Ollama is busy. Wait a moment, then retry."
                    else -> "Check that Ollama is running and the selected model is available."
                }
                throw StudioArtworkGenerationException("Ollama returned HTTP $status. $detail")
            }

            val response = connection.inputStream.use { it.readUtf8Limited(MAX_RESPONSE_CHARS) }
            val content = extractContent(response)
            val scene = try {
                PosterSceneParser.parse(content)
            } catch (error: IllegalArgumentException) {
                throw StudioArtworkGenerationException(
                    error.message ?: "The model returned an unsupported illustration scene.",
                    error,
                )
            }
            return GeneratedStudioArtwork(raw = content, scene = scene)
        } catch (error: StudioArtworkGenerationException) {
            throw error
        } catch (error: InterruptedIOException) {
            throw StudioArtworkGenerationException(
                "Local Ollama stopped responding. Start it, then retry.",
                error,
            )
        } catch (error: IOException) {
            throw StudioArtworkGenerationException(
                "Local Ollama is offline or unreachable at 127.0.0.1:11434. Start it, then retry.",
                error,
            )
        } catch (error: Exception) {
            throw StudioArtworkGenerationException(
                "The local model could not create a usable illustration. Retry with another model if needed.",
                error,
            )
        } finally {
            activeConnection = null
            connection.disconnect()
        }
    }

    private fun buildRequest(modelName: String, sourceId: String, description: String): JsonObject {
        return buildJsonObject {
            put("model", modelName)
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", StudioArtworkPrompt.system())
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", StudioArtworkPrompt.user(sourceId, description))
                })
            }
            put("format", JSON.parseToJsonElement(STUDIO_ARTWORK_JSON_SCHEMA))
            put("stream", false)
            put("think", false)
            putJsonObject("options") {
                put("temperature", 0.55)
            }
        }
    }

    private fun extractContent(response: String): String {
        val document = try {
            JSON.parseToJsonElement(response).jsonObject
        } catch (error: Exception) {
            throw StudioArtworkGenerationException("Ollama returned an unreadable response.", error)
        }
        val message = document["message"] as? JsonObject
        val content = (message?.get("content") as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
        if (content.isNullOrBlank()) {
            throw StudioArtworkGenerationException("Ollama returned no illustration.")
        }
        return content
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
                throw StudioArtworkGenerationException("The model response was too large.")
            }
        }
        return result.toString()
    }

    companion object {
        private const val DEFAULT_ENDPOINT = "http://127.0.0.1:11434/api/chat"
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val MAX_RESPONSE_CHARS = 64_000
        private const val MAX_ERROR_CHARS = 2_000
        private val JSON = Json { isLenient = false }
    }
}
