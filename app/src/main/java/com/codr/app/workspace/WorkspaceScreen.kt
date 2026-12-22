package com.codr.app.workspace

import android.content.Intent
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.codr.app.project.LuauTreeWriter
import com.codr.app.project.Node
import com.codr.app.project.Project
import com.codr.app.roblox.RbxlxWriter
import com.codr.app.roblox.RobloxPublisher
import com.codr.app.roblox.RobloxSettings
import com.codr.app.run.LuauHost
import com.codr.app.run.LuauNative
import com.codr.app.run.OutKind
import com.codr.app.ui.AppState
import com.codr.app.ui.CodeEditor
import com.codr.app.ui.InstallBanner
import com.codr.app.ui.OutputBuffer
import com.codr.app.ui.OutputPanel
import com.codr.app.ui.Screen
import com.codr.app.ui.SymbolBar
import com.codr.app.ui.TopBar
import com.codr.app.ui.insert
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

data class Example(val title: String, val file: String, val withSpawn: Boolean = true)

val examples = listOf(
    Example("Tower", "01_tower"),
    Example("Falling balls", "02_falling_balls"),
    Example("Touch pad", "03_touch_pad"),
    Example("Spinner", "04_spinner"),
    Example("Sliding door", "05_tween_door"),
    Example("Rainbow wall", "06_rainbow_wall"),
    Example("Obby (press Play)", "07_obby", withSpawn = false),
    Example("Speed & jump pads (press Play)", "08_pads"),
)

/** What the running game wants shown on top of the 3D view. */
class GameUiState {
    var gui by mutableStateOf<List<GuiItem>>(emptyList())
    var leaderstats by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var prompts by mutableStateOf<List<PromptInfo>>(emptyList())

    fun clear() {
        gui = emptyList(); leaderstats = emptyList(); prompts = emptyList()
    }
}

/** Connects the Luau runtime to the 3D scene, the game UI and saved data. */
private class SceneHost(
    private val scene: Scene,
    private val ui: GameUiState,
    private val events: ConcurrentLinkedQueue<String>,
    private val store: (String, String, String, String) -> String,
    sink: (OutKind, String) -> Unit,
) : LuauHost(sink) {
    private val main = Handler(Looper.getMainLooper())
    override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
    override fun onPartRemove(id: Int) = scene.remove(id)
    override fun partPosition(id: Int): DoubleArray? = scene.position(id)
    override fun pollTouches(): IntArray = scene.pollTouches()
    override fun charCommand(cmd: String, args: DoubleArray): DoubleArray? = scene.charCommand(cmd, args)
    override fun pollEvents(): Array<String> {
        val out = ArrayList<String>()
        while (true) out.add(events.poll() ?: break)
        return out.toTypedArray()
    }
    override fun onGui(cmd: String, data: String) {
        main.post {
            when (cmd) {
                "gui" -> ui.gui = parseGui(data)
                "leaderstats" -> ui.leaderstats = parseLeaderstats(data)
                "prompts" -> ui.prompts = parsePrompts(data)
            }
        }
    }
    override fun store(op: String, name: String, key: String, value: String) = store.invoke(op, name, key, value)
}

private enum class ExportKind { PROJECT, SNAPSHOT }

/** Opens the most recent project, or makes one from [initialCode] (e.g. from the playground). */
@Composable
fun WorkspaceScreen(state: AppState, projectId: String?, initialCode: String?) {
    val context = LocalContext.current
    val store = state.projects
    val project = remember(projectId, initialCode) {
        when {
            projectId != null -> state.openProject(projectId)
            initialCode != null -> Project.blank("Playground script", initialCode).also { store.saveNow(it); state.rememberProject(it) }
            else -> state.progress.lastProject()?.let { state.openProject(it) }
                ?: store.list().firstOrNull()?.let { state.openProject(it.id) }
                ?: Project.blank("My first game", loadExample(context, "01_tower")).also { store.saveNow(it); state.rememberProject(it) }
        }
    }
    if (project == null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar("3D Workspace", onBack = { state.back() })
            Text("This project couldn't be opened.", modifier = Modifier.padding(20.dp))
        }
        return
    }
    if (!state.progress.isInstalled("luau")) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar(project.name, onBack = { state.back() })
            Column(Modifier.padding(16.dp)) { InstallBanner(state, "luau") }
        }
        return
    }
    ProjectWorkspace(state, project)
}

fun loadExample(context: android.content.Context, file: String) =
    context.assets.open("luau/examples/$file.luau").bufferedReader().use { it.readText() }

@Composable
private fun ProjectWorkspace(state: AppState, project: Project) {
    val context = LocalContext.current
    val store = state.projects
    val scene = remember { Scene() }
    val camera = remember { Camera() }
    val dark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    val luau = state.runners.luau
    val output = remember { OutputBuffer() }
    val ui = remember { GameUiState() }
    val events = remember { ConcurrentLinkedQueue<String>() }
    var running by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var version by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(project.scripts().firstOrNull()?.id) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf<String?>(null) }
    var exportKind by remember { mutableStateOf(ExportKind.PROJECT) }
    var publishStatus by remember { mutableStateOf<String?>(null) }
    var publishing by remember { mutableStateOf(false) }
    var pendingFile by remember { mutableStateOf<String?>(null) }
    var hud by remember { mutableStateOf(Hud()) }
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }

    fun changed() {
        version++
        store.autosave(project)
    }

    // Claude (in the app or over MCP) can change the project; redraw when it does
    LaunchedEffect(state.projectEdits) { if (state.projectEdits > 0) version++ }
    val openScript: Node? = selected?.let { project.findById(it) }?.takeIf { it.isScript }
    var code by remember(openScript?.id, state.projectEdits) {
        mutableStateOf(TextFieldValue(openScript?.source ?: "", TextRange(0)))
    }

    LaunchedEffect(project.id) {
        state.progress.setLastProject(project.id)
        state.workspaceTools.currentProjectId = project.id
    }
    var askBit by remember { mutableStateOf(false) }

    fun run(play: Boolean) {
        if (running) {
            luau.stop()
            return
        }
        running = true
        playing = play
        output.clear()
        ui.clear()
        events.clear()
        scene.clear()
        if (!play) tab = 2
        camera.follow = play
        if (play) {
            camera.distance = 22f
            camera.pitch = 0.35f
        }
        state.progress.markActiveToday()
        val tree = LuauTreeWriter.write(project.roots)
        val host = SceneHost(scene, ui, events, { op, name, key, value ->
            when (op) {
                "get" -> store.dataGet(project.id, name, key)
                "set" -> { store.dataSet(project.id, name, key, value); "" }
                "remove" -> { store.dataSet(project.id, name, key, null); "" }
                else -> ""
            }
        }) { k, t -> output.add(k, t) }
        scope.launch {
            try {
                val mode = if (play) LuauNative.MODE_PLAY else LuauNative.MODE_3D
                luau.runWithHost("", host, mode, tree)
            } catch (e: Throwable) {
                output.add(OutKind.ERROR, (e.message ?: e.toString()) + "\n")
            }
            output.finish()
            running = false
            playing = false
            camera.follow = false
            ui.clear()
            scene.character?.let { it.inputX = 0.0; it.inputZ = 0.0; it.jumpHeld = false }
        }
    }

    LaunchedEffect(playing) {
        while (playing) {
            val c = scene.character
            hud = if (c == null) Hud() else Hud(true, c.alive, c.health, c.maxHealth)
            delay(100)
        }
        hud = Hud()
    }

    DisposableEffect(project.id) {
        onDispose {
            luau.stop()
            store.flush(project)
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val data = pendingFile
        if (uri != null && data != null) {
            context.contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray()) }
            output.add(OutKind.INFO, "Saved. Open it in Roblox Studio on a computer (File → Open from File).\n")
            tab = 2
        }
        pendingFile = null
    }

    fun buildPlace(kind: ExportKind): String =
        if (kind == ExportKind.PROJECT) RbxlxWriter.project(project.roots) else RbxlxWriter.snapshot(scene.snapshot())

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        TopBar(project.name, onBack = { state.back() }) {
            TextButton(onClick = { askBit = true }) { Text("Ask Bit") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("All projects") }, onClick = { menu = false; state.go(Screen.Projects) })
                    DropdownMenuItem(text = { Text("Rename project") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text("Save as Roblox place file") }, onClick = { menu = false; exportDialog = "save" })
                    DropdownMenuItem(text = { Text("Publish to Roblox") }, onClick = { menu = false; publishStatus = null; exportDialog = "publish" })
                    DropdownMenuItem(text = { Text("Share place file") }, onClick = {
                        menu = false
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val safe = project.name.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "CodrPlace" }
                        val file = File(dir, "$safe.rbxlx").apply { writeText(buildPlace(ExportKind.PROJECT)) }
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/octet-stream"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Share place file"))
                    })
                    DropdownMenuItem(text = { Text("Clear saved game data") }, onClick = {
                        menu = false
                        store.clearData(project.id)
                        output.add(OutKind.INFO, "Cleared everything this game saved with DataStoreService.\n")
                    })
                }
            }
        }

        // 3D view (fills the screen while playing)
        Box(
            Modifier
                .fillMaxWidth()
                .weight(if (playing) 1f else 0.46f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(8.dp))
                .onSizeChanged { viewSize = it }
        ) {
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        setEGLConfigChooser(8, 8, 8, 8, 16, 4)
                        setRenderer(SceneRenderer(scene, camera, dark))
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    }
                },
                onRelease = { it.onPause() },
                modifier = Modifier.fillMaxSize(),
            )
            // gestures: drag to orbit, two fingers to pan and zoom, tap to click a part
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val start = down.position
                            val startTime = System.currentTimeMillis()
                            var moved = 0f
                            var multi = false
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size == 1) {
                                    val d = pressed[0].positionChange()
                                    moved += kotlin.math.abs(d.x) + kotlin.math.abs(d.y)
                                    camera.orbit(d.x, d.y)
                                } else if (pressed.size >= 2) {
                                    multi = true
                                    camera.zoom(event.calculateZoom())
                                    val pan = event.calculatePan()
                                    camera.pan(pan.x, pan.y)
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            if (!multi && moved < 18f && System.currentTimeMillis() - startTime < 350) {
                                tapPart(scene, camera, start, viewSize)?.let { events.add("click $it") }
                            }
                        }
                    }
            )
            if (playing) {
                PlayOverlay(scene, camera, hud, output, ui, events, onStop = { luau.stop() })
            } else {
                IconButton(
                    onClick = { camera.reset() },
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(50)),
                ) { Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "Reset camera") }
                Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (running) {
                        Button(onClick = { luau.stop() }) { Text("Stop") }
                    } else {
                        OutlinedButton(
                            onClick = { run(false) },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) { Text("Run") }
                        Button(onClick = { run(true) }) { Text("Play") }
                    }
                }
                Text(
                    "drag to orbit · pinch to zoom · tap a part to click it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                )
            }
        }
        if (playing) return@Column

        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background, modifier = Modifier.padding(top = 4.dp)) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Explorer") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(openScript?.name ?: "Script", maxLines = 1) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(if (running) "Output •" else "Output") })
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(0.54f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (tab) {
                0 -> ExplorerTree(project, version, selected, onSelect = { n ->
                    selected = n.id
                    if (n.isScript) tab = 1
                }, onChanged = { changed() })
                1 -> if (openScript == null) {
                    Text("Pick a script in the Explorer, or add one with ⋮ → Add inside… → Script.", color = extra.muted)
                    ScriptPicker(project, onPick = { selected = it.id })
                } else {
                    ScriptPicker(project, current = openScript, onPick = { selected = it.id })
                    CodeEditor(
                        value = code,
                        onValueChange = {
                            code = it
                            openScript.source = it.text
                            store.autosave(project)
                        },
                        language = "luau",
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 12,
                    )
                    SymbolBar(onInsert = {
                        code = code.insert(it)
                        openScript.source = code.text
                        store.autosave(project)
                    }, modifier = Modifier.clip(RoundedCornerShape(6.dp)))
                }
                else -> OutputPanel(output.lines, running, Modifier.fillMaxWidth(), placeholder = "Press Run or Play. print() output shows here.")
            }
        }
    }

    if (askBit) AssistantSheet(state, project.id, onDismiss = { askBit = false })

    if (renaming) {
        var text by remember { mutableStateOf(project.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename project") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) { project.name = text.trim(); changed() }
                    renaming = false
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }

    exportDialog?.let { mode ->
        val settings = remember { RobloxSettings(context) }
        val target = remember(mode) { settings.load() }
        AlertDialog(
            onDismissRequest = { if (!publishing) exportDialog = null },
            title = { Text(if (mode == "save") "Save Roblox place file" else "Publish to Roblox") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportChoice(exportKind == ExportKind.PROJECT, "The whole project",
                        "Every part, script, GUI and value, in the same places as in the Explorer.") { exportKind = ExportKind.PROJECT }
                    ExportChoice(exportKind == ExportKind.SNAPSHOT, "Snapshot of the 3D view",
                        "Just the parts you see right now (including ones scripts made), with no scripts.") { exportKind = ExportKind.SNAPSHOT }
                    if (mode == "publish") {
                        if (!target.complete) {
                            Text("Set up your API key and game IDs first in Settings → Publish to Roblox.", color = extra.warn)
                        } else {
                            Text("This replaces everything in place ${target.placeId}.", color = extra.warn, style = MaterialTheme.typography.bodyMedium)
                        }
                        publishStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            },
            confirmButton = {
                if (mode == "save") {
                    TextButton(onClick = {
                        pendingFile = buildPlace(exportKind)
                        exportDialog = null
                        saveLauncher.launch(project.name.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "CodrPlace" } + ".rbxlx")
                    }) { Text("Save") }
                } else if (!target.complete) {
                    TextButton(onClick = { exportDialog = null; state.go(Screen.Settings) }) { Text("Open settings") }
                } else {
                    TextButton(enabled = !publishing, onClick = {
                        publishing = true
                        publishStatus = "Publishing…"
                        val place = buildPlace(exportKind)
                        scope.launch {
                            publishStatus = when (val r = RobloxPublisher.publish(target, place)) {
                                is RobloxPublisher.Result.Ok -> "Published" + (r.version?.let { " as version $it" } ?: "") + ". Open the game on Roblox to play it."
                                is RobloxPublisher.Result.Failed -> r.message
                            }
                            publishing = false
                        }
                    }) { Text(if (publishing) "Publishing…" else "Publish") }
                }
            },
            dismissButton = { TextButton(enabled = !publishing, onClick = { exportDialog = null }) { Text("Close") } },
        )
    }
}

private fun tapPart(scene: Scene, camera: Camera, at: Offset, size: IntSize): Int? {
    val o = DoubleArray(3)
    val d = DoubleArray(3)
    camera.ray(at.x, at.y, size.width, size.height, o, d)
    return scene.pick(o, d)
}

@Composable
private fun ScriptPicker(project: Project, current: Node? = null, onPick: (Node) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val scripts = project.scripts()
    Box {
        OutlinedButton(onClick = { open = true }, enabled = scripts.isNotEmpty()) {
            Text(current?.let { "${it.className}: ${it.name}" } ?: "Choose a script (${scripts.size})", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (s in scripts) {
                val parent = project.parentOf(s)?.name ?: ""
                DropdownMenuItem(text = { Text("${s.name}  ·  ${s.className} in $parent", maxLines = 1) }, onClick = { open = false; onPick(s) })
            }
        }
    }
}

@Composable
private fun ExportChoice(selected: Boolean, title: String, body: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(Modifier.width(4.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

private data class Hud(
    val hasCharacter: Boolean = false,
    val alive: Boolean = true,
    val health: Double = 100.0,
    val maxHealth: Double = 100.0,
)

@Composable
private fun BoxScope.PlayOverlay(
    scene: Scene,
    camera: Camera,
    hud: Hud,
    output: OutputBuffer,
    ui: GameUiState,
    events: ConcurrentLinkedQueue<String>,
    onStop: () -> Unit,
) {
    // the game's own ScreenGuis sit under Codr's controls
    GameGui(ui.gui) { id -> events.add("gui $id") }

    val recent = output.lines.takeLast(4)
    Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 170.dp).fillMaxWidth(0.62f)) {
        for (line in recent) {
            Text(
                line.text,
                style = CodeStyle.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = when (line.kind) {
                    OutKind.ERROR -> Color(0xFFFF8A80)
                    OutKind.WARN -> Color(0xFFFFD180)
                    else -> Color.White
                },
                maxLines = 2,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
            Spacer(Modifier.height(2.dp))
        }
    }
    Row(Modifier.align(Alignment.TopEnd).padding(8.dp), verticalAlignment = Alignment.Top) {
        Leaderstats(ui.leaderstats, "Player1")
        Spacer(Modifier.width(8.dp))
        Button(onClick = onStop) { Text("Stop") }
    }
    if (hud.hasCharacter) {
        HealthBar(hud.health, hud.maxHealth, Modifier.align(Alignment.TopCenter).padding(top = 58.dp))
    }
    if (hud.hasCharacter && !hud.alive) {
        Text(
            "You died. Respawning…",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
    if (ui.prompts.isNotEmpty()) {
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in ui.prompts) PromptButton(p) { events.add("prompt ${p.id}") }
        }
    }
    Joystick(
        onMove = { x, y ->
            val (wx, wz) = cameraRelative(camera, x, y)
            scene.character?.let { it.inputX = wx; it.inputZ = wz }
            lastStick[0] = x; lastStick[1] = y
        },
        modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
    )
    JumpButton(
        onHeld = { held -> scene.character?.jumpHeld = held },
        modifier = Modifier.align(Alignment.BottomEnd).padding(28.dp),
    )
    // keep "forward" relative to the camera while the camera turns and the stick is held,
    // and pass input on to a newly spawned character
    LaunchedEffect(Unit) {
        lastStick.fill(0f)
        while (true) {
            val c = scene.character
            if (c != null) {
                val (wx, wz) = cameraRelative(camera, lastStick[0], lastStick[1])
                if (lastStick[0] != 0f || lastStick[1] != 0f) {
                    c.inputX = wx; c.inputZ = wz
                } else {
                    c.inputX = 0.0; c.inputZ = 0.0
                }
            }
            delay(16)
        }
    }
}

private val lastStick = FloatArray(2)
