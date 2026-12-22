package com.codr.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codr.app.roblox.RobloxSettingsSection
import com.codr.app.ui.theme.extra
import com.codr.app.ui.theme.languageColor

@Composable
fun SettingsScreen(state: AppState) {
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Settings", onBack = { state.back() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Languages", style = MaterialTheme.typography.titleLarge)
            for (info in state.courses.index) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LanguageDot(languageColor(info.language), 10)
                    Spacer(Modifier.width(10.dp))
                    Text(info.name, modifier = Modifier.weight(1f))
                    if (state.progress.isInstalled(info.language)) {
                        TextButton(onClick = { state.uninstall(info.language) }) { Text("Remove") }
                    } else {
                        InstallButton(state, info)
                    }
                }
            }
            Text(
                "Removing a language hides it and turns off running code for it. Your progress is kept.",
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            com.codr.app.ai.ClaudeSettingsSection(state)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            com.codr.app.ai.McpSection(state)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            RobloxSettingsSection(state)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Progress", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { confirmReset = true }) { Text("Reset all progress") }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("About", style = MaterialTheme.typography.titleLarge)
            Text(
                "Codr runs Luau 0.751, Python 3.13 (through Chaquopy) and JavaScript (on the phone's built-in web engine) offline on your phone. " +
                    "Code font: JetBrains Mono (SIL Open Font License). Luau is MIT licensed by Roblox. " +
                    "Codr is not made by or affiliated with Roblox.",
                style = MaterialTheme.typography.bodyMedium,
                color = extra.muted,
            )
            Spacer(Modifier.height(32.dp))
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all progress?") },
            text = { Text("This clears finished lessons, your streak, placement results, saved code and installed languages.") },
            confirmButton = {
                TextButton(onClick = {
                    state.progress.resetAll()
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}
