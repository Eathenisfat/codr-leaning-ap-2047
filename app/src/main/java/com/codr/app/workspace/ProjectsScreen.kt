package com.codr.app.workspace

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.codr.app.project.PlaceFormatException
import com.codr.app.project.PlaceReader
import com.codr.app.project.Project
import com.codr.app.ui.AppState
import com.codr.app.ui.Screen
import com.codr.app.ui.TopBar
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun ProjectsScreen(state: AppState) {
    val context = LocalContext.current
    val store = state.projects
    var version by remember { mutableIntStateOf(0) }
    val projects = remember(version) { store.list() }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var newDialog by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        loading = true
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "Roblox place"
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    val place = PlaceReader().read(bytes)
                    Triple(name.substringBeforeLast('.'), place, store)
                }
            }
            loading = false
            result.onSuccess { (name, place, s) ->
                val p = s.import(name, place)
                val notes = buildList {
                    if (place.hadTerrain) add("terrain")
                    val skipped = place.skippedClasses.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key} ×${it.value}" }
                    if (skipped.isNotEmpty()) add(skipped)
                }
                if (notes.isNotEmpty()) {
                    message = "Opened. Codr can't show some things from this place: ${notes.joinToString("; ")}. Meshes show as blocks."
                }
                version++
                state.go(Screen.Workspace(p.id))
            }.onFailure { e ->
                message = if (e is PlaceFormatException) e.message else "Couldn't open that file: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Projects", onBack = { state.back() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { newDialog = true }) { Text("New game") }
                OutlinedButton(onClick = { openFile.launch(arrayOf("*/*")) }, enabled = !loading) {
                    Text(if (loading) "Opening…" else "Open Roblox file")
                }
                if (loading) CircularProgressIndicator(Modifier.padding(top = 6.dp))
            }
            Text(
                "Open .rbxl or .rbxlx files saved from Roblox Studio (File → Save to File). Codr loads the parts, scripts, GUIs and values; meshes appear as blocks and terrain isn't shown.",
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
            )
            message?.let { Text(it, color = extra.warn, style = MaterialTheme.typography.bodyMedium) }

            Text("YOUR PROJECTS · saved automatically", style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.padding(top = 12.dp))
            if (projects.isEmpty()) Text("No projects yet.", color = extra.muted)
            for (p in projects) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { state.go(Screen.Workspace(p.id)) },
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${p.parts} parts · ${p.scripts} scripts · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(p.updated))}",
                                style = MaterialTheme.typography.bodySmall, color = extra.muted,
                            )
                            if (p.origin.isNotEmpty()) Text(p.origin, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                        var menu by remember(p.id) { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Options for ${p.name}") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = p.id })
                                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; store.duplicate(p.id); version++ })
                                DropdownMenuItem(text = { Text("Delete", color = extra.error) }, onClick = { menu = false; deleting = p.id })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (newDialog) {
        AlertDialog(
            onDismissRequest = { newDialog = false },
            title = { Text("New game") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Start empty, or from an example you can change.", color = extra.muted)
                    Spacer(Modifier.height(8.dp))
                    val choices = listOf(Example("Empty baseplate", "")) + examples
                    for (ex in choices) {
                        Text(
                            ex.title,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                                newDialog = false
                                val code = if (ex.file.isEmpty()) "-- Your game starts here\nprint(\"Hello world!\")\n" else loadExample(context, ex.file)
                                val p = Project.blank(ex.title.substringBefore(" (").let { if (ex.file.isEmpty()) "My game" else it }, code)
                                if (!ex.withSpawn) p.roots.first { it.className == "Workspace" }.children.removeAll { it.className == "SpawnLocation" }
                                store.saveNow(p)
                                version++
                                state.go(Screen.Workspace(p.id))
                            }.padding(vertical = 10.dp, horizontal = 4.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { newDialog = false }) { Text("Cancel") } },
        )
    }

    renaming?.let { id ->
        var text by remember(id) { mutableStateOf(projects.firstOrNull { it.id == id }?.name ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename project") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (text.isNotBlank()) store.rename(id, text.trim()); renaming = null; version++ }) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this project?") },
            text = { Text("Its scripts, parts and saved game data are removed from this phone. This can't be undone.") },
            confirmButton = { TextButton(onClick = { store.delete(id); deleting = null; version++ }) { Text("Delete", color = extra.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
