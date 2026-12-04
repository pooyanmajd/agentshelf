package com.agentshelf.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioArtworkTest {
    private val validScene = """
        {
          "background": "#102030",
          "shapes": [
            {"type":"rect","x":0,"y":0,"width":1,"height":0.55,"color":"#F2E8D5"},
            {"type":"circle","cx":0.72,"cy":0.3,"r":0.16,"color":"#D96B45","opacity":0.85},
            {"type":"polygon","points":[[0,1],[0.46,0.42],[1,1]],"color":"#264653"},
            {"type":"stroke","points":[[0.08,0.82],[0.92,0.82]],"width":0.012,"color":"#F2E8D5"}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesBoundedShapeAndPathScene() {
        val scene = PosterSceneParser.parse(validScene)

        assertEquals("#102030", scene.background)
        assertEquals(4, scene.shapes.size)
        assertTrue(scene.shapes[2] is PosterShape.Polygon)
        assertTrue(scene.shapes[3] is PosterShape.Stroke)
    }

    @Test
    fun rejectsMarkupAndUnknownSceneFields() {
        val svgScene = validScene.replaceFirst(
            "\"background\": \"#102030\",",
            "\"background\": \"#102030\", \"svg\": \"<svg></svg>\",",
        )

        assertThrows(IllegalArgumentException::class.java) {
            PosterSceneParser.parse(svgScene)
        }
    }

    @Test
    fun rejectsTextShapeAndUnboundedCoordinates() {
        val textShape = validScene.replaceFirst(
            "{\"type\":\"circle\",\"cx\":0.72,\"cy\":0.3,\"r\":0.16,\"color\":\"#D96B45\",\"opacity\":0.85}",
            "{\"type\":\"text\",\"value\":\"hello\",\"color\":\"#D96B45\"}",
        )
        assertThrows(IllegalArgumentException::class.java) {
            PosterSceneParser.parse(textShape)
        }

        val outOfBounds = validScene.replace("0.92", "1.2")
        assertThrows(IllegalArgumentException::class.java) {
            PosterSceneParser.parse(outOfBounds)
        }
    }

    @Test
    fun rejectsOversizedOrInvalidColorScenes() {
        assertThrows(IllegalArgumentException::class.java) {
            PosterSceneParser.parse(validScene.replace("#102030", "red"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PosterSceneParser.parse(" ".repeat(PosterSceneParser.MAX_SCENE_CHARS + 1))
        }
    }

    @Test
    fun cacheKeyIsDeterministicAndIsolatedByContent() {
        val first = StudioArtworkCache.keyFor("stadium", "Football match tracker")
        val normalized = StudioArtworkCache.keyFor(" STADIUM ", " football   match tracker ")

        assertEquals(first, normalized)
        assertNotEquals(first, StudioArtworkCache.keyFor("botanical", "Football match tracker"))
        assertNotEquals(first, StudioArtworkCache.keyFor("stadium", "Garden planner"))
    }

    @Test
    fun promptTruncatesDescriptionAndKeepsOnlyImageBrief() {
        val prompt = StudioArtworkPrompt.user("stadium", "x".repeat(1_000))

        assertTrue(prompt.contains("Image source: stadium"))
        assertTrue(prompt.length < 900)
    }
}
