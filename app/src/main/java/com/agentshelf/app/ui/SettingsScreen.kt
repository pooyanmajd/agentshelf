package com.agentshelf.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agentshelf.app.data.AppearancePreference
import com.agentshelf.app.data.SessionKind

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: ShelfUiState,
    onAppearanceChange: (AppearancePreference) -> Unit,
    onModelChange: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismissError: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Settings", style = MaterialTheme.typography.displaySmall)
            Text(
                "These choices stay on this device and are restored when AgentShelf opens.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.error?.let { error ->
            ErrorNotice(message = error, onDismiss = onDismissError)
        }

        SettingsPanel(
            title = "Appearance",
            description = "Follow Android, or keep AgentShelf in one mode.",
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppearancePreference.entries.forEach { appearance ->
                    FilterChip(
                        selected = state.appearance == appearance,
                        onClick = { onAppearanceChange(appearance) },
                        label = {
                            Text(
                                when (appearance) {
                                    AppearancePreference.SYSTEM -> "System"
                                    AppearancePreference.LIGHT -> "Light"
                                    AppearancePreference.DARK -> "Dark"
                                },
                            )
                        },
                    )
                }
            }
        }

        SettingsPanel(
            title = "Model",
            description = "AgentShelf sends prompts to your local Ollama service through the development tunnel.",
        ) {
            OutlinedTextField(
                value = state.modelName,
                onValueChange = onModelChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Ollama model") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
            )
            Text(
                "Endpoint · 127.0.0.1:11434",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsPanel(
            title = "Session",
            description = if (state.session == SessionKind.DEVICE) {
                "Opened with this device’s screen lock."
            } else {
                "Local guest session. No account or cloud identity is involved."
            },
        ) {
            Text(
                if (state.session == SessionKind.DEVICE) "Device credentials" else "Local guest",
                style = MaterialTheme.typography.titleMedium,
            )
            SecondaryAction(
                text = "Sign out",
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SettingsPanel(
            title = "On-device data",
            description = "Saved mini apps and their values reopen without a model connection.",
        ) {
            Text(
                "${state.apps.size} ${if (state.apps.size == 1) "mini app" else "mini apps"} stored locally",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun SettingsPanel(
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            content()
        }
    }
}
