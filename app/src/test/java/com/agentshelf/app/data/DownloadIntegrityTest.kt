package com.agentshelf.app.data

import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DownloadIntegrityTest {
    private val apk = "signed-apk".toByteArray()
    private val digest = MessageDigest.getInstance("SHA-256").digest(apk)
        .joinToString("") { "%02x".format(it) }

    @Test
    fun acceptsOnlyMatchingHashAndPackageMetadata() {
        val actual = verifyDownloadedApk(
            apk, digest, "com.example.app", digest, "com.example.app",
        )
        assertEquals(digest, actual)
        assertThrows(IOException::class.java) {
            verifyDownloadedApk(apk, digest, "com.example.app", null, "com.example.app")
        }
        assertThrows(IOException::class.java) {
            verifyDownloadedApk(apk, digest, "com.example.app", digest, "com.example.other")
        }
        assertThrows(IOException::class.java) {
            verifyDownloadedApk(apk, "0".repeat(64), "com.example.app", digest, "com.example.app")
        }
    }

    @Test
    fun rejectsOversizedAndTruncatedStreamsAtTheCallerLimit() {
        assertEquals("abc", readLimited(ByteArrayInputStream("abc".toByteArray()), 3).decodeToString())
        assertThrows(IOException::class.java) {
            readLimited(ByteArrayInputStream("abcd".toByteArray()), 3)
        }
    }
}
