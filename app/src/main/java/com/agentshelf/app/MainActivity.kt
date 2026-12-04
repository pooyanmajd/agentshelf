package com.agentshelf.app

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agentshelf.app.ui.theme.AgentShelfTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("mini-apps-v1", MODE_PRIVATE)
        val schema = assets.open("catalog.json").bufferedReader().use { it.readText() }
        setContent { AgentShelfTheme { Shelf(prefs, schema) } }
    }
}

@Composable
private fun Shelf(prefs: SharedPreferences, schema: String) {
    val docs = remember { mutableStateMapOf<String, String>().apply {
        prefs.all.forEach { (key, value) -> if (key.startsWith("app.") && value is String) put(key, value) }
    } }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var idea by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf(prefs.getString("model", "qwen3.6:35b").orEmpty()) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize()) {
        val id = selected
        if (id != null && docs.contains(id)) {
            BackHandler { selected = null }
            key(id) { MiniAppView(id, remember(id) { parseMiniApp(docs.getValue(id)) }, prefs) { selected = null } }
        } else {
            Column(Modifier.safeDrawingPadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("AgentShelf", style = MaterialTheme.typography.headlineLarge)
                OutlinedTextField(idea, { idea = it.take(1000) }, label = { Text("What would you like to make?") },
                    placeholder = { Text("A football match tracker") }, modifier = Modifier.fillMaxWidth())
                Button(enabled = idea.isNotBlank() && model.isNotBlank() && !busy, onClick = {
                    val brief = idea.trim()
                    val chosenModel = model.trim()
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val document = withContext(Dispatchers.IO) { generate(brief, schema, chosenModel) }
                            val newId = "app." + UUID.randomUUID()
                            prefs.edit().putString(newId, document).apply()
                            docs[newId] = document
                            idea = ""
                            selected = newId
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (ex: Exception) {
                            error = "Couldn’t create this mini app. Check the local Ollama connection and model, then retry. " + ex.localizedMessage.orEmpty().take(160)
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "Creating…" else "Create mini app") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { settings = !settings }) { Text("Model settings") }
                if (settings) OutlinedTextField(model, { model = it; prefs.edit().putString("model", it).apply() },
                    label = { Text("Local Ollama model") }, singleLine = true)
                Text("My mini apps", style = MaterialTheme.typography.titleLarge)
                if (docs.isEmpty()) Text("Your creations will appear here.")
                docs.keys.sortedBy { parseMiniApp(docs.getValue(it)).title }.forEach { key ->
                    OutlinedButton(onClick = { selected = key }, modifier = Modifier.fillMaxWidth()) {
                        Text(remember(key) { parseMiniApp(docs.getValue(key)).title })
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAppView(id: String, app: MiniApp, prefs: SharedPreferences, close: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.safeDrawingPadding().fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = close) { Text("Back to shelf") }
        Text(app.title, style = MaterialTheme.typography.headlineLarge)
        if (app.screens.size > 1) {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(app.screens.size) { i -> FilterChip(i == page, { page = i }, { Text(app.screens[i].title) }) }
            }
        }
        key(page) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(app.screens[page].title, style = MaterialTheme.typography.titleLarge)
                app.screens[page].components.forEachIndexed { index, component ->
                    Control(component, "state.$id.$page.$index", prefs)
                }
            }
        }
    }
}

@Composable
private fun Control(component: Component, key: String, prefs: SharedPreferences) {
    var value by remember(key) { mutableStateOf(prefs.getString(key, "").orEmpty()) }
    fun save(next: String) { value = next; prefs.edit().putString(key, next).apply() }
    when (component.type) {
        "text" -> Text(component.label)
        "note" -> OutlinedTextField(value, { save(it.take(4000)) }, label = { Text(component.label) }, modifier = Modifier.fillMaxWidth())
        "check" -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(value == "true", { save(it.toString()) })
            Text(component.label)
        }
        "counter" -> {
            Text(component.label)
            val count = value.toIntOrNull() ?: 0
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ save((count - 1).toString()) }, enabled = count > 0) { Text("−") }
                Text(count.toString())
                Button({ save((count + 1).toString()) }, enabled = count < Int.MAX_VALUE) { Text("+") }
            }
        }
    }
}
