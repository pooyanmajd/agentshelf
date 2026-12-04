package com.agentshelf.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.agentshelf.app.model.CatalogRelease
import com.agentshelf.app.model.CatalogSnapshot
import com.agentshelf.app.model.PendingReview
import com.agentshelf.app.model.RequestsSnapshot
import com.agentshelf.app.model.ReviewsSnapshot
import com.agentshelf.app.model.StoreRequest
import com.agentshelf.app.ui.theme.AgentShelfTheme
import com.agentshelf.app.viewmodel.CreateUiState
import com.agentshelf.app.viewmodel.DiscoverUiState
import com.agentshelf.app.viewmodel.LibraryUiState
import com.agentshelf.app.viewmodel.ReviewUiState

private val sampleRelease = CatalogRelease(
    id = "rel_1",
    packageName = "com.agentshelf.fixture",
    versionCode = 2,
    versionName = "2.0",
    releaseNotes = "Keeps notes between updates and adds a calmer editor.",
    sha256 = "a".repeat(64),
    signerSha256 = "b".repeat(64),
    approvedAt = "2026-12-03T12:00:00Z",
    brief = "A private notes app for quick thoughts",
    category = "Productivity",
)

private val sampleRequest = StoreRequest(
    id = "req_1",
    brief = "A private notes app for quick thoughts",
    category = "Productivity",
    status = "claimed",
    expectedPackage = "com.agentshelf.fixture",
    claimedBy = "publisher-1",
    createdAt = "2026-12-03T12:00:00Z",
)

private val sampleReview = PendingReview(
    id = "sub_1",
    packageName = "com.agentshelf.fixture",
    versionCode = 2,
    versionName = "2.0",
    appLabel = "Shelf Notes",
    permissions = emptyList(),
    signerSha256 = "b".repeat(64),
    sha256 = "a".repeat(64),
    sizeBytes = 180_000,
    releaseNotes = "Second signed release",
    publisherName = "Savant Builder",
    brief = "A private notes app",
)

@Preview(name = "Discover launch", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DiscoverLaunchPreview() {
    AgentShelfTheme { DiscoverScreen(DiscoverUiState(), {}, {}, {}) }
}

@Preview(name = "Discover populated", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DiscoverPopulatedPreview() {
    AgentShelfTheme {
        DiscoverScreen(DiscoverUiState(CatalogSnapshot(releases = listOf(sampleRelease))), {}, {}, {})
    }
}

@Preview(name = "Discover loading", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DiscoverLoadingPreview() {
    AgentShelfTheme { DiscoverScreen(DiscoverUiState(CatalogSnapshot(isLoading = true)), {}, {}, {}) }
}

@Preview(name = "Discover error", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DiscoverErrorPreview() {
    AgentShelfTheme {
        DiscoverScreen(DiscoverUiState(CatalogSnapshot(error = "The shelf is offline. Showing saved data.")), {}, {}, {})
    }
}

@Preview(name = "Create populated", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun CreatePreview() {
    AgentShelfTheme {
        CreateScreen(
            CreateUiState(requests = RequestsSnapshot(requests = listOf(sampleRequest)), brief = "A tiny habit tracker"),
            {}, {}, {}, {}, {}, {},
        )
    }
}

@Preview(name = "Library populated", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun LibraryPreview() {
    AgentShelfTheme {
        LibraryScreen(LibraryUiState(CatalogSnapshot(releases = listOf(sampleRelease))), {}, {}, {}, {}, {})
    }
}

@Preview(name = "Review populated", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ReviewPreview() {
    AgentShelfTheme {
        ReviewScreen(ReviewUiState(ReviewsSnapshot(reviews = listOf(sampleReview))), {}, { _, _ -> }, {}, {})
    }
}

@Preview(name = "Review empty", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ReviewEmptyPreview() {
    AgentShelfTheme { ReviewScreen(ReviewUiState(), {}, { _, _ -> }, {}, {}) }
}
