package com.agentshelf.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.agentshelf.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agentshelf.app.model.SavedMiniApp

@Composable
private fun ShelfStillLife() {
    Image(
        painter = painterResource(R.drawable.shelf_folios),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().aspectRatio(2.25f),
    )
}

@Composable
fun WelcomeScreen(
    deviceCredentialsAvailable: Boolean,
    onDeviceCredentials: () -> Unit,
    onContinueAsGuest: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
    ) {
        val wide = maxWidth >= 760.dp
        if (wide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(64.dp),
            ) {
                Column(
                    modifier = Modifier.weight(0.9f),
                    verticalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    ShelfStillLife()
                    Text("AgentShelf", style = MaterialTheme.typography.displayLarge)
                    Text(
                        "Turn an idea into a mini app, then keep it here.",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                WelcomeActions(
                    deviceCredentialsAvailable = deviceCredentialsAvailable,
                    onDeviceCredentials = onDeviceCredentials,
                    onContinueAsGuest = onContinueAsGuest,
                    modifier = Modifier.weight(1.1f).widthIn(max = 560.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 30.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShelfMonogram(size = 52.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("AgentShelf", style = MaterialTheme.typography.headlineMedium)
                }
                ShelfStillLife()
                Text(
                    "Your personal\napp shelf.",
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(
                    "Turn an idea into a mini app, then keep it here.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                WelcomeActions(
                    deviceCredentialsAvailable = deviceCredentialsAvailable,
                    onDeviceCredentials = onDeviceCredentials,
                    onContinueAsGuest = onContinueAsGuest,
                )
            }
        }
    }
}

@Composable
private fun WelcomeActions(
    deviceCredentialsAvailable: Boolean,
    onDeviceCredentials: () -> Unit,
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PrimaryAction(
                text = "Sign in with screen lock",
                onClick = onDeviceCredentials,
                enabled = deviceCredentialsAvailable,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!deviceCredentialsAvailable) {
                Text(
                    "Add a screen lock in Android settings to use device credentials.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SecondaryAction(
                text = "Continue as guest",
                onClick = onContinueAsGuest,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Both options open the shelf stored on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ShelfScreen(
    state: ShelfUiState,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onDismissError: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 300.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ShelfStillLife()
                BoxWithConstraints {
                    if (maxWidth < 520.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            ShelfHeadingText(state)
                            PrimaryAction(
                                text = "Create",
                                onClick = onCreate,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            ShelfHeadingText(state, modifier = Modifier.weight(1f))
                            PrimaryAction(text = "Create", onClick = onCreate)
                        }
                    }
                }
                EditorialDivider(Modifier.padding(top = 8.dp))
            }
        }

        state.error?.let { error ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                ErrorNotice(
                    message = error,
                    onDismiss = onDismissError,
                )
            }
        }

        if (state.apps.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyShelf(onCreate)
            }
        } else {
            items(state.apps, key = { it.id }) { app ->
                MiniAppShelfCard(app, onClick = { onOpen(app.id) })
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ShelfHeadingText(
    state: ShelfUiState,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text("Your mini apps", style = MaterialTheme.typography.displaySmall)
        Text(
            if (state.apps.isEmpty()) {
                "Nothing saved yet."
            } else {
                "${state.apps.size} saved ${if (state.apps.size == 1) "app" else "apps"} on this device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyShelf(onCreate: () -> Unit) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
    ) {
        val wide = maxWidth >= 620.dp
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
        ) {
            if (wide) {
                Row(
                    modifier = Modifier.padding(30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(34.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 7.dp, height = 112.dp)
                            .background(MaterialTheme.colorScheme.secondary),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Create your first mini app", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Try a match tracker, a reading journal, or an idea of your own.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PrimaryAction(text = "Start creating", onClick = onCreate)
                }
            } else {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .height(5.dp)
                            .background(MaterialTheme.colorScheme.secondary),
                    )
                    Text("Create your first mini app", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Try a match tracker, a reading journal, or an idea of your own.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryAction(
                        text = "Start creating",
                        onClick = onCreate,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniAppShelfCard(
    app: SavedMiniApp,
    onClick: () -> Unit,
) {
    val componentCount = app.definition.screens.sumOf { it.components.size }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                ShelfMonogram(size = 34.dp, filled = false)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.secondary),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    app.definition.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${app.definition.screens.size} ${if (app.definition.screens.size == 1) "screen" else "screens"} · $componentCount controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Open",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Saved locally",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateScreen(
    state: ShelfUiState,
    onBriefChange: (String) -> Unit,
    onCreate: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("Create")
            Text("What should it do?", style = MaterialTheme.typography.displaySmall)
            Text(
                "Describe what you want to track, write, or remember.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = state.brief,
            onValueChange = onBriefChange,
            modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
            enabled = !state.isGenerating,
            placeholder = {
                Text("A football match tracker with scores, check-offs, and match notes")
            },
            minLines = 5,
            maxLines = 9,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Try",
                modifier = Modifier.padding(vertical = 12.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AssistChip(onClick = { onBriefChange("A football match tracker") }, label = { Text("Match day") })
            AssistChip(onClick = { onBriefChange("A plant care checklist") }, label = { Text("Plant care") })
            AssistChip(onClick = { onBriefChange("A reading log with notes") }, label = { Text("Reading log") })
        }

        PrimaryAction(
            text = if (state.isGenerating) "Building your mini app" else "Generate mini app",
            onClick = onCreate,
            enabled = state.brief.isNotBlank(),
            loading = state.isGenerating,
            modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
        )

        if (state.isGenerating) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Text(
                    "Generating with ${state.modelName}. The brief stays here if you need to retry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.error?.let { error ->
            ErrorNotice(
                message = error,
                modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
                onRetry = if (state.brief.isNotBlank() && !state.isGenerating) onCreate else null,
                onDismiss = onDismissError,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Model · ${state.modelName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onOpenSettings) { Text("Model settings") }
        }
        Spacer(Modifier.height(18.dp))
    }
}
