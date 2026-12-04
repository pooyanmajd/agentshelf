package com.agentshelf.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agentshelf.app.model.CatalogRelease
import com.agentshelf.app.model.PendingReview
import com.agentshelf.app.model.StoreRequest
import com.agentshelf.app.ui.components.EmptyBlock
import com.agentshelf.app.ui.components.LoadingBlock
import com.agentshelf.app.ui.components.MessageBanner
import com.agentshelf.app.ui.components.SectionTitle
import com.agentshelf.app.ui.components.StatusPill
import com.agentshelf.app.viewmodel.CreateUiState
import com.agentshelf.app.viewmodel.DiscoverUiState
import com.agentshelf.app.viewmodel.InstalledAppState
import com.agentshelf.app.viewmodel.LibraryUiState
import com.agentshelf.app.viewmodel.ReviewUiState
import com.agentshelf.app.viewmodel.isCurrentInstall

@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    onQueryChange: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { EditorialHero(state.catalog.releases.size) }
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search apps, packages or release notes") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
        }
        if (state.categories.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.category == null,
                        onClick = { onCategory(null) },
                        label = { Text("All") },
                    )
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = state.category == category,
                            onClick = { onCategory(category) },
                            label = { Text(category) },
                        )
                    }
                }
            }
        }
        state.catalog.isOffline.takeIf { it }?.let { item { MessageBanner("Offline. Saved catalog data is shown.") } }
        state.catalog.error?.let { error ->
            item { MessageBanner(error, isError = true) }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle("New on the shelf", eyebrow = "Discover")
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
        when {
            state.catalog.isLoading && state.catalog.releases.isEmpty() -> item { LoadingBlock("Loading the shelf") }
            state.visibleReleases.isEmpty() -> item {
                EmptyBlock(
                    title = if (state.catalog.releases.isEmpty()) "The shelf is ready" else "No matching apps",
                    body = if (state.catalog.releases.isEmpty()) {
                        "Create a request, review a publisher submission, and the first release will appear here."
                    } else {
                        "Try a different search or category."
                    },
                )
            }
            else -> items(state.visibleReleases, key = { it.id }) { release ->
                ReleaseCard(release)
            }
        }
    }
}

@Composable
private fun EditorialHero(releaseCount: Int) {
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                        ),
                    ),
                )
                .padding(26.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("AGENTSHELF", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Apps made for the way you work.",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(
                    "Brief an agent, review the signed build, and keep your own private catalog. " +
                        "$releaseCount release${if (releaseCount == 1) "" else "s"} on this shelf.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: CatalogRelease) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        release.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(release.packageName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("released")
            }
            Text(release.brief.ifBlank { "Built by an agent for this catalog." })
            Text(
                release.releaseNotes.ifBlank { "Maintenance release" },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("v${release.versionName} · ${release.versionCode}", style = MaterialTheme.typography.labelLarge)
                release.category?.let { AssistChip(onClick = {}, label = { Text(it) }) }
            }
        }
    }
}

@Composable
fun CreateScreen(
    state: CreateUiState,
    onBrief: (String) -> Unit,
    onCategory: (String) -> Unit,
    onCreate: () -> Unit,
    onCancel: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            SectionTitle("What should your agent make?", eyebrow = "Create")
            Spacer(Modifier.height(8.dp))
            Text(
                "Describe the outcome. A publisher claims the request, submits a signed APK, and you review it.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedTextField(
                value = state.brief,
                onValueChange = onBrief,
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                label = { Text("App brief") },
                supportingText = { Text("${state.brief.length}/1000") },
                shape = RoundedCornerShape(18.dp),
            )
        }
        item {
            OutlinedTextField(
                value = state.category,
                onValueChange = onCategory,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Category (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
        }
        item {
            Button(
                onClick = onCreate,
                enabled = state.brief.isNotBlank() && !state.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.isSubmitting) "Queueing…" else "Queue request")
            }
        }
        state.message?.let { message ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MessageBanner(message)
                    TextButton(onClick = onDismissMessage) { Text("Dismiss") }
                }
            }
        }
        state.requests.isOffline.takeIf { it }?.let { item { MessageBanner("Offline. Showing saved requests.") } }
        state.requests.error?.let { item { MessageBanner(it, isError = true) } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SectionTitle("Request timeline", eyebrow = "Activity")
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
        when {
            state.requests.isLoading && state.requests.requests.isEmpty() -> item { LoadingBlock("Loading requests") }
            state.requests.requests.isEmpty() -> item {
                EmptyBlock("No requests yet", "Your first brief will appear here with its claim and review timeline.")
            }
            else -> items(state.requests.requests, key = { it.id }) { request ->
                RequestTimelineCard(request, onCancel)
            }
        }
    }
}

@Composable
private fun RequestTimelineCard(request: StoreRequest, onCancel: (String) -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(request.id, style = MaterialTheme.typography.labelLarge)
                StatusPill(request.status)
            }
            Text(request.brief, style = MaterialTheme.typography.titleLarge)
            request.category?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            request.expectedPackage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (request.status in setOf("queued", "claimed", "changes_requested")) {
                OutlinedButton(onClick = { onCancel(request.id) }) { Text("Cancel request") }
            }
        }
    }
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onInstall: (CatalogRelease) -> Unit,
    onLaunch: (CatalogRelease) -> Unit,
    onManage: (CatalogRelease) -> Unit,
    onRefresh: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionTitle("Your installed shelf", eyebrow = "Library")
            Spacer(Modifier.height(8.dp))
            Text(
                "Downloads are hash-checked before Android shows its install confirmation.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.installOutcome?.let { outcome ->
            item { MessageBanner("${outcome.status}: ${outcome.message}", isError = outcome.status in FAILURE_STATES) }
        }
        state.message?.let { message ->
            item {
                Column {
                    MessageBanner(message)
                    TextButton(onClick = onDismissMessage) { Text("Dismiss") }
                }
            }
        }
        state.catalog.isOffline.takeIf { it }?.let { item { MessageBanner("Offline. Showing saved releases.") } }
        state.catalog.error?.let { item { MessageBanner(it, isError = true) } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SectionTitle("Available releases")
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
        when {
            state.catalog.isLoading && state.catalog.releases.isEmpty() -> item { LoadingBlock("Loading library") }
            state.catalog.releases.isEmpty() -> item {
                EmptyBlock("Nothing available", "Approved releases will appear here for installation and updates.")
            }
            else -> items(state.catalog.releases, key = { it.id }) { release ->
                LibraryReleaseCard(
                    release = release,
                    installing = state.installingReleaseId == release.id,
                    installed = state.installedApps[release.packageName],
                    onInstall = onInstall,
                    onLaunch = onLaunch,
                    onManage = onManage,
                )
            }
        }
    }
}

private val FAILURE_STATES = setOf("FAILED", "ABORTED", "BLOCKED", "CONFLICT", "INCOMPATIBLE", "INVALID_APK", "STORAGE_ERROR")

@Composable
private fun LibraryReleaseCard(
    release: CatalogRelease,
    installing: Boolean,
    installed: InstalledAppState?,
    onInstall: (CatalogRelease) -> Unit,
    onLaunch: (CatalogRelease) -> Unit,
    onManage: (CatalogRelease) -> Unit,
) {
    Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(release.packageName.substringAfterLast('.'), style = MaterialTheme.typography.titleLarge)
                    Text("Version ${release.versionName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("available")
            }
            Text(release.releaseNotes.ifBlank { "No release notes supplied." })
            Text("Signer ${release.signerSha256.take(16)}…", style = MaterialTheme.typography.bodyMedium)
            installed?.let { Text("Installed: ${it.versionName} (${it.versionCode})") }
            val current = isCurrentInstall(installed, release)
            val signerMismatch = installed != null && release.signerSha256 !in installed.signerSha256
            if (signerMismatch) {
                Text(
                    "The installed copy has a different signer. Uninstall it from Android settings before installing this release.",
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = { onManage(release) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Manage installed app")
                }
            } else {
                Button(
                    onClick = { if (current) onLaunch(release) else onInstall(release) },
                    enabled = !installing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            installing -> "Preparing install…"
                            current -> "Open"
                            installed != null -> "Update from ${installed.versionName}"
                            else -> "Install"
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ReviewScreen(
    state: ReviewUiState,
    onFeedback: (String) -> Unit,
    onDecision: (String, String) -> Unit,
    onRefresh: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionTitle("Publisher review", eyebrow = "Review")
            Spacer(Modifier.height(8.dp))
            Text(
                "Approval publishes this exact signed release. Rejection and change requests return feedback.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.message?.let { message ->
            item {
                Column {
                    MessageBanner(message)
                    TextButton(onClick = onDismissMessage) { Text("Dismiss") }
                }
            }
        }
        state.reviews.isOffline.takeIf { it }?.let { item { MessageBanner("Offline. Showing saved reviews.") } }
        state.reviews.error?.let { item { MessageBanner(it, isError = true) } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SectionTitle("Pending releases")
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
        if (state.reviews.reviews.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = state.feedback,
                    onValueChange = onFeedback,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Feedback for rejection or changes") },
                    minLines = 2,
                    shape = RoundedCornerShape(18.dp),
                )
            }
        }
        when {
            state.reviews.isLoading && state.reviews.reviews.isEmpty() -> item { LoadingBlock("Loading reviews") }
            state.reviews.reviews.isEmpty() -> item {
                EmptyBlock("No releases waiting", "Publisher submissions will appear here with signer and permission evidence.")
            }
            else -> items(state.reviews.reviews, key = { it.id }) { review ->
                ReviewCard(review, state.reviewingId != null, state.feedback, onDecision)
            }
        }
    }
}

@Composable
private fun ReviewCard(
    review: PendingReview,
    reviewing: Boolean,
    feedback: String,
    onDecision: (String, String) -> Unit,
) {
    Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(review.appLabel, style = MaterialTheme.typography.titleLarge)
                    Text(review.packageName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill("pending")
            }
            Text("Version ${review.versionName} (${review.versionCode}) · ${review.sizeBytes / 1024} KB")
            Text("Publisher: ${review.publisherName}", fontWeight = FontWeight.SemiBold)
            Text("Brief: ${review.brief}")
            HorizontalDivider()
            LabeledEvidence("APK SHA-256", review.sha256)
            LabeledEvidence("Signer SHA-256", review.signerSha256)
            Text(
                if (review.permissions.isEmpty()) "Declared permissions: none" else
                    "Declared permissions: ${review.permissions.joinToString()}",
            )
            Text("Release notes: ${review.releaseNotes.ifBlank { "None" }}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onDecision(review.id, "approve") }, enabled = !reviewing) { Text("Approve") }
                OutlinedButton(
                    onClick = { onDecision(review.id, "needs_changes") },
                    enabled = !reviewing && feedback.isNotBlank(),
                ) { Text("Changes") }
                TextButton(
                    onClick = { onDecision(review.id, "reject") },
                    enabled = !reviewing && feedback.isNotBlank(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Reject") }
            }
        }
    }
}

@Composable
private fun LabeledEvidence(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
