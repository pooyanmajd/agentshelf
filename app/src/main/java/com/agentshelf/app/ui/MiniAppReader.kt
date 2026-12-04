package com.agentshelf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
fun MiniAppReader(
    app: SavedMiniApp,
    error: String?,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    readValue: (String, Int, Int) -> String?,
    writeValue: (String, Int, Int, String) -> Unit,
) {
    val definition = app.definition
    var page by rememberSaveable(app.id) { mutableIntStateOf(0) }
    val safePage = page.coerceIn(0, definition.screens.lastIndex)

    Box(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("Shelf") }
                    Spacer(Modifier.weight(1f))
                    ShelfMonogram(size = 30.dp, filled = false)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Saved locally",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                EditorialDivider()
                error?.let { message ->
                    ErrorNotice(message = message, onDismiss = onDismissError)
                }
            }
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
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(screen.title, style = MaterialTheme.typography.headlineMedium)
        screen.components.forEachIndexed { componentIndex, component ->
            val stateKey = "$appId.$page.$componentIndex"
            val initial = readValue(appId, page, componentIndex).orEmpty()
            Control(
                component = component,
                stateKey = stateKey,
                initialValue = initial,
                onValueChange = { value -> writeValue(appId, page, componentIndex, value) },
            )
        }
        Spacer(Modifier.height(30.dp))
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
        ComponentType.TEXT -> Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(modifier = Modifier.padding(20.dp)) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(42.dp)
                        .background(MaterialTheme.colorScheme.secondary),
                )
                Spacer(Modifier.width(16.dp))
                Text(component.label, style = MaterialTheme.typography.bodyLarge)
            }
        }

        ComponentType.NOTE -> Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(component.label, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = value,
                    onValueChange = { update(it.take(4_000)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    shape = MaterialTheme.shapes.small,
                    placeholder = { Text("Write here") },
                )
            }
        }

        ComponentType.CHECK -> {
            val checked = value == "true"
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { update((!checked).toString()) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { update(it.toString()) },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        component.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        ComponentType.COUNTER -> {
            val count = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(component.label, style = MaterialTheme.typography.titleMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        OutlinedButton(
                            onClick = { update((count - 1).toString()) },
                            enabled = count > 0,
                            modifier = Modifier.semantics {
                                contentDescription = "Decrease ${component.label}"
                            },
                        ) { Text("−") }
                        Text(count.toString(), style = MaterialTheme.typography.headlineLarge)
                        Button(
                            onClick = { update((count + 1).toString()) },
                            enabled = count < Int.MAX_VALUE,
                            modifier = Modifier.semantics {
                                contentDescription = "Increase ${component.label}"
                            },
                        ) { Text("+") }
                    }
                }
            }
        }
    }
}
