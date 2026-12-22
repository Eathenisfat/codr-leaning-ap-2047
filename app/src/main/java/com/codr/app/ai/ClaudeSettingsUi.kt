package com.codr.app.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.codr.app.ui.AppState
import com.codr.app.ui.ChunkyButton
import com.codr.app.ui.theme.extra

@Composable
fun ClaudeSettingsSection(state: AppState) {
    val settings = state.claudeSettings
    var key by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.modelId) }
    var saved by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Claude", style = MaterialTheme.typography.titleLarge)
        Text(
            "Lets Bit explain answers in more detail, answer follow-up questions, and help in the 3D Workspace. " +
                "It uses your own Anthropic API key from console.anthropic.com (paid per use). Lessons work fine without it.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it; saved = false },
            label = { Text("Anthropic API key") },
            singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Model", style = MaterialTheme.typography.titleSmall)
        for (m in CLAUDE_MODELS) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = model == m.id, onClick = { model = m.id; saved = false })
                Column {
                    Text(m.label, style = MaterialTheme.typography.bodyLarge)
                    Text(m.note, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChunkyButton(text = if (saved) "Saved" else "Save", onClick = {
                settings.apiKey = key
                settings.modelId = model
                saved = true
            }, modifier = Modifier)
            TextButton(onClick = { show = !show }) { Text(if (show) "Hide key" else "Show key") }
            TextButton(onClick = { key = ""; settings.apiKey = ""; saved = true }) { Text("Forget key") }
        }
        Text(
            "The key is stored encrypted on this phone and only sent to api.anthropic.com when you ask Bit something. " +
                "Claude Opus 5.6 requires your Anthropic organization to allow 30-day data retention.",
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
        )
    }
}
