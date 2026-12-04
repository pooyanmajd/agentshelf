package com.agentshelf.app.ui

import com.agentshelf.app.model.StudioImageSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioImageTest {
    @Test
    fun coverMatchesCommonMiniAppSubjects() {
        assertEquals(StudioImageSources.STADIUM, studioCover("Football match tracker"))
        assertEquals(StudioImageSources.BOTANICAL, studioCover("Garden planner"))
        assertEquals(StudioImageSources.NEWSROOM, studioCover("Daily news digest"))
        assertEquals(StudioImageSources.MOUNTAINS, studioCover("Travel journal"))
        assertEquals(StudioImageSources.LIBRARY, studioCover("Book club notes"))
        assertEquals(StudioImageSources.KITCHEN, studioCover("Recipe box"))
        assertEquals(StudioImageSources.CITY, studioCover("Art gallery guide"))
        assertEquals(StudioImageSources.SPACE, studioCover("Space mission log"))
    }

    @Test
    fun unknownCoverIsStableAndSupported() {
        val first = studioCover("A quiet Sunday")
        assertEquals(first, studioCover("A quiet Sunday"))
        assertTrue(first in StudioImageSources.all)
    }

    @Test
    fun sampleSizeKeepsRequestedDetailWithoutFullDecode() {
        assertEquals(1, calculateStudioSampleSize(502, 333, 1_000, 600))
        assertEquals(4, calculateStudioSampleSize(4_000, 3_000, 1_000, 600))
        assertEquals(8, calculateStudioSampleSize(8_000, 6_000, 900, 500))
    }
}
