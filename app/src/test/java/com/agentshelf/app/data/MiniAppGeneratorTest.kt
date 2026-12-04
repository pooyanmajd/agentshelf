package com.agentshelf.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MiniAppGeneratorTest {
    @Test
    fun extractsDefinitionFromOllamaMessage() {
        val content = """{"title":"Match Day","screens":[{"title":"Score","components":[{"type":"counter","label":"Home"}]}]}"""
        val response = """{"message":{"role":"assistant","content":${jsonString(content)}}}"""

        assertEquals(content, OllamaResponseParser.extractContent(response))
    }

    @Test
    fun rejectsUnreadableOllamaResponse() {
        assertThrows(MiniAppGenerationException::class.java) {
            OllamaResponseParser.extractContent("not json")
        }
    }

    @Test
    fun rejectsMissingMessageContent() {
        assertThrows(MiniAppGenerationException::class.java) {
            OllamaResponseParser.extractContent("""{"message":{"role":"assistant"}}""")
        }
    }

    @Test
    fun rejectsNonTextMessageContent() {
        for (value in listOf("true", "23", "null")) {
            assertThrows(MiniAppGenerationException::class.java) {
                OllamaResponseParser.extractContent("""{"message":{"content":$value}}""")
            }
        }
    }

    private fun jsonString(value: String): String {
        return buildString {
            append('"')
            value.forEach { character ->
                when (character) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    else -> append(character)
                }
            }
            append('"')
        }
    }
}
