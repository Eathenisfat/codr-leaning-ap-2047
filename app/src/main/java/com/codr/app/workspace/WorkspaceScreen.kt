package com.codr.app.workspace

import android.content.Intent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import com.codr.app.roblox.RobloxAssets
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
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

data class Example(val title: String, val file: String)

val examples = listOf(
    Example("Tower", "01_tower"),
    Example("Falling balls", "02_falling_balls"),
    Example("Touch pad", "03_touch_pad"),
    Example("Spinner", "04_spinner"),
    Example("Sliding door", "05_tween_door"),
    Example("Rainbow wall", "06_rainbow_wall"),
    Example("Obby (press Play)", "07_obby"),
    Example("Speed & jump pads (press Play)", "08_pads"),
)

/** What the running game wants shown on top of the 3D view. */
class GameUiState {
    var gui by mutableStateOf(GuiPage.EMPTY)
    var tools by mutableStateOf<List<ToolSlot>>(emptyList())
    /** ContextActionService buttons: name and title. */
    var actions by mutableStateOf<List<Pair<String, String>>>(emptyList())
    val chat = mutableStateListOf<Pair<String, String>>()
    val notes = mutableStateListOf<GameNote>()
    val bubbles = mutableStateListOf<GameBubble>()
    var purchase by mutableStateOf<Pair<String, String>?>(null)
    var typing by mutableStateOf(0)
    var hidden by mutableStateOf<Set<String>>(emptySet())
    var leaderstats by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var prompts by mutableStateOf<List<PromptInfo>>(emptyList())
    var others by mutableStateOf(Others())

    fun clear() {
        gui = GuiPage.EMPTY; leaderstats = emptyList(); prompts = emptyList()
        tools = emptyList(); actions = emptyList(); chat.clear(); notes.clear(); bubbles.clear()
        purchase = null; typing = 0; hidden = emptySet(); others = Others()
    }
}

class GameNote(val title: String, val text: String, val until: Long)
class GameBubble(val part: Int, val text: String, val until: Long)

/** Connects the Luau runtime to the 3D scene, the game UI and saved data. */
private class SceneHost(
    private val scene: Scene,
    private val ui: GameUiState,
    private val events: ConcurrentLinkedQueue<String>,
    private val camera: Camera,
    private val sounds: SoundPlayer,
    private val store: (String, String, String, String) -> String,
    sink: (OutKind, String) -> Unit,
) : LuauHost(sink) {
    private val main = Handler(Looper.getMainLooper())
    override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
    override fun onPartRemove(id: Int) = scene.remove(id)
    override fun partTransform(id: Int): DoubleArray? = scene.transform(id)
    override fun pollTouches(): IntArray = scene.pollTouches()
    override fun worldCommand(cmd: String, args: DoubleArray): DoubleArray? = scene.command(cmd, args)
    override fun pollEvents(): Array<String> {
        val out = ArrayList<String>()
        while (true) out.add(events.poll() ?: break)
        return out.toTypedArray()
    }
    override fun onGui(cmd: String, data: String) {
        if (scene.stage.command(cmd, data)) return
        when (cmd) {
            "camera" -> return camera.command(data)
            "sound" -> return sounds.command(data)
        }
        main.post {
            when (cmd) {
                "gui" -> ui.gui = GuiPage.parse(data)
                "tools" -> ui.tools = parseTools(data)
                "actions" -> ui.actions = data.lines().filter { it.isNotBlank() }.map { it.split('\t') }.sortedBy { it[2].toInt() }.map { it[0] to it[1] }
                "chat" -> { val f = data.split('\t'); ui.chat += f[0] to f[1]; if (ui.chat.size > 60) ui.chat.removeAt(0) }
                "notify" -> { val f = data.split('\t'); ui.notes += GameNote(f[0], f[1], System.currentTimeMillis() + (f[2].toFloat() * 1000).toLong()) }
                "bubble" -> { val f = data.split('\t'); ui.bubbles += GameBubble(f[0].toInt(), f[1], System.currentTimeMillis() + 6000) }
                "purchase" -> { val f = data.split('\t'); ui.purchase = f[0] to f[1] }
                "focus" -> ui.typing = data.toIntOrNull() ?: 0
                "coregui" -> ui.hidden = data.split(' ').toSet()
                "leaderstats" -> ui.leaderstats = parseLeaderstats(data)
                "players" -> ui.others = Others.parse(data)
                "prompts" -> ui.prompts = parsePrompts(data)
            }
        }
    }
    override fun store(op: String, name: String, key: String, value: String) = store.invoke(op, name, key, value)
}

private enum class ExportKind { PROJECT, SNAPSHOT }

/** Opens the most recent project, or makes one from [initialCode] (e.g. from the playground). */
@Composable
fun WorkspaceScreen(state: AppState, projectId: String?, initialCode: String?, start: String? = null, title: String? = null) {
    val context = LocalContext.current
    val store = state.projects
    val project = remember(projectId, initialCode) {
        when {
            projectId != null -> state.openProject(projectId)
            // examples are only kept once you change something
            initialCode != null && start != null -> Project.blank(title ?: "Example", initialCode, com.codr.app.project.Bake.parts(context, initialCode)).also { state.rememberProject(it) }
            initialCode != null -> Project.blank("Playground script", initialCode).also { store.saveNow(it); state.rememberProject(it) }
            else -> state.progress.lastProject()?.let { state.openProject(it) }
                ?: store.list().firstOrNull()?.let { state.openProject(it.id) }
                ?: exampleProject(context, "My first game", "01_tower").also { store.saveNow(it); state.rememberProject(it) }
        }
    }
    if (project == null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopBar("3D Workspace", onBack = { state.back() })
            Text("This project couldn't be opened.", modifier = Modifier.padding(20.dp))
        }
        return
    }
    ProjectWorkspace(state, project, start)
}

fun loadExample(context: android.content.Context, file: String) =
    context.assets.open("luau/examples/$file.luau").bufferedReader().use { it.readText() }

/** An example as a project of your own, with its parts in the Explorer. */
fun exampleProject(context: android.content.Context, name: String, file: String): Project {
    val code = loadExample(context, file)
    return Project.blank(name, code, com.codr.app.project.Bake.parts(context, code))
}

/** Puts the project's parts in the 3D view without running any scripts. [tree] is a project written without scripts. Returns which part (by its number in the scene) is which node. */
internal fun showProject(context: android.content.Context, tree: String, scene: Scene, renderer: SceneRenderer): Map<Int, Int> {
    val nodes = HashMap<Int, Int>()
    val token = LuauNative.newCancelToken()
    val host = object : LuauHost({ _, _ -> }) {
        override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
        override fun onPartRemove(id: Int) = scene.remove(id)
        override fun partTransform(id: Int) = scene.transform(id)
        override fun worldCommand(cmd: String, args: DoubleArray): DoubleArray? {
            // the first pause means everything is there
            if (cmd == "idle") LuauNative.cancel(token)
            return scene.command(cmd, args)
        }
        override fun onGui(cmd: String, data: String) {
            if (cmd == "partnodes") data.lines().forEach { l -> l.split(' ').let { if (it.size == 2) nodes[it[0].toInt()] = it[1].toInt() } }
            else if (cmd == "gui") renderer.panels = GuiPage.parse(data).panels
            else scene.stage.command(cmd, data)
        }
    }
    renderer.hold = true
    try {
        scene.clear()
        scene.still = true
        LuauNative.run(LuauNative.shim(context), "", LuauNative.MODE_3D, 8.0, token, host, tree)
    } finally {
        LuauNative.freeCancelToken(token)
        renderer.hold = false
    }
    return nodes
}

/** Runs a lesson's exercise in a world nobody sees, for at most fifteen seconds. */
suspend fun runExercise(runner: com.codr.app.run.LuauRunner, state: AppState, code: String, how: String?, sink: (com.codr.app.run.OutKind, String) -> Unit): Boolean {
    val host = LessonWorld(sink)
    val mode = when (how) { "play" -> LuauNative.MODE_PLAY; "3d" -> LuauNative.MODE_3D; else -> LuauNative.MODE_TEXT }
    return kotlinx.coroutines.coroutineScope {
        val limit = launch { kotlinx.coroutines.delay(15000); runner.stop() }
        try {
            runner.runWithHost(code, host, mode)
        } finally {
            limit.cancel()
            host.close()
        }
    }
}

@Composable
private fun ProjectWorkspace(state: AppState, project: Project, start: String?) {
    val context = LocalContext.current
    val store = state.projects
    val scene = remember { Scene() }
    val camera = remember { Camera() }
    val assets = remember { RobloxAssets.get(context) }
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val luau = state.runners.luau
    val output = remember { OutputBuffer() }
    val ui = remember { GameUiState() }
    val events = remember { ConcurrentLinkedQueue<String>() }
    val sounds = remember { SoundPlayer(assets, { scene.position(it) }, { camera.frame() }, { events.add(it) }) }
    val renderer = remember { SceneRenderer(scene, camera, assets, density) }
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
    var pressed by remember { mutableIntStateOf(0) }
    val painter = remember { GuiPainter(assets) }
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
        if (start == null) state.progress.setLastProject(project.id)
        state.workspaceTools.currentProjectId = project.id
    }
    // said once for each project, until something else in it can't be shown
    val notes = remember { context.getSharedPreferences("unseen", android.content.Context.MODE_PRIVATE) }
    var note by remember { mutableStateOf(com.codr.app.project.unseenNote(project.roots)?.takeIf { it != notes.getString(project.id, null) }) }
    var askBit by remember { mutableStateOf(false) }

    // while nothing runs, the 3D view shows the project as it is in the Explorer
    val world = remember { kotlinx.coroutines.sync.Mutex() }
    var stopped by remember { mutableIntStateOf(0) }
    var partNodes by remember { mutableStateOf(emptyMap<Int, Int>()) }
    if (running) renderer.panels = ui.gui.panels
    LaunchedEffect(version, stopped) {
        if (running || start != null && version == 0 && stopped == 0) return@LaunchedEffect
        delay(120) // several changes in a row, such as typing a number, are one
        world.withLock {
            if (running) return@withLock
            val tree = LuauTreeWriter.write(project.roots, scripts = false)
            partNodes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { showProject(context, tree, scene, renderer) }
        }
    }

    var closing by remember { mutableStateOf(false) }
    /** Lets the game save first, the way a Roblox server does when it closes. A second press doesn't wait. */
    fun stopGame() {
        if (!running) return
        if (closing) return luau.stop()
        closing = true
        events.add("close")
        scope.launch { delay(2500); if (closing) luau.stop() }
    }

    fun run(play: Boolean) {
        if (running) return stopGame()
        running = true
        playing = play
        output.clear()
        ui.clear()
        events.clear()
        if (!play) tab = 2
        camera.script = null
        camera.follow = play
        if (play) {
            camera.distance = 22f
            camera.pitch = 0.35f
        }
        state.progress.markActiveToday()
        val tree = LuauTreeWriter.write(project.roots)
        val host = SceneHost(scene, ui, events, camera, sounds, { op, name, key, value ->
            when (op) {
                "get" -> store.dataGet(project.id, name, key)
                "set" -> { store.dataSet(project.id, name, key, value); "" }
                "remove" -> { store.dataSet(project.id, name, key, null); "" }
                else -> ""
            }
        }) { k, t -> output.add(k, t) }
        scope.launch {
            world.lock()
            scene.clear()
            scene.still = false
            try {
                val mode = if (play) LuauNative.MODE_PLAY else LuauNative.MODE_3D
                luau.runWithHost("", host, mode, tree)
            } catch (e: Throwable) {
                output.add(OutKind.ERROR, (e.message ?: e.toString()) + "\n")
            }
            output.finish()
            running = false
            if (closing) stopped++
            closing = false
            playing = false
            camera.follow = false
            camera.script = null
            camera.fov = 55f
            camera.minDistance = 5f
            camera.zoom(1f)
            sounds.stopAll()
            ui.clear()
            scene.character?.let { it.inputX = 0.0; it.inputZ = 0.0; it.jumpHeld = false }
            world.unlock()
        }
    }

    // where the camera is and how big the view is, for workspace.CurrentCamera
    LaunchedEffect(running) {
        while (running) {
            val c = camera.frame()
            events.add("view ${viewSize.width / density} ${viewSize.height / density} " + c.joinToString(" "))
            delay(33)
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

    var leaving by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(running) { leaving = true; stopGame() }
    LaunchedEffect(running, leaving) { if (leaving && !running) state.back() }

    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (start != null && !started) {
            started = true
            run(start == "play")
        }
    }
    val firstSources = remember { project.scripts().associate { it.id to it.source } }

    DisposableEffect(project.id) {
        onDispose {
            luau.stop()
            if (start == null || version > 0 || project.scripts().any { it.source != firstSources[it.id] }) store.flush(project)
            sounds.close()
            renderer.paused = true
            scene.close()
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
        TopBar(project.name, onBack = { if (running) { leaving = true; stopGame() } else state.back() }) {
            TextButton(onClick = { askBit = true }) { Text("Ask Bit") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("All projects") }, onClick = { menu = false; state.go(Screen.Projects) })
                    DropdownMenuItem(text = { Text("Roblox reference") }, onClick = { menu = false; state.go(Screen.RobloxApi) })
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
                    WorldView(ctx, renderer)
                },
                onRelease = { it.stop() },
                modifier = Modifier.fillMaxSize(),
            )
            // drag to look around, two fingers to pan and zoom, tap to click; the game's own buttons come first
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    playTouches(
                        camera, page = { ui.gui },
                        onWorldTap = { at ->
                            val (item, part) = worldTap(scene, camera, ui.gui, at, viewSize.width, viewSize.height, density)
                            if (item != null) {
                                if (item.isButton) { events.add("g ${item.id} down"); events.add("g ${item.id} up"); events.add("g ${item.id} click") }
                                else if (item.kind == "box") { events.add("focus ${item.id}"); ui.typing = item.id }
                            } else if (part != null && running) {
                                events.add("click $part")
                            } else if (part != null) {
                                partNodes[part]?.let { selected = it; tab = 0 }
                            }
                        },
                        onPressed = { pressed = it },
                        onHold = { events.add(if (it) "use 1" else "use 0") },
                        send = { e ->
                            if (e.startsWith("focus ")) ui.typing = e.substring(6).toInt()
                            if (running) events.add(e)
                        },
                    )
                }
            )
            if (playing) {
                PlayOverlay(scene, camera, hud, output, ui, events, painter, pressed, assets.version, onStop = { stopGame() })
            } else {
                IconButton(
                    onClick = { camera.reset() },
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(50)),
                ) { Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "Reset camera") }
                Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (running) {
                        Button(onClick = { stopGame() }) { Text(if (closing) "Stopping" else "Stop") }
                    } else {
                        OutlinedButton(
                            onClick = { run(false) },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) { Text("Run") }
                        Button(onClick = { run(true) }) { Text("Play") }
                    }
                }
                Text(
                    if (running) "drag to orbit · pinch to zoom · tap a part to click it" else "drag to orbit · pinch to zoom · tap a part to find it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                )
            }
        }
        if (playing) return@Column

        if (note != null) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(note!!, style = MaterialTheme.typography.bodySmall, color = extra.warn, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    notes.edit().putString(project.id, note).apply()
                    note = null
                }) { Text("Got it") }
            }
        }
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
                        "Just the parts you see right now, with no scripts. Do this while it runs to keep the parts your scripts made.") { exportKind = ExportKind.SNAPSHOT }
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
    painter: GuiPainter,
    pressed: Int,
    pictures: Int,
    onStop: () -> Unit,
) {
    var players by remember { mutableStateOf(false) }
    // the game's own ScreenGuis sit under Codr's controls
    GameGui(ui.gui, painter, pressed, pictures)
    Bubbles(scene, camera, ui)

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
        if ("PlayerList" !in ui.hidden && "All" !in ui.hidden) Leaderstats(ui.leaderstats, "Player1")
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Button(onClick = onStop) { Text("Stop") }
            TextButton(
                onClick = { players = true },
                colors = ButtonDefaults.textButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White),
            ) { Text("Players") }
        }
    }
    if (players) PlayersSheet(ui, send = { events.add(it) }, onDismiss = { players = false })
    if (hud.hasCharacter && "Health" !in ui.hidden && "All" !in ui.hidden) {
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
    if (ui.actions.isNotEmpty()) {
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 118.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, title) in ui.actions.takeLast(4)) ActionButton(title, onHeld = { events.add("action ${if (it) 1 else 0} $name") })
        }
    }
    if (ui.tools.isNotEmpty() && "Backpack" !in ui.hidden && "All" !in ui.hidden) {
        Hotbar(ui.tools, onPick = { events.add("tool $it") }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).fillMaxWidth(0.46f))
    }
    GameExtras(ui, events)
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

/** Chat, notifications, the practice shop prompt and the typing bar. */
@Composable
private fun BoxScope.GameExtras(ui: GameUiState, events: ConcurrentLinkedQueue<String>) {
    var chatOpen by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf("") }
    if ("Chat" !in ui.hidden && "All" !in ui.hidden) {
        Column(Modifier.align(Alignment.TopStart).padding(8.dp).fillMaxWidth(0.6f)) {
            TextButton(
                onClick = { chatOpen = !chatOpen },
                colors = ButtonDefaults.textButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White),
            ) { Text(if (chatOpen) "Close chat" else "Chat") }
            val shown = if (chatOpen) ui.chat.takeLast(9) else ui.chat.takeLast(2)
            for ((who, text) in shown) {
                Text(
                    if (who.isEmpty()) text else "$who $text", color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (chatOpen) {
                OutlinedTextField(
                    line, { line = it }, singleLine = true, placeholder = { Text("Say something") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (line.isNotBlank()) events.add("chat " + line.trim())
                        line = ""
                    }),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface),
                )
            }
        }
    }
    if (ui.notes.isNotEmpty()) {
        LaunchedEffect(ui.notes.size) {
            while (ui.notes.isNotEmpty()) { delay(300); ui.notes.removeAll { it.until < System.currentTimeMillis() } }
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in ui.notes.takeLast(3)) {
                Column(Modifier.width(210.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(10.dp)) {
                    Text(n.title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                    if (n.text.isNotEmpty()) Text(n.text, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                }
            }
        }
    }
    ui.purchase?.let { (kind, id) ->
        fun answer(yes: Boolean) { events.add("bought $kind $id ${if (yes) 1 else 0}"); ui.purchase = null }
        AlertDialog(
            onDismissRequest = { answer(false) },
            title = { Text(when (kind) { "pass" -> "Buy game pass $id?"; "product" -> "Buy product $id?"; else -> "Buy item $id?" }) },
            text = { Text("This is practice: no Robux and no real purchase. Pick what the player does, and see how your game handles it.") },
            confirmButton = { TextButton(onClick = { answer(true) }) { Text("Player buys it") } },
            dismissButton = { TextButton(onClick = { answer(false) }) { Text("Player cancels") } },
        )
    }
    if (ui.typing != 0) {
        val id = ui.typing
        val item = ui.gui.screen.firstOrNull { it.id == id } ?: ui.gui.panels.firstNotNullOfOrNull { p -> p.items.firstOrNull { it.id == id } }
        val focus = remember(id) { FocusRequester() }
        var text by remember(id) { mutableStateOf(item?.text ?: "") }
        // the script may empty the box as it's picked (ClearTextOnFocus)
        LaunchedEffect(id) { delay(120); text = ui.gui.screen.firstOrNull { it.id == id }?.text ?: text; focus.requestFocus() }
        fun done(enter: Boolean) { events.add("blur $id ${if (enter) 1 else 0}"); ui.typing = 0 }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                text,
                { text = it; events.add("text $id " + it.replace("\\", "\\\\").replace("\n", "\\n")) },
                singleLine = true, modifier = Modifier.weight(1f).focusRequester(focus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done(true) }),
            )
            TextButton(onClick = { done(true) }) { Text("Done") }
        }
    }
}

/** Speech bubbles over heads. */
@Composable
private fun Bubbles(scene: Scene, camera: Camera, ui: GameUiState) {
    if (ui.bubbles.isEmpty()) return
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { tick++ }
            if (ui.bubbles.any { it.until < System.currentTimeMillis() }) ui.bubbles.removeAll { it.until < System.currentTimeMillis() }
        }
    }
    for ((part, list) in ui.bubbles.groupBy { it.part }) {
        Column(
            Modifier.layout { m, c ->
                tick.hashCode()
                val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = 220.dp.roundToPx()))
                layout(0, 0) {
                    val at = scene.position(part) ?: return@layout
                    val s = camera.screen(at[0], at[1] + 1.6, at[2]) ?: return@layout
                    p.place((s.first - p.width / 2).toInt(), (s.second - p.height).toInt())
                }
            },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (b in list.takeLast(3)) {
                Text(b.text, color = Color(0xFF26282C), fontSize = 14.sp, modifier = Modifier.background(Color.White, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
    }
}
