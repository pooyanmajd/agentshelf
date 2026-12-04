package com.agentshelf.app.ui

import android.Manifest
import android.content.SharedPreferences
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agentshelf.app.data.MiniAppStore
import com.agentshelf.app.data.NewsFeed
import com.agentshelf.app.data.NewsRepository
import com.agentshelf.app.data.NewsSources
import com.agentshelf.app.data.ReminderScheduler
import com.agentshelf.app.model.ComponentType
import com.agentshelf.app.model.MiniAppComponent
import com.agentshelf.app.model.MiniAppItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.math.roundToInt

@Composable
internal fun MiniAppControl(
    appId: String,
    screenIndex: Int,
    componentIndex: Int,
    component: MiniAppComponent,
    stateKey: String,
    initialValue: String,
    newsRepository: NewsRepository,
    reminderScheduler: ReminderScheduler,
    onValueChange: (String) -> Unit,
) {
    var value by remember(stateKey) { mutableStateOf(initialValue) }
    fun update(next: String) {
        value = next
        onValueChange(next)
    }

    when (component.type) {
        ComponentType.HEADING -> Text(
            text = component.label,
            style = MaterialTheme.typography.headlineMedium,
        )

        ComponentType.TEXT -> ControlSurface {
            Row {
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

        ComponentType.LIST -> ItemCard(component)
        ComponentType.ARTICLE -> ArticleCard(component)
        ComponentType.FIXTURES -> ItemCard(component, emphasis = ItemEmphasis.FIXTURE)
        ComponentType.SCORES -> ItemCard(component, emphasis = ItemEmphasis.SCORE)
        ComponentType.STATS -> ItemCard(component, emphasis = ItemEmphasis.STAT)
        ComponentType.TABLE -> TableCard(component)
        ComponentType.TIMELINE -> TimelineCard(component)

        ComponentType.PROGRESS -> {
            val progress = value.toIntOrNull()?.coerceIn(0, 100) ?: 0
            ControlSurface {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(component.label, style = MaterialTheme.typography.titleMedium)
                    Text("$progress%", style = MaterialTheme.typography.labelLarge)
                }
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Slider(
                    value = progress.toFloat(),
                    onValueChange = { update(it.roundToInt().toString()) },
                    valueRange = 0f..100f,
                    steps = 9,
                )
            }
        }

        ComponentType.SINGLE_CHOICE -> ControlSurface {
            Text(component.label, style = MaterialTheme.typography.titleMedium)
            component.options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { update(option) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = value == option,
                        onClick = { update(option) },
                    )
                    Text(option, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        ComponentType.NEWS -> NewsCard(component = component, repository = newsRepository)

        ComponentType.REMINDER -> ReminderCard(
            appId = appId,
            screenIndex = screenIndex,
            componentIndex = componentIndex,
            component = component,
            scheduler = reminderScheduler,
        )

        ComponentType.COUNTER -> {
            val count = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
            ControlSurface {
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

        ComponentType.NOTE -> ControlSurface {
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
}

private enum class ItemEmphasis {
    LIST,
    FIXTURE,
    SCORE,
    STAT,
}

@Composable
private fun ControlSurface(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun ItemCard(
    component: MiniAppComponent,
    emphasis: ItemEmphasis = ItemEmphasis.LIST,
) {
    ControlSurface {
        Text(component.label, style = MaterialTheme.typography.titleMedium)
        if (emphasis == ItemEmphasis.SCORE || emphasis == ItemEmphasis.FIXTURE) {
            Text(
                "Saved values from this mini app",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        component.items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ItemRow(item = item, emphasis = emphasis)
        }
    }
}

@Composable
private fun ItemRow(item: MiniAppItem, emphasis: ItemEmphasis) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = item.title,
                style = if (emphasis == ItemEmphasis.STAT) {
                    MaterialTheme.typography.bodyLarge
                } else {
                    MaterialTheme.typography.titleSmall
                },
                fontWeight = FontWeight.Medium,
            )
            item.detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item.status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        item.value?.let {
            Text(
                text = it,
                style = if (emphasis == ItemEmphasis.SCORE) {
                    MaterialTheme.typography.headlineSmall
                } else {
                    MaterialTheme.typography.titleMedium
                },
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ArticleCard(component: MiniAppComponent) {
    ControlSurface {
        Text(component.label, style = MaterialTheme.typography.headlineSmall)
        component.body?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            component.source?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            component.date?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TableCard(component: MiniAppComponent) {
    ControlSurface {
        Text(component.label, style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                component.columns.forEach { column ->
                    Text(
                        text = column,
                        modifier = Modifier.width(148.dp).padding(8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            component.rows.forEach { row ->
                Row {
                    row.forEach { cell ->
                        Text(
                            text = cell,
                            modifier = Modifier.width(148.dp).padding(8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun TimelineCard(component: MiniAppComponent) {
    ControlSurface {
        Text(component.label, style = MaterialTheme.typography.titleMedium)
        component.items.forEachIndexed { index, item ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(10.dp)
                            .background(MaterialTheme.colorScheme.secondary),
                    )
                    if (index < component.items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(54.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        item.status?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    item.detail?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item.value?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsCard(component: MiniAppComponent, repository: NewsRepository) {
    val sourceId = component.sourceId.orEmpty()
    val source = remember(sourceId) { NewsSources.byId(sourceId) }
    var feed by remember(sourceId) { mutableStateOf(repository.cached(sourceId)) }
    var loading by remember(sourceId) { mutableStateOf(false) }
    var error by remember(sourceId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    fun load() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            try {
                feed = withContext(Dispatchers.IO) { repository.refresh(sourceId) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = failure.message ?: "Couldn’t load this news source."
            } finally {
                loading = false
            }
        }
    }

    ControlSurface {
        Text(component.label, style = MaterialTheme.typography.titleMedium)
        Text(
            "${source?.name ?: "Curated source"} · ${source?.topic ?: "News"}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
        when {
            loading -> Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                Text("Loading headlines…", style = MaterialTheme.typography.bodyMedium)
            }

            error != null -> Text(
                text = error.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        feed?.let { saved ->
            SavedNewsFeed(saved, uriHandler)
        }
        if (feed == null && !loading && error == null) {
            Text(
                "No saved headlines yet. Load the source when you’re online.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (feed != null && error != null) {
            Text(
                "Showing saved headlines. They may no longer be current.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(onClick = ::load, enabled = !loading) {
            Text(if (feed == null) "Load headlines" else "Refresh headlines")
        }
    }
}

@Composable
private fun SavedNewsFeed(feed: NewsFeed, uriHandler: androidx.compose.ui.platform.UriHandler) {
    val context = LocalContext.current
    Text(
        "Saved ${formatTimestamp(context, feed.fetchedAt)} · ${feed.items.size} items",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    feed.items.forEachIndexed { index, item ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            item.summary?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item.published?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = { runCatching { uriHandler.openUri(item.link) } }) {
                    Text("Open story")
                }
            }
        }
    }
}

@Composable
private fun ReminderCard(
    appId: String,
    screenIndex: Int,
    componentIndex: Int,
    component: MiniAppComponent,
    scheduler: ReminderScheduler,
) {
    val context = LocalContext.current
    val minutes = component.minutes ?: 15
    val reminderStateKey = "${appId}.$screenIndex.$componentIndex"
    var scheduledAt by remember(reminderStateKey) {
        mutableStateOf(scheduler.scheduledAt(appId, screenIndex, componentIndex))
    }
    DisposableEffect(context, reminderStateKey) {
        val preferences = context.getSharedPreferences(MiniAppStore.PREFERENCES_NAME, Context.MODE_PRIVATE)
        val key = ReminderScheduler.reminderKey(appId, screenIndex, componentIndex)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == key) scheduledAt = scheduler.scheduledAt(appId, screenIndex, componentIndex)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var permissionDenied by remember(reminderStateKey) { mutableStateOf(false) }
    var scheduleError by remember(reminderStateKey) { mutableStateOf<String?>(null) }

    fun scheduleNow() {
        runCatching {
            scheduler.schedule(appId, screenIndex, componentIndex, component.label, minutes)
        }.onSuccess { triggerAt ->
            scheduledAt = triggerAt
            permissionDenied = false
            scheduleError = null
        }.onFailure { failure ->
            scheduleError = failure.message ?: "Couldn’t schedule this reminder."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) scheduleNow() else permissionDenied = true
    }

    fun requestSchedule() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            scheduleNow()
        }
    }

    ControlSurface {
        Text(component.label, style = MaterialTheme.typography.titleMedium)
        Text(
            "Local reminder in $minutes minute${if (minutes == 1) "" else "s"}.",
            style = MaterialTheme.typography.bodyMedium,
        )
        scheduledAt?.let { triggerAt ->
            Text(
                "Scheduled for around ${formatTimestamp(context, triggerAt)}. This is an inexact local alarm, so Android may deliver it later.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (permissionDenied) {
            Text(
                "Notifications are off. Allow them for AgentShelf in system settings, then try again.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        scheduleError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = ::requestSchedule) {
                Text(if (scheduledAt == null) "Schedule reminder" else "Reschedule")
            }
            if (scheduledAt != null) {
                TextButton(
                    onClick = {
                        scheduler.cancel(appId, screenIndex, componentIndex)
                        scheduledAt = null
                    },
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

private fun formatTimestamp(context: Context, epochMillis: Long): String {
    val date = Date(epochMillis)
    val datePart = DateFormat.getMediumDateFormat(context).format(date)
    val timePart = DateFormat.getTimeFormat(context).format(date)
    return "$datePart $timePart"
}
