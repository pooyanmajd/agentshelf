package com.agentshelf.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agentshelf.app.data.NewsRepository
import com.agentshelf.app.data.ReminderScheduler
import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.MiniAppRevisionSummary
import com.agentshelf.app.model.MiniAppScreen
import com.agentshelf.app.model.SavedMiniApp
import java.text.DateFormat
import java.util.Date

@Composable
fun MiniAppReader(
    app: SavedMiniApp,
    error: String?,
    editInstruction: String,
    isEditDialogOpen: Boolean,
    isEditing: Boolean,
    isApplyingEdit: Boolean,
    editPreview: RevisionPreview?,
    editError: String?,
    revisionHistory: List<MiniAppRevisionSummary>,
    showRevisionHistory: Boolean,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    readValue: (String, Int, Int, String) -> String?,
    writeValue: (String, String, String) -> Unit,
    onOpenEdit: () -> Unit,
    onEditInstructionChange: (String) -> Unit,
    onRequestEdit: () -> Unit,
    onApplyEdit: () -> Unit,
    onDiscardEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onOpenHistory: () -> Unit,
    onCloseHistory: () -> Unit,
    newsRepository: NewsRepository,
    reminderScheduler: ReminderScheduler,
) {
    val definition = app.definition
    var page by rememberSaveable(app.id) { mutableIntStateOf(0) }
    val safePage = page.coerceIn(0, definition.screens.lastIndex)
    val checkValues = remember(app.id, app.rawDefinition) {
        mutableStateMapOf<String, String>().apply {
            definition.screens.forEachIndexed { screenIndex, screen ->
                screen.components.forEachIndexed { componentIndex, component ->
                    if (component.type == ComponentType.CHECK) {
                        val controlId = app.controlId(screenIndex, componentIndex)
                        put(controlId, readValue(app.id, screenIndex, componentIndex, controlId).orEmpty())
                    }
                }
            }
        }
    }
    val completedChecks = checkValues.values.count { it == "true" }
    val checklistProgress = if (checkValues.isEmpty()) {
        null
    } else {
        (completedChecks * 100) / checkValues.size
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val wide = maxWidth >= 760.dp
        Column(modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize()) {
            ReaderHeader(
                app = app,
                wide = wide,
                onBack = onBack,
                onEdit = onOpenEdit,
                onHistory = onOpenHistory,
            )
            if (definition.screens.size > 1) {
                PageNavigation(
                    screens = definition.screens,
                    selectedPage = safePage,
                    onPageSelected = { page = it },
                )
            }
            if (checklistProgress != null) {
                ChecklistCompletion(
                    completed = completedChecks,
                    total = checkValues.size,
                    progress = checklistProgress,
                )
            }
            EditorialDivider(modifier = Modifier.padding(horizontal = 20.dp))
            error?.let { message ->
                ErrorNotice(
                    message = message,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    onDismiss = onDismissError,
                )
            }
            AnimatedContent(
                targetState = safePage,
                transitionSpec = {
                    (fadeIn(tween(160)) + slideInHorizontally(tween(160)) { it / 12 })
                        .togetherWith(fadeOut(tween(110)) + slideOutHorizontally(tween(110)) { -it / 12 })
                },
                label = "Mini app page",
                modifier = Modifier.weight(1f),
            ) { visiblePage ->
                ScreenContent(
                    app = app,
                    definition = definition,
                    page = visiblePage.coerceIn(0, definition.screens.lastIndex),
                    readValue = readValue,
                    writeValue = writeValue,
                    checkValues = checkValues,
                    checklistProgress = checklistProgress,
                    newsRepository = newsRepository,
                    reminderScheduler = reminderScheduler,
                )
            }
        }
    }

    if (isEditDialogOpen) {
        EditWithAiDialog(
            app = app,
            instruction = editInstruction,
            isEditing = isEditing,
            isApplying = isApplyingEdit,
            preview = editPreview,
            error = editError,
            onInstructionChange = onEditInstructionChange,
            onRequestEdit = onRequestEdit,
            onApply = onApplyEdit,
            onDiscard = onDiscardEdit,
            onCancel = onCancelEdit,
        )
    }
    if (showRevisionHistory) {
        RevisionHistoryDialog(
            history = revisionHistory,
            onDismiss = onCloseHistory,
        )
    }
}

@Composable
private fun ReaderHeader(
    app: SavedMiniApp,
    wide: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onHistory: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TextButton(onClick = onBack) { Text("Shelf") }
        Text(
            text = app.definition.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (wide) {
            Text(
                "Saved locally",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onEdit) { Text("Edit") }
        TextButton(onClick = onHistory) { Text("History") }
    }
}

@Composable
private fun ChecklistCompletion(
    completed: Int,
    total: Int,
    progress: Int,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress / 100f,
        animationSpec = tween(220),
        label = "Checklist completion",
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$completed of $total tasks complete",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("$progress%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        androidx.compose.material3.LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PageNavigation(
    screens: List<MiniAppScreen>,
    selectedPage: Int,
    onPageSelected: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        screens.forEachIndexed { index, screen ->
            FilterChip(
                selected = index == selectedPage,
                onClick = { onPageSelected(index) },
                label = { Text("${index + 1}. ${screen.title}") },
            )
        }
    }
}

@Composable
private fun ScreenContent(
    app: SavedMiniApp,
    definition: MiniAppDefinition,
    page: Int,
    readValue: (String, Int, Int, String) -> String?,
    writeValue: (String, String, String) -> Unit,
    checkValues: MutableMap<String, String>,
    checklistProgress: Int?,
    newsRepository: NewsRepository,
    reminderScheduler: ReminderScheduler,
) {
    val screen = definition.screens[page]

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hero-$page", contentType = "hero") {
            TopicHero(
                appTitle = definition.title,
                sourceId = definition.coverSourceId ?: studioCover(definition.title),
                screenTitle = screen.title,
                page = page,
                pageCount = definition.screens.size,
            )
        }
        itemsIndexed(
            items = screen.components,
            key = { componentIndex, _ -> app.controlId(page, componentIndex) },
            contentType = { _, component -> component.type.wireName },
        ) { componentIndex, component ->
            val controlId = app.controlId(page, componentIndex)
            MiniAppControl(
                appId = app.id,
                screenIndex = page,
                componentIndex = componentIndex,
                component = component,
                controlId = controlId,
                initialValue = readValue(app.id, page, componentIndex, controlId).orEmpty(),
                derivedProgress = checklistProgress,
                newsRepository = newsRepository,
                reminderScheduler = reminderScheduler,
                onValueChange = { value ->
                    writeValue(app.id, controlId, value)
                    if (component.type == ComponentType.CHECK) {
                        checkValues[controlId] = value
                    }
                },
            )
        }
        item(key = "bottom-space-$page", contentType = "space") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun TopicHero(
    sourceId: String,
    appTitle: String,
    screenTitle: String,
    page: Int,
    pageCount: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        StudioImage(
            sourceId = sourceId,
            description = "Cover for $appTitle",
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                    ),
                ),
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = screenTitle,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.82f),
            )
            Text(
                text = appTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
            if (pageCount > 1) {
                Text(
                    text = "Page ${page + 1} of $pageCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
private fun EditWithAiDialog(
    app: SavedMiniApp,
    instruction: String,
    isEditing: Boolean,
    isApplying: Boolean,
    preview: RevisionPreview?,
    error: String?,
    onInstructionChange: (String) -> Unit,
    onRequestEdit: () -> Unit,
    onApply: () -> Unit,
    onDiscard: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isApplying) onCancel() },
        title = {
            Text(if (preview == null) "Edit with AI" else "Preview changes")
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (preview == null) {
                    Text(
                        "Ask for additions, removals or a clearer organization. The current app is sent to the configured local model.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = instruction,
                        onValueChange = onInstructionChange,
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        enabled = !isEditing && !isApplying,
                        label = { Text("Requested changes") },
                        placeholder = { Text("Add a weekly checklist and move the notes to the end") },
                    )
                } else {
                    Text(preview.instruction, style = MaterialTheme.typography.bodyMedium)
                    RevisionPreviewSummary(app.definition, preview.definition)
                }
                if (isEditing || isApplying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.width(18.dp).height(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(if (isApplying) "Saving revision…" else "Preparing changes…")
                    }
                }
                error?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (preview == null) {
                Button(
                    onClick = onRequestEdit,
                    enabled = instruction.isNotBlank() && !isEditing && !isApplying,
                ) { Text("Generate changes") }
            } else {
                Button(onClick = onApply, enabled = !isApplying) {
                    Text(if (isApplying) "Applying…" else "Apply changes")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = if (preview == null) onCancel else onDiscard,
                enabled = !isApplying,
            ) {
                Text(if (preview == null) "Cancel" else "Back")
            }
        },
    )
}

@Composable
private fun RevisionPreviewSummary(
    oldDefinition: MiniAppDefinition,
    newDefinition: MiniAppDefinition,
) {
    val oldEntries = oldDefinition.componentEntries()
    val newEntries = newDefinition.componentEntries()
    val oldKeys = oldEntries.map { it.first }.toSet()
    val newKeys = newEntries.map { it.first }.toSet()
    val added = newEntries.filter { it.first !in oldKeys }
    val removed = oldEntries.filter { it.first !in newKeys }
    val moved = newEntries.filter { entry ->
        oldEntries.any { old -> old.first == entry.first && old.second != entry.second }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "${newDefinition.screens.size} screens · ${newEntries.size} components",
            style = MaterialTheme.typography.titleMedium,
        )
        ChangeGroup("Added", added.map { "${it.first} in ${it.second}" })
        ChangeGroup("Removed", removed.map { "${it.first} from ${it.second}" })
        ChangeGroup("Moved", moved.map { "${it.first} to ${it.second}" })
        EditorialDivider()
        newDefinition.screens.forEach { screen ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(screen.title, style = MaterialTheme.typography.titleSmall)
                screen.components.forEach { component ->
                    Text(
                        "• ${component.type.wireName}: ${component.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun MiniAppDefinition.componentEntries(): List<Pair<String, String>> {
    return screens.flatMap { screen ->
        screen.components.map { component ->
            "${component.type.wireName}: ${component.label}" to screen.title
        }
    }
}

@Composable
private fun ChangeGroup(label: String, entries: List<String>) {
    if (entries.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            entries.take(16).forEach { entry ->
                Text("• $entry", style = MaterialTheme.typography.bodySmall)
            }
            if (entries.size > 16) {
                Text("+ ${entries.size - 16} more", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun RevisionHistoryDialog(
    history: List<MiniAppRevisionSummary>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Revision history") },
        text = {
            if (history.isEmpty()) {
                Text("No revisions saved yet.")
            } else {
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        items = history.asReversed(),
                        key = { _, revision -> revision.id },
                        contentType = { _, _ -> "revision" },
                    ) { index, revision ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                if (index == 0) "Latest revision" else "Revision ${history.size - index}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(revision.instruction, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                DateFormat.getDateTimeInstance().format(Date(revision.createdAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (index < history.lastIndex) EditorialDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
