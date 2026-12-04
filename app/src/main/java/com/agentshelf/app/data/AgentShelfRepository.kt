package com.agentshelf.app.data

import com.agentshelf.app.BuildConfig
import com.agentshelf.app.model.CatalogRelease
import com.agentshelf.app.model.CatalogSnapshot
import com.agentshelf.app.model.DownloadedApk
import com.agentshelf.app.model.PendingReview
import com.agentshelf.app.model.RequestsSnapshot
import com.agentshelf.app.model.ReviewsSnapshot
import com.agentshelf.app.model.StoreRequest
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

interface AgentShelfRepository {
    val catalog: StateFlow<CatalogSnapshot>
    val requests: StateFlow<RequestsSnapshot>
    val reviews: StateFlow<ReviewsSnapshot>
    suspend fun refreshCatalog()
    suspend fun refreshRequests()
    suspend fun refreshReviews()
    suspend fun createRequest(brief: String, category: String?): Result<String>
    suspend fun cancelRequest(id: String): Result<Unit>
    suspend fun review(id: String, decision: String, feedback: String): Result<Unit>
    suspend fun downloadRelease(release: CatalogRelease): Result<DownloadedApk>
}

class HttpAgentShelfRepository(
    private val cache: LocalCache,
    private val baseUrl: String = BuildConfig.API_BASE_URL,
    private val token: String = BuildConfig.LOCAL_OWNER_TOKEN,
) : AgentShelfRepository {
    private val _catalog = MutableStateFlow(CatalogSnapshot(releases = decodeCatalog(cache.get(CATALOG))))
    private val _requests = MutableStateFlow(RequestsSnapshot(requests = decodeRequests(cache.get(REQUESTS))))
    private val _reviews = MutableStateFlow(ReviewsSnapshot(reviews = decodeReviews(cache.get(REVIEWS))))
    override val catalog: StateFlow<CatalogSnapshot> = _catalog.asStateFlow()
    override val requests: StateFlow<RequestsSnapshot> = _requests.asStateFlow()
    override val reviews: StateFlow<ReviewsSnapshot> = _reviews.asStateFlow()

    override suspend fun refreshCatalog() = refreshCatalogInternal()
    override suspend fun refreshRequests() = refreshRequestsInternal()
    override suspend fun refreshReviews() = refreshReviewsInternal()

    private suspend fun refreshCatalogInternal() = withContext(Dispatchers.IO) {
        _catalog.value = _catalog.value.copy(isLoading = true, error = null)
        runCatching { getJson("/v1/catalog").getJSONArray("items") }
            .onSuccess { items ->
                cache.put(CATALOG, items.toString())
                _catalog.value = CatalogSnapshot(releases = parseCatalog(items))
            }
            .onFailure { error ->
                _catalog.value = _catalog.value.copy(
                    isLoading = false,
                    isOffline = _catalog.value.releases.isNotEmpty(),
                    error = error.readableMessage(),
                )
            }
        Unit
    }

    private suspend fun refreshRequestsInternal() = withContext(Dispatchers.IO) {
        _requests.value = _requests.value.copy(isLoading = true, error = null)
        runCatching { getJson("/v1/requests").getJSONArray("items") }
            .onSuccess { items ->
                cache.put(REQUESTS, items.toString())
                _requests.value = RequestsSnapshot(requests = parseRequests(items))
            }
            .onFailure { error ->
                _requests.value = _requests.value.copy(
                    isLoading = false,
                    isOffline = _requests.value.requests.isNotEmpty(),
                    error = error.readableMessage(),
                )
            }
        Unit
    }

    private suspend fun refreshReviewsInternal() = withContext(Dispatchers.IO) {
        _reviews.value = _reviews.value.copy(isLoading = true, error = null)
        runCatching { getJson("/v1/reviews/pending").getJSONArray("items") }
            .onSuccess { items ->
                cache.put(REVIEWS, items.toString())
                _reviews.value = ReviewsSnapshot(reviews = parseReviews(items))
            }
            .onFailure { error ->
                _reviews.value = _reviews.value.copy(
                    isLoading = false,
                    isOffline = _reviews.value.reviews.isNotEmpty(),
                    error = error.readableMessage(),
                )
            }
        Unit
    }

    override suspend fun createRequest(brief: String, category: String?): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().put("brief", brief)
                if (!category.isNullOrBlank()) payload.put("category", category)
                val item = requestJson("POST", "/v1/requests", payload).getString("id")
                refreshRequestsInternal()
                item
            }
        }

    override suspend fun cancelRequest(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requestJson("POST", "/v1/requests/$id/cancel", JSONObject())
            refreshRequestsInternal()
            Unit
        }
    }

    override suspend fun review(id: String, decision: String, feedback: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requestJson(
                    "POST", "/v1/submissions/$id/review",
                    JSONObject().put("decision", decision).put("feedback", feedback),
                )
                refreshReviewsInternal()
                refreshCatalogInternal()
                refreshRequestsInternal()
                Unit
            }
        }

    override suspend fun downloadRelease(release: CatalogRelease): Result<DownloadedApk> =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection = open("/v1/releases/${release.id}/download", "GET")
                val code = connection.responseCode
                if (code !in 200..299) {
                    val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }
                    throw ApiException(code, errorBody)
                }
                val bytes = connection.inputStream.use { readLimited(it, MAX_APK_BYTES) }
                val actualHash = verifyDownloadedApk(
                    bytes = bytes,
                    expectedHash = release.sha256,
                    expectedPackage = release.packageName,
                    responseHash = connection.getHeaderField("X-AgentShelf-SHA256"),
                    responsePackage = connection.getHeaderField("X-AgentShelf-Package"),
                )
                DownloadedApk(bytes, actualHash, release.packageName)
            }
        }

    private fun getJson(path: String): JSONObject = requestJson("GET", path, null)

    private fun requestJson(method: String, path: String, payload: JSONObject?): JSONObject {
        val connection = open(path, method)
        if (payload != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw ApiException(code, text)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun open(path: String, method: String): HttpURLConnection =
        (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }

    private fun parseCatalog(items: JSONArray): List<CatalogRelease> = buildList {
        for (index in 0 until items.length()) {
            val item = items.getJSONObject(index)
            add(
                CatalogRelease(
                    id = item.getString("id"),
                    packageName = item.getString("package_name"),
                    versionCode = item.getLong("version_code"),
                    versionName = item.getString("version_name"),
                    releaseNotes = item.optString("release_notes"),
                    sha256 = item.getString("sha256"),
                    signerSha256 = item.getString("signer_sha256"),
                    approvedAt = item.getString("approved_at"),
                    brief = item.optString("brief"),
                    category = item.optString("category").takeIf { it.isNotBlank() && it != "null" },
                ),
            )
        }
    }

    private fun parseRequests(items: JSONArray): List<StoreRequest> = buildList {
        for (index in 0 until items.length()) {
            val item = items.getJSONObject(index)
            add(
                StoreRequest(
                    id = item.getString("id"),
                    brief = item.getString("brief"),
                    category = item.optString("category").takeIf { it.isNotBlank() && it != "null" },
                    status = item.getString("status"),
                    expectedPackage = item.optString("expected_package").takeIf { it.isNotBlank() && it != "null" },
                    claimedBy = item.optString("claimed_by").takeIf { it.isNotBlank() && it != "null" },
                    createdAt = item.getString("created_at"),
                ),
            )
        }
    }

    private fun parseReviews(items: JSONArray): List<PendingReview> = buildList {
        for (index in 0 until items.length()) {
            val item = items.getJSONObject(index)
            val permissions = runCatching {
                val array = JSONArray(item.optString("permissions_json", "[]"))
                List(array.length()) { index -> array.getString(index) }
            }.getOrDefault(emptyList())
            add(
                PendingReview(
                    id = item.getString("id"),
                    packageName = item.getString("package_name"),
                    versionCode = item.getLong("version_code"),
                    versionName = item.getString("version_name"),
                    appLabel = item.getString("app_label"),
                    permissions = permissions,
                    signerSha256 = item.getString("signer_sha256"),
                    sha256 = item.getString("sha256"),
                    sizeBytes = item.getLong("size_bytes"),
                    releaseNotes = item.optString("release_notes"),
                    publisherName = item.optString("publisher_name", "Publisher"),
                    brief = item.optString("brief"),
                ),
            )
        }
    }

    private fun decodeCatalog(raw: String?): List<CatalogRelease> =
        raw?.let { runCatching { parseCatalog(JSONArray(it)) }.getOrNull() }.orEmpty()

    private fun decodeRequests(raw: String?): List<StoreRequest> =
        raw?.let { runCatching { parseRequests(JSONArray(it)) }.getOrNull() }.orEmpty()

    private fun decodeReviews(raw: String?): List<PendingReview> =
        raw?.let { runCatching { parseReviews(JSONArray(it)) }.getOrNull() }.orEmpty()

    private fun Throwable.readableMessage(): String = when (this) {
        is ApiException -> "Server returned $statusCode"
        is IOException -> "The shelf is offline. Showing saved data."
        else -> message ?: "Something went wrong"
    }

    private class ApiException(val statusCode: Int, body: String?) :
        IOException(body?.let { "HTTP $statusCode: $it" } ?: "HTTP $statusCode")

    companion object {
        private const val CATALOG = "catalog"
        private const val REQUESTS = "requests"
        private const val REVIEWS = "reviews"
        private const val MAX_APK_BYTES = 30 * 1024 * 1024
    }
}

internal fun readLimited(stream: InputStream, limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(32 * 1024)
    var total = 0
    while (true) {
        val count = stream.read(buffer)
        if (count < 0) break
        total += count
        if (total > limit) throw IOException("Downloaded APK exceeds the size limit")
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

internal fun verifyDownloadedApk(
    bytes: ByteArray,
    expectedHash: String,
    expectedPackage: String,
    responseHash: String?,
    responsePackage: String?,
): String {
    val actualHash = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }
    if (responseHash.isNullOrBlank() || responsePackage.isNullOrBlank()) {
        throw IOException("Download response is missing integrity metadata")
    }
    if (actualHash != expectedHash || responseHash.lowercase() != expectedHash.lowercase()) {
        throw IOException("Downloaded APK failed its SHA-256 check")
    }
    if (responsePackage != expectedPackage) {
        throw IOException("Downloaded APK package does not match the approved release")
    }
    return actualHash
}
