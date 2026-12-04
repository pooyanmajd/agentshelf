package com.agentshelf.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppComponent
import com.agentshelf.app.model.MiniAppDefinition
import com.agentshelf.app.model.SavedMiniApp

@Composable
fun AgentShelfApp(viewModel: AgentShelfViewModel) {
    val state = viewModel.uiState
    BackHandler(enabled = state.selectedAppId != null) { viewModel.closeApp() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wideLayout = maxWidth >= 840.dp
            val selected = viewModel.selectedApp
            if (wideLayout) {
                Row(Modifier.fillMaxSize()) {
                    ShelfPanel(
                        state = state,
                        onBriefChange = viewModel::updateBrief,
                        onCreate = viewModel::createMiniApp,
                        onToggleSettings = viewModel::toggleModelSettings,
                        onModelChange = viewModel::updateModelName,
                        onOpen = viewModel::selectApp,
                        onDismissError = viewModel::dismissError,
                        modifier = Modifier.width(390.dp).fillMaxHeight(),
                    )
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (selected == null) {
                            EmptyDetail()
                        } else {
                            MiniAppView(
                                app = selected,
                                showBack = false,
                                onBack = viewModel::closeApp,
                                readValue = viewModel::readValue,
                                writeValue = viewModel::writeValue,
                            )
                        }
                    }
                }
            } else if (selected == null) {
                ShelfPanel(
                    state = state,
                    onBriefChange = viewModel::updateBrief,
                    onCreate = viewModel::createMiniApp,
                    onToggleSettings = viewModel::toggleModelSettings,
                    onModelChange = viewModel::updateModelName,
                    onOpen = viewModel::selectApp,
                    onDismissError = viewModel::dismissError,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                MiniAppView(
                    app = selected,
                    showBack = true,
                    onBack = viewModel::closeApp,
                    readValue = viewModel::readValue,
                    writeValue = viewModel::writeValue,
                )
            }
        }
    }
}

@Composable
private fun ShelfPanel(
    state: ShelfUiState,
    onBriefChange: (String) -> Unit,
    onCreate: () -> Unit,
    onToggleSettings: () -> Unit,
    onModelChange: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("AgentShelf", style = MaterialTheme.typography.displaySmall)
        Text(
            "Describe an idea. AgentShelf turns it into a small app made from native screens and controls.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = state.brief,
            onValueChange = onBriefChange,
            label = { Text("What would you like to make?") },
            placeholder = { Text("A football match tracker with scores and notes") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isGenerating,
        )

        Button(
            onClick = onCreate,
            enabled = state.brief.isNotBlank() && !state.isGenerating,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.isGenerating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Designing your mini app…")
            } else {
                Text("Create mini app")
            }
        }

        state.error?.let { error ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.brief.isNotBlank() && !state.isGenerating) {
                            TextButton(onClick = onCreate) { Text("Retry") }
                        }
                        TextButton(onClick = onDismissError) { Text("Dismiss") }
                    }
                }
            }
        }

        TextButton(onClick = onToggleSettings) {
            Text(if (state.showModelSettings) "Hide model settings" else "Model settings")
        }
        if (state.showModelSettings) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.modelName,
                        onValueChange = onModelChange,
                        label = { Text("Local Ollama model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "The Android host reaches Ollama through 127.0.0.1:11434. Use adb reverse while developing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Text("On the shelf", style = MaterialTheme.typography.titleLarge)
        if (state.apps.isEmpty()) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No mini apps yet", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Your first creation will appear here and stay available offline.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            state.apps.forEach { app ->
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(app.id) },
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(app.definition.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${app.definition.screens.size} ${if (app.definition.screens.size == 1) "screen" else "screens"} · saved on this device",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun EmptyDetail() {
    Column(
        modifier = Modifier.fillMaxSize().padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Choose a mini app", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Select something from the shelf, or create a new one from the left.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniAppView(
    app: SavedMiniApp,
    showBack: Boolean,
    onBack: () -> Unit,
    readValue: (String, Int, Int) -> String?,
    writeValue: (String, Int, Int, String) -> Unit,
) {
    val definition = app.definition
    var page by rememberSaveable(app.id) { mutableIntStateOf(0) }
    val safePage = page.coerceIn(0, definition.screens.lastIndex)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBack) {
                    TextButton(onClick = onBack) { Text("Back to shelf") }
                } else {
                    Text("Open mini app", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.weight(1f))
                Text("Saved on this device", style = MaterialTheme.typography.labelLarge)
            }
            Text(definition.title, style = MaterialTheme.typography.headlineLarge)
            if (definition.screens.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(definition.screens) { index, screen ->
                        FilterChip(
                            selected = index == safePage,
                            onClick = { page = index },
                            label = { Text(screen.title) },
                        )
                    }
                }
            }
            HorizontalDivider()
            ScreenContent(
                appId = app.id,
                definition = definition,
                page = safePage,
                readValue = readValue,
                writeValue = writeValue,
            )
        }
    }
}

@Composable
private fun ScreenContent(
    appId: String,
    definition: MiniAppDefinition,
    page: Int,
    readValue: (String, Int, Int) -> String?,
    writeValue: (String, Int, Int, String) -> Unit,
) {
    val screen = definition.screens[page]
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(screen.title, style = MaterialTheme.typography.headlineMedium)
        screen.components.forEachIndexed { componentIndex, component ->
            val key = "$appId.$page.$componentIndex"
            val initial = readValue(appId, page, componentIndex).orEmpty()
            Control(
                component = component,
                stateKey = key,
                initialValue = initial,
                onValueChange = { value -> writeValue(appId, page, componentIndex, value) },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Control(
    component: MiniAppComponent,
    stateKey: String,
    initialValue: String,
    onValueChange: (String) -> Unit,
) {
    var value by remember(stateKey) { mutableStateOf(initialValue) }
    fun update(next: String) {
        value = next
        onValueChange(next)
    }

    when (component.type) {
        ComponentType.TEXT -> Text(component.label, style = MaterialTheme.typography.bodyLarge)
        ComponentType.NOTE -> OutlinedTextField(
            value = value,
            onValueChange = { update(it.take(4_000)) },
            label = { Text(component.label) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        ComponentType.CHECK -> {
            val checked = value == "true"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { update(it.toString()) })
                Text(
                    component.label,
                    modifier = Modifier.clickable { update((!checked).toString()) }.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        ComponentType.COUNTER -> {
            val count = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(component.label, style = MaterialTheme.typography.titleLarge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedButton(
                        onClick = { update((count - 1).toString()) },
                        enabled = count > 0,
                        modifier = Modifier.semantics { contentDescription = "Decrease ${component.label}" },
                    ) { Text("−") }
                    Text(count.toString(), style = MaterialTheme.typography.headlineMedium)
                    Button(
                        onClick = { update((count + 1).toString()) },
                        enabled = count < Int.MAX_VALUE,
                        modifier = Modifier.semantics { contentDescription = "Increase ${component.label}" },
                    ) { Text("+") }
                }
            }
        }
    }
}
