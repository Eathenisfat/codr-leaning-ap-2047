package com.codr.app.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.codr.app.ai.AssistantEvent
import com.codr.app.ai.ChatTurn
import com.codr.app.ui.AppState
import com.codr.app.ui.ChatBubble
import com.codr.app.ui.ChunkyButton
import com.codr.app.ui.Mascot
import com.codr.app.ui.Mood
import com.codr.app.ui.Screen
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.launch

/** Everything said in the panel, kept while the app is open. */
private val history = mutableStateListOf<Pair<Boolean, AssistantEvent>>()

/** Chat with Bit (Claude), who can read and change this project. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantSheet(state: AppState, projectId: String, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    LaunchedEffect(history.size, busy) { scroll.animateScrollTo(scroll.maxValue) }

    fun send(text: String) {
        state.workspaceTools.currentProjectId = projectId
        history.add(true to AssistantEvent.Said(text))
        busy = true
        error = null
        scope.launch {
            try {
                state.assistant.send(text) { ev -> history.add(false to ev) }
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
            busy = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mascot(if (busy) Mood.THINKING else Mood.HAPPY, size = 56.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ask Bit", style = MaterialTheme.typography.titleLarge)
                    Text("Bit can read and change this project, then run it.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
                if (history.isNotEmpty()) TextButton(onClick = { history.clear(); state.assistant.reset() }) { Text("New chat") }
            }
            if (!state.claudeSettings.hasKey) {
                Text(
                    "Bit uses Claude for this. Add an Anthropic API key in Settings → Claude to turn it on.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp),
                )
                TextButton(onClick = { onDismiss(); state.go(Screen.Settings) }) { Text("Open settings") }
                Spacer(Modifier.height(24.dp))
                return@Column
            }
            Column(
                Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(scroll).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (history.isEmpty()) {
                    Text("Try: “Add a lava floor that kills players”, “Why doesn't my door open?”, or “Make a coin counter on screen”.",
                        style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                }
                for ((fromUser, ev) in history) {
                    when (ev) {
                        is AssistantEvent.Said -> ChatBubble(ChatTurn(fromUser, ev.text))
                        is AssistantEvent.UsedTool -> Text(
                            (if (ev.failed) "⚠ " else "✓ ") + ev.summary,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (ev.failed) extra.warn else extra.teal,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (busy) Text("Bit is working…", color = extra.muted, style = MaterialTheme.typography.bodyMedium)
                error?.let { Text(it, color = extra.error) }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Ask Bit to build or explain something") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
            )
            Spacer(Modifier.height(8.dp))
            ChunkyButton(
                text = "Send",
                onClick = { if (input.isNotBlank()) { send(input.trim()); input = "" } },
                enabled = !busy && input.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                color = extra.teal,
            )
            Text("Uses ${state.claudeSettings.model.label} with your API key. Check its changes; it can make mistakes.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}
