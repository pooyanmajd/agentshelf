package com.agentshelf.app.data

import com.agentshelf.app.model.ComponentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MiniAppValidatorTest {
    @Test
    fun parsesFootballTracker() {
        val definition = MiniAppValidator.validate(
            """
            {
              "title": "Match Day",
              "screens": [
                {
                  "title": "Scoreboard",
                  "components": [
                    {"type": "counter", "label": "Home goals"},
                    {"type": "counter", "label": "Away goals"},
                    {"type": "check", "label": "Lineup confirmed"}
                  ]
                },
                {
                  "title": "Notes",
                  "components": [
                    {"type": "note", "label": "Match notes"}
                  ]
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("Match Day", definition.title)
        assertEquals(2, definition.screens.size)
        assertEquals(ComponentType.COUNTER, definition.screens[0].components[0].type)
        assertEquals(ComponentType.NOTE, definition.screens[1].components[0].type)
    }

    @Test
    fun parsesDistinctNonSportsApp() {
        val definition = MiniAppValidator.validate(
            """
            {
              "title": "Plant Care",
              "screens": [
                {
                  "title": "Today",
                  "components": [
                    {"type": "check", "label": "Water the basil"},
                    {"type": "note", "label": "Leaf observations"}
                  ]
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("Plant Care", definition.title)
        assertEquals("Water the basil", definition.screens.single().components.first().label)
    }

    @Test
    fun rejectsMalformedJson() {
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate("{\"title\":\"Broken\",\"screens\":[")
        }
    }

    @Test
    fun rejectsUnsupportedComponent() {
        val error = assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """
                {"title":"Chart","screens":[{"title":"Main","components":[{"type":"chart","label":"Trend"}]}]}
                """.trimIndent(),
            )
        }
        assertEquals(true, error.message.orEmpty().contains("Unsupported component"))
    }

    @Test
    fun rejectsUnknownFields() {
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """
                {"title":"Extra","screens":[{"title":"Main","components":[{"type":"text","label":"Hi","action":"run"}]}]}
                """.trimIndent(),
            )
        }
    }

    @Test
    fun rejectsOversizedDefinitionBeforeParsing() {
        val oversized = " ".repeat(MiniAppValidator.MAX_DEFINITION_BYTES) + "{}"
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(oversized)
        }
    }

    @Test
    fun rejectsTooManyScreens() {
        val screens = (1..7).joinToString(",") { index ->
            """{"title":"Screen $index","components":[{"type":"text","label":"Body"}]}"""
        }
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate("""{"title":"Large","screens":[$screens]}""")
        }
    }

    @Test
    fun rejectsLongLabel() {
        val label = "x".repeat(MiniAppValidator.MAX_LABEL_LENGTH + 1)
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """{"title":"Long","screens":[{"title":"Main","components":[{"type":"text","label":"$label"}]}]}""",
            )
        }
    }
}
