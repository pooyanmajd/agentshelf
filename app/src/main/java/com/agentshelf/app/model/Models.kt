package com.agentshelf.app.model

data class CatalogRelease(
    val id: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val releaseNotes: String,
    val sha256: String,
    val signerSha256: String,
    val approvedAt: String,
    val brief: String,
    val category: String?,
)

data class StoreRequest(
    val id: String,
    val brief: String,
    val category: String?,
    val status: String,
    val expectedPackage: String?,
    val claimedBy: String?,
    val createdAt: String,
)

data class PendingReview(
    val id: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val appLabel: String,
    val permissions: List<String>,
    val signerSha256: String,
    val sha256: String,
    val sizeBytes: Long,
    val releaseNotes: String,
    val publisherName: String,
    val brief: String,
)

data class DownloadedApk(
    val bytes: ByteArray,
    val sha256: String,
    val packageName: String,
)

data class CatalogSnapshot(
    val releases: List<CatalogRelease> = emptyList(),
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
)

data class RequestsSnapshot(
    val requests: List<StoreRequest> = emptyList(),
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
)

data class ReviewsSnapshot(
    val reviews: List<PendingReview> = emptyList(),
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
)
