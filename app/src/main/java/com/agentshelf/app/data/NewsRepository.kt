package com.agentshelf.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection

data class CuratedNewsSource(
    val id: String,
    val name: String,
    val topic: String,
    val feedUrl: String,
)

object NewsSources {
    val Sports = CuratedNewsSource(
        id = "bbc-sport",
        name = "BBC Sport",
        topic = "Sports",
        feedUrl = "https://feeds.bbci.co.uk/sport/rss.xml",
    )
    val General = CuratedNewsSource(
        id = "bbc-news",
        name = "BBC News",
        topic = "General news",
        feedUrl = "https://feeds.bbci.co.uk/news/rss.xml",
    )
    val all = listOf(Sports, General)

    fun byId(id: String): CuratedNewsSource? = all.firstOrNull { it.id == id }
}

data class NewsItem(
    val title: String,
    val link: String,
    val summary: String?,
    val published: String?,
)

data class NewsFeed(
    val sourceId: String,
    val sourceName: String,
    val items: List<NewsItem>,
    val fetchedAt: Long,
)

class NewsException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface NewsHttpClient {
    fun fetch(url: String): String
}

class HttpsNewsHttpClient : NewsHttpClient {
    override fun fetch(url: String): String {
        val connection = try {
            URI(url).toURL().openConnection() as HttpsURLConnection
        } catch (error: Exception) {
            throw NewsException("The news source address is unavailable.", error)
        }
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
            connection.setRequestProperty("User-Agent", "AgentShelf/1.0")
            val status = connection.responseCode
            if (status !in 200..299) {
                connection.errorStream?.use { it.readBytesLimited(MAX_DOCUMENT_BYTES) }
                throw NewsException("The news source returned HTTP $status.")
            }
            return connection.inputStream.use { it.readBytesLimited(MAX_DOCUMENT_BYTES).toString(Charsets.UTF_8) }
        } catch (error: NewsException) {
            throw error
        } catch (error: Exception) {
            throw NewsException("Couldn’t reach the news source. Check your connection and retry.", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readBytesLimited(maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) {
                throw NewsException("The news source response was too large.")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_DOCUMENT_BYTES = 256_000
    }
}

class NewsRepository(
    private val cache: KeyValueStore,
    private val client: NewsHttpClient = HttpsNewsHttpClient(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun cached(sourceId: String): NewsFeed? {
        val source = NewsSources.byId(sourceId) ?: return null
        val raw = cache.getString(cacheKey(sourceId)) ?: return null
        return decodeFeed(raw, source)
    }

    fun refresh(sourceId: String): NewsFeed {
        val source = NewsSources.byId(sourceId)
            ?: throw NewsException("This news source is not part of the host catalog.")
        val document = client.fetch(source.feedUrl)
        val items = RssFeedParser.parse(document)
        if (items.isEmpty()) {
            throw NewsException("${source.name} has no headlines available right now.")
        }
        val feed = NewsFeed(
            sourceId = source.id,
            sourceName = source.name,
            items = items,
            fetchedAt = now(),
        )
        cache.putString(cacheKey(source.id), encodeFeed(feed))
        return feed
    }

    internal fun cacheKey(sourceId: String): String = "$CACHE_PREFIX$sourceId"

    private fun encodeFeed(feed: NewsFeed): String = buildJsonObject {
        put("sourceId", feed.sourceId)
        put("sourceName", feed.sourceName)
        put("fetchedAt", feed.fetchedAt)
        put("items", buildJsonArray {
            feed.items.forEach { item ->
                add(buildJsonObject {
                    put("title", item.title)
                    put("link", item.link)
                    item.summary?.let { put("summary", it) }
                    item.published?.let { put("published", it) }
                })
            }
        })
    }.toString()

    private fun decodeFeed(raw: String, source: CuratedNewsSource): NewsFeed? {
        if (raw.length > MAX_CACHED_FEED_CHARS) return null
        val document = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        if (document.string("sourceId") != source.id) return null
        val fetchedAt = document.long("fetchedAt") ?: return null
        val items = (document["items"] as? JsonArray)?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val title = item.string("title") ?: return@mapNotNull null
            val link = item.string("link")?.takeIf(::isHttpsStory) ?: return@mapNotNull null
            NewsItem(
                title = title,
                link = link,
                summary = item.string("summary"),
                published = item.string("published"),
            )
        }.orEmpty()
        if (items.isEmpty()) return null
        return NewsFeed(source.id, source.name, items, fetchedAt)
    }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.long(name: String): Long? =
        (this[name] as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toLongOrNull()

    companion object {
        private const val CACHE_PREFIX = "news.cache."
        private const val MAX_CACHED_FEED_CHARS = 100_000
    }
}

object RssFeedParser {
    private const val MAX_DOCUMENT_CHARS = 256_000
    private const val MAX_ITEMS = 20
    private const val MAX_TITLE_CHARS = 200
    private const val MAX_SUMMARY_CHARS = 400
    private const val MAX_LINK_CHARS = 600
    private val itemPattern = Regex("<item\\b[^>]*>(.*?)</item>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val tagPattern = Regex("<[^>]+>")
    private val entityPattern = Regex("&(#x?[0-9a-fA-F]+|amp|lt|gt|quot|apos|nbsp);")

    fun parse(document: String): List<NewsItem> {
        if (document.length > MAX_DOCUMENT_CHARS) {
            throw NewsException("The news source response was too large.")
        }
        return itemPattern.findAll(document)
            .take(MAX_ITEMS)
            .mapNotNull { match ->
                val block = match.groupValues[1]
                val title = cleanText(extractTag(block, "title"), MAX_TITLE_CHARS)
                    ?: return@mapNotNull null
                val link = cleanText(extractTag(block, "link"), MAX_LINK_CHARS)
                    ?.takeIf(::isHttpsStory)
                    ?: return@mapNotNull null
                NewsItem(
                    title = title,
                    link = link,
                    summary = cleanText(extractTag(block, "description"), MAX_SUMMARY_CHARS),
                    published = cleanText(extractTag(block, "pubDate"), 80),
                )
            }
            .toList()
    }

    private fun extractTag(block: String, tag: String): String? {
        val pattern = Regex("<$tag\\b[^>]*>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return pattern.find(block)?.groupValues?.get(1)
    }

    private fun cleanText(value: String?, maxLength: Int): String? {
        val withoutCdata = value
            ?.replace(Regex("^<!\\[CDATA\\["), "")
            ?.replace(Regex("\\]\\]>$"), "")
            ?: return null
        val withoutTags = tagPattern.replace(withoutCdata, " ")
        val decoded = decodeEntities(withoutTags)
        val normalized = decoded.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return null
        return normalized.take(maxLength)
    }

    private fun decodeEntities(value: String): String = entityPattern.replace(value) { match ->
        val entity = match.groupValues[1]
        when {
            entity == "amp" -> "&"
            entity == "lt" -> "<"
            entity == "gt" -> ">"
            entity == "quot" -> "\""
            entity == "apos" -> "'"
            entity == "nbsp" -> " "
            entity.startsWith("#x", ignoreCase = true) ->
                entity.drop(2).toIntOrNull(16)?.let(::decodeCodePoint) ?: match.value
            entity.startsWith("#") ->
                entity.drop(1).toIntOrNull()?.let(::decodeCodePoint) ?: match.value
            else -> match.value
        }
    }

    private fun decodeCodePoint(codePoint: Int): String? {
        if (!Character.isValidCodePoint(codePoint)) return null
        return String(Character.toChars(codePoint))
    }
}

private fun isHttpsStory(link: String): Boolean = runCatching {
    val uri = URI(link)
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
}.getOrDefault(false)
