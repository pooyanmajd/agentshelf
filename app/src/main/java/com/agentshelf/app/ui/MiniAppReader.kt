package com.agentshelf.app.ui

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agentshelf.app.data.NewsRepository
import com.agentshelf.app.data.ReminderScheduler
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
    newsRepository: NewsRepository,
    reminderScheduler: ReminderScheduler,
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
                newsRepository = newsRepository,
                reminderScheduler = reminderScheduler,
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
    newsRepository: NewsRepository,
    reminderScheduler: ReminderScheduler,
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
            MiniAppControl(
                appId = appId,
                screenIndex = page,
                componentIndex = componentIndex,
                component = component,
                stateKey = stateKey,
                initialValue = initial,
                newsRepository = newsRepository,
                reminderScheduler = reminderScheduler,
                onValueChange = { value -> writeValue(appId, page, componentIndex, value) },
            )
        }
        Spacer(Modifier.height(30.dp))
    }
}
