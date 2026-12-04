package com.agentshelf.app.data

import com.agentshelf.app.model.ComponentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MiniAppValidatorTest {
    @Test
    fun acceptsOnlyBundledCoverImages() {
        val raw = """{"title":"My app","coverSourceId":"ocean","screens":[{"title":"Today","components":[{"type":"note","label":"Log"}]}]}"""
        assertEquals("ocean", MiniAppValidator.validate(raw).coverSourceId)
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(raw.replace("ocean", "missing-image"))
        }
    }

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

    @Test
    fun parsesExtendedComponentCatalog() {
        val definition = MiniAppValidator.validate(
            """
            {
              "title": "Match Weekend",
              "screens": [
                {
                  "title": "Briefing",
                  "components": [
                    {"type": "heading", "label": "Saturday"},
                    {
                      "type": "article",
                      "label": "Derby preview",
                      "body": "Two sides meet after a short turnaround.",
                      "source": "AgentShelf Desk",
                      "date": "2026-12-04"
                    },
                    {
                      "type": "fixtures",
                      "label": "Fixtures",
                      "items": [
                        {"title": "North FC vs South FC", "detail": "League", "value": "15:00", "status": "Scheduled"}
                      ]
                    },
                    {
                      "type": "table",
                      "label": "Standings",
                      "columns": ["Team", "Points"],
                      "rows": [["North FC", "24"], ["South FC", "21"]]
                    },
                    {"type": "single-choice", "label": "Travel", "options": ["Train", "Car"]},
                    {"type": "news", "label": "Latest headlines", "sourceId": "bbc-sport"},
                    {"type": "reminder", "label": "Leave for the match", "minutes": 45}
                  ]
                }
              ]
            }
            """.trimIndent(),
        )

        val components = definition.screens.single().components
        assertEquals(ComponentType.ARTICLE, components[1].type)
        assertEquals("AgentShelf Desk", components[1].source)
        assertEquals("24", components[3].rows.first().last())
        assertEquals(listOf("Train", "Car"), components[4].options)
        assertEquals("bbc-sport", components[5].sourceId)
        assertEquals(45, components[6].minutes)
    }

    @Test
    fun rejectsNewsSourceOutsideHostCatalog() {
        val error = assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """{"title":"News","screens":[{"title":"Main","components":[{"type":"news","label":"Headlines","sourceId":"model.example"}]}]}""",
            )
        }
        assertEquals(true, error.message.orEmpty().contains("Unsupported news source"))
    }

    @Test
    fun rejectsTableRowWithWrongCellCount() {
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """{"title":"Table","screens":[{"title":"Main","components":[{"type":"table","label":"Stats","columns":["A","B"],"rows":[["one"]]}]}]}""",
            )
        }
    }

    @Test
    fun rejectsReminderOutsideSupportedRange() {
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """{"title":"Reminder","screens":[{"title":"Main","components":[{"type":"reminder","label":"Too late","minutes":10081}]}]}""",
            )
        }
    }

    @Test
    fun rejectsLiveClaimForAuthoredScores() {
        val error = assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """{"title":"Score","screens":[{"title":"Main","components":[{"type":"scores","label":"Live score","items":[{"title":"Home","value":"1"}]}]}]}""",
            )
        }
        assertEquals(true, error.message.orEmpty().contains("cannot claim live status"))
    }
    @Test
    fun parsesHostOwnedImageSource() {
        val definition = MiniAppValidator.validate(
            """{"title":"Plant Studio","screens":[{"title":"Today","components":[{"type":"image","label":"A sunlit greenhouse","sourceId":"botanical"}]}]}""",
        )

        val image = definition.screens.single().components.single()
        assertEquals(ComponentType.IMAGE, image.type)
        assertEquals("A sunlit greenhouse", image.label)
        assertEquals("botanical", image.sourceId)
    }

    @Test
    fun validatesAndStripsKnownEditOrigins() {
        val previous = MiniAppValidator.validate(
            """{"title":"Notes","screens":[{"title":"Today","components":[{"type":"note","label":"Leaf notes"}]}]}""",
        )

        val edit = MiniAppValidator.validateEdit(
            raw = """{"title":"Notes","screens":[{"title":"Today","components":[{"type":"note","label":"Plant observations","originId":"origin-note"}]}]}""",
            previousDefinition = previous,
            previousControlIds = listOf(listOf("origin-note")),
        )

        assertEquals("Plant observations", edit.definition.screens.single().components.single().label)
        assertEquals(listOf(listOf("origin-note")), edit.originControlIds)
        assertEquals(false, edit.rawDefinition.contains("originId"))
    }

    @Test
    fun rejectsUnknownDuplicateAndTypeChangingEditOrigins() {
        val previous = MiniAppValidator.validate(
            """{"title":"Checks","screens":[{"title":"Today","components":[{"type":"check","label":"Done"},{"type":"note","label":"Notes"}]}]}""",
        )
        val previousIds = listOf(listOf("origin-check", "origin-note"))

        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validateEdit(
                """{"title":"Checks","screens":[{"title":"Today","components":[{"type":"check","label":"Done","originId":"missing"}]}]}""",
                previous,
                previousIds,
            )
        }
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validateEdit(
                """{"title":"Checks","screens":[{"title":"Today","components":[{"type":"check","label":"One","originId":"origin-check"},{"type":"check","label":"Two","originId":"origin-check"}]}]}""",
                previous,
                previousIds,
            )
        }
        assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validateEdit(
                """{"title":"Checks","screens":[{"title":"Today","components":[{"type":"counter","label":"Count","originId":"origin-note"}]}]}""",
                previous,
                previousIds,
            )
        }
    }

    @Test
    fun rejectsImageSourceOutsideHostCatalog() {
        val error = assertThrows(MiniAppValidationException::class.java) {
            MiniAppValidator.validate(
                """{"title":"Remote image","screens":[{"title":"Main","components":[{"type":"image","label":"Model image","sourceId":"https://example.com/photo.jpg"}]}]}""",
            )
        }
        assertEquals(true, error.message.orEmpty().contains("Unsupported image source"))
    }

}
