package com.agentshelf.app.viewmodel

import com.agentshelf.app.model.CatalogRelease
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryInstallStateTest {
    private val release = CatalogRelease(
        id = "rel_1",
        packageName = "com.example.notes",
        versionCode = 2,
        versionName = "2.0",
        releaseNotes = "",
        sha256 = "a".repeat(64),
        signerSha256 = "b".repeat(64),
        approvedAt = "now",
        brief = "",
        category = null,
    )

    @Test
    fun currentInstallRequiresVersionAndMatchingSignerLineage() {
        val installed = InstalledAppState("com.example.notes", 2, "2.0", setOf("b".repeat(64)))
        assertTrue(isCurrentInstall(installed, release))
        assertFalse(isCurrentInstall(installed.copy(signerSha256 = setOf("c".repeat(64))), release))
        assertFalse(isCurrentInstall(installed.copy(versionCode = 1), release))
        assertFalse(isCurrentInstall(null, release))
    }
}
