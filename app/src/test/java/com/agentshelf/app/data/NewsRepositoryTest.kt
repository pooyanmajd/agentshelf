package com.agentshelf.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class NewsRepositoryTest {
    private class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
        val values = initial.toMutableMap()
        override fun getString(key: String): String? = values[key]
        override fun values(): Map<String, String> = values.toMap()
        override fun putString(key: String, value: String) {
            values[key] = value
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    private class FakeClient(private val document: String) : NewsHttpClient {
        override fun fetch(url: String): String = document
    }

    private val rss = """
        <rss><channel>
          <item>
            <title><![CDATA[North &amp; South meet]]></title>
            <link>https://example.com/story</link>
            <description><![CDATA[<p>A short preview.</p>]]></description>
            <pubDate>Thu, 04 Dec 2026 10:00:00 GMT</pubDate>
          </item>
          <item>
            <title>Insecure link</title>
            <link>http://example.com/old</link>
          </item>
        </channel></rss>
    """.trimIndent()

    @Test
    fun parsesBoundedRssItemsAndDecodesText() {
        val items = RssFeedParser.parse(rss)

        assertEquals(1, items.size)
        assertEquals("North & South meet", items.single().title)
        assertEquals("A short preview.", items.single().summary)
        assertEquals("https://example.com/story", items.single().link)
    }

    @Test
    fun refreshCachesAFeedForOfflineReopen() {
        val cache = MemoryStore()
        val online = NewsRepository(cache, FakeClient(rss), now = { 1_234L })

        val refreshed = online.refresh("bbc-sport")
        val reopened = NewsRepository(cache, FakeClient("")).cached("bbc-sport")

        assertEquals(1, refreshed.items.size)
        assertEquals(1_234L, reopened?.fetchedAt)
        assertEquals("North & South meet", reopened?.items?.single()?.title)
    }

    @Test
    fun rejectsEmptyFeedInsteadOfInventingItems() {
        val repository = NewsRepository(MemoryStore(), FakeClient("<rss><channel></channel></rss>"))

        assertThrows(NewsException::class.java) {
            repository.refresh("bbc-news")
        }
    }

    @Test
    fun ignoresMalformedCachedFeed() {
        val cache = MemoryStore(mapOf("news.cache.bbc-news" to "not json"))
        val repository = NewsRepository(cache, FakeClient(rss))

        assertNull(repository.cached("bbc-news"))
    }

    @Test
    fun rejectsMismatchedSourceAndUnsafeLinksWhenReopeningCache() {
        val cache = MemoryStore()
        val repository = NewsRepository(cache, FakeClient(rss))
        repository.refresh("bbc-news")
        val key = "news.cache.bbc-news"
        val valid = requireNotNull(cache.getString(key))
        cache.putString(key, valid.replace("bbc-news", "bbc-sport"))
        assertNull(repository.cached("bbc-news"))
        cache.putString(key, valid.replace("https://example.com/story", "file:///story"))
        assertNull(repository.cached("bbc-news"))
    }

    @Test
    fun rejectsOversizedRssDocument() {
        assertThrows(NewsException::class.java) {
            RssFeedParser.parse("x".repeat(256_001))
        }
    }
}
