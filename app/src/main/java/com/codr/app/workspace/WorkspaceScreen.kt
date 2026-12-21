package com.codr.app.workspace

import android.content.Intent
import android.opengl.GLSurfaceView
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.codr.app.run.LuauNative
import com.codr.app.ui.theme.CodeStyle
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.codr.app.roblox.RbxlxWriter
import com.codr.app.roblox.RobloxPublisher
import com.codr.app.roblox.RobloxSettings
import com.codr.app.run.LuauHost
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
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.launch
import java.io.File

private data class Example(val title: String, val file: String)

private val examples = listOf(
    Example("Tower", "01_tower"),
    Example("Falling balls", "02_falling_balls"),
    Example("Touch pad", "03_touch_pad"),
    Example("Spinner", "04_spinner"),
    Example("Sliding door", "05_tween_door"),
    Example("Rainbow wall", "06_rainbow_wall"),
    Example("Obby (press Play)", "07_obby"),
    Example("Speed & jump pads (press Play)", "08_pads"),
)

/** Connects the Luau runtime to the 3D scene. */
private class SceneHost(private val scene: Scene, sink: (OutKind, String) -> Unit) : LuauHost(sink) {
    override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
    override fun onPartRemove(id: Int) = scene.remove(id)
    override fun partPosition(id: Int): DoubleArray? = scene.position(id)
    override fun pollTouches(): IntArray = scene.pollTouches()
    override fun charCommand(cmd: String, args: DoubleArray): DoubleArray? = scene.charCommand(cmd, args)
}

private enum class ExportKind { SCRIPT, SNAPSHOT }

@Composable
fun WorkspaceScreen(state: AppState, initialCode: String?) {
    val context = LocalContext.current
    val scene = remember { Scene() }
    val camera = remember { Camera() }
    val dark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    val luau = state.runners.luau
    val output = remember { OutputBuffer() }
    var running by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var examplesMenu by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf<String?>(null) } // "save" or "publish"
    var exportKind by remember { mutableStateOf(ExportKind.SCRIPT) }
    var publishStatus by remember { mutableStateOf<String?>(null) }
    var publishing by remember { mutableStateOf(false) }
    var pendingFile by remember { mutableStateOf<String?>(null) }

    fun loadExample(file: String) =
        context.assets.open("luau/examples/$file.luau").bufferedReader().use { it.readText() }

    var code by remember {
        val text = initialCode ?: state.progress.draft("workspace") ?: loadExample("01_tower")
        mutableStateOf(TextFieldValue(text, TextRange(0)))
    }

    var playing by remember { mutableStateOf(false) }
    var hud by remember { mutableStateOf(Hud()) }

    fun run(play: Boolean) {
        if (running) {
            luau.stop()
            return
        }
        running = true
        playing = play
        output.clear()
        scene.clear()
        if (!play) tab = 1
        camera.follow = play
        if (play) {
            camera.distance = 22f
            camera.pitch = 0.35f
        }
        state.progress.markActiveToday()
        scope.launch {
            try {
                val mode = if (play) LuauNative.MODE_PLAY else LuauNative.MODE_3D
                luau.runWithHost(code.text, SceneHost(scene) { k, t -> output.add(k, t) }, mode)
            } catch (e: Throwable) {
                output.add(OutKind.ERROR, (e.message ?: e.toString()) + "\n")
            }
            output.finish()
            running = false
            playing = false
            camera.follow = false
            scene.character?.let { it.inputX = 0.0; it.inputZ = 0.0; it.jumpHeld = false }
        }
    }

    // health and alive state for the overlay
    LaunchedEffect(playing) {
        while (playing) {
            val c = scene.character
            hud = if (c == null) Hud() else Hud(true, c.alive, c.health, c.maxHealth)
            delay(100)
        }
        hud = Hud()
    }

    DisposableEffect(Unit) {
        onDispose { luau.stop() }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val data = pendingFile
        if (uri != null && data != null) {
            context.contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray()) }
            output.add(OutKind.INFO, "Saved. Open the file in Roblox Studio on a computer (File → Open from File).\n")
            tab = 1
        }
        pendingFile = null
    }

    fun buildPlace(kind: ExportKind): String =
        if (kind == ExportKind.SCRIPT) RbxlxWriter.withScript(code.text) else RbxlxWriter.snapshot(scene.snapshot())

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        TopBar("3D Workspace", onBack = { state.back() }) {
            Box {
                TextButton(onClick = { examplesMenu = true }) { Text("Examples") }
                DropdownMenu(expanded = examplesMenu, onDismissRequest = { examplesMenu = false }) {
                    for (ex in examples) {
                        DropdownMenuItem(text = { Text(ex.title) }, onClick = {
                            examplesMenu = false
                            if (running) luau.stop()
                            val text = loadExample(ex.file)
                            code = TextFieldValue(text, TextRange(0))
                            state.progress.saveDraft("workspace", text)
                            tab = 0
                        })
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Save as Roblox place file") }, onClick = { menu = false; exportDialog = "save" })
                    DropdownMenuItem(text = { Text("Publish to Roblox") }, onClick = { menu = false; publishStatus = null; exportDialog = "publish" })
                    DropdownMenuItem(text = { Text("Share place file") }, onClick = {
                        menu = false
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val file = File(dir, "CodrPlace.rbxlx").apply { writeText(buildPlace(ExportKind.SCRIPT)) }
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/octet-stream"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Share place file"))
                    })
                }
            }
        }

        if (!state.progress.isInstalled("luau")) {
            Column(Modifier.padding(16.dp)) { InstallBanner(state, "luau") }
            return@Column
        }

        // 3D view (takes the whole screen while playing)
        Box(
            Modifier
                .fillMaxWidth()
                .weight(if (playing) 1f else 0.48f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(8.dp))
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
            // gestures: one finger orbits, two fingers pan and pinch to zoom
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size == 1) {
                                    val d = pressed[0].positionChange()
                                    camera.orbit(d.x, d.y)
                                } else if (pressed.size >= 2) {
                                    camera.zoom(event.calculateZoom())
                                    val pan = event.calculatePan()
                                    camera.pan(pan.x, pan.y)
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            )
            if (playing) {
                PlayOverlay(scene, camera, hud, output, onStop = { luau.stop() })
            } else {
                IconButton(
                    onClick = { camera.reset() },
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(50)),
                ) { Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "Reset camera") }
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                    "drag to orbit · two fingers to move and zoom",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                )
            }
        }
        if (playing) return@Column

        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background, modifier = Modifier.padding(top = 4.dp)) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Script") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(if (running) "Output •" else "Output") })
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(0.52f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (tab == 0) {
                CodeEditor(
                    value = code,
                    onValueChange = {
                        code = it
                        state.progress.saveDraft("workspace", it.text)
                    },
                    language = "luau",
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 10,
                )
                SymbolBar(onInsert = { code = code.insert(it) }, modifier = Modifier.clip(RoundedCornerShape(6.dp)))
            } else {
                OutputPanel(output.lines, running, Modifier.fillMaxWidth(), placeholder = "Press Run. print() output shows here.")
            }
        }
    }

    exportDialog?.let { mode ->
        val settings = remember { RobloxSettings(context) }
        val target = remember(mode) { settings.load() }
        AlertDialog(
            onDismissRequest = { if (!publishing) exportDialog = null },
            title = { Text(if (mode == "save") "Save Roblox place file" else "Publish to Roblox") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportChoice(
                        selected = exportKind == ExportKind.SCRIPT,
                        title = "Your script",
                        body = "The script goes in ServerScriptService and builds everything when the game starts.",
                    ) { exportKind = ExportKind.SCRIPT }
                    ExportChoice(
                        selected = exportKind == ExportKind.SNAPSHOT,
                        title = "Snapshot of the 3D view",
                        body = "The parts you see right now, saved as plain parts. No script.",
                    ) { exportKind = ExportKind.SNAPSHOT }
                    Text(
                        "A baseplate and a SpawnLocation are added so players can join.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                    )
                    if (mode == "publish") {
                        if (!target.complete) {
                            Text(
                                "Set up your API key and game IDs first in Settings → Publish to Roblox.",
                                color = extra.warn,
                            )
                        } else {
                            Text(
                                "This replaces everything in place ${target.placeId}.",
                                color = extra.warn,
                                style = MaterialTheme.typography.bodyMedium,
                            )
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
                        saveLauncher.launch("CodrPlace.rbxlx")
                    }) { Text("Save") }
                } else if (!target.complete) {
                    TextButton(onClick = { exportDialog = null; state.go(Screen.Settings) }) { Text("Open settings") }
                } else {
                    TextButton(
                        enabled = !publishing,
                        onClick = {
                            publishing = true
                            publishStatus = "Publishing…"
                            val place = buildPlace(exportKind)
                            scope.launch {
                                publishStatus = when (val r = RobloxPublisher.publish(target, place)) {
                                    is RobloxPublisher.Result.Ok ->
                                        "Published" + (r.version?.let { " as version $it" } ?: "") + ". Open the game on Roblox to play it."
                                    is RobloxPublisher.Result.Failed -> r.message
                                }
                                publishing = false
                            }
                        },
                    ) { Text(if (publishing) "Publishing…" else "Publish") }
                }
            },
            dismissButton = {
                TextButton(enabled = !publishing, onClick = { exportDialog = null }) { Text("Close") }
            },
        )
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
private fun BoxScope.PlayOverlay(scene: Scene, camera: Camera, hud: Hud, output: OutputBuffer, onStop: () -> Unit) {
    // the last few output lines, so print() is visible while playing
    val recent = output.lines.takeLast(4)
    Column(Modifier.align(Alignment.TopStart).padding(10.dp).fillMaxWidth(0.62f)) {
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
    Button(
        onClick = onStop,
        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
    ) { Text("Stop") }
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
