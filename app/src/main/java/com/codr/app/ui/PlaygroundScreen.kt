package com.codr.app.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.codr.app.run.OutKind
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.extra
import com.codr.app.ui.theme.languageColor
import kotlinx.coroutines.launch

private val readsInput = setOf("python", "cpp", "java", "csharp")

private val starterCode = mapOf(
    "luau" to "-- Luau playground\nlocal part = Instance.new(\"Part\")\npart.Name = \"MyPart\"\npart.Parent = workspace\nprint(part:GetFullName())\n",
    "python" to "# Python playground\nnames = [\"Ada\", \"Linus\", \"Grace\"]\nfor name in names:\n    print(f\"Hello, {name}!\")\n",
    "javascript" to "// JavaScript playground\nconst nums = [3, 1, 2];\nconsole.log(nums.sort());\n",
    "cpp" to "// C++ playground\n#include <iostream>\n#include <vector>\n\nint main() {\n    std::vector<int> scores = {3, 9, 4};\n    int total = 0;\n    for (int s : scores) total += s;\n    std::cout << \"Total: \" << total << \"\\n\";\n}\n",
    "java" to "// Java playground\nimport java.util.*;\n\npublic class Main {\n    public static void main(String[] args) {\n        List<Integer> scores = List.of(3, 9, 4);\n        int total = 0;\n        for (int s : scores) total += s;\n        System.out.println(\"Total: \" + total);\n    }\n}\n",
    "csharp" to "// C# playground\nint[] scores = [3, 9, 4];\nint total = 0;\nforeach (int s in scores) total += s;\nConsole.WriteLine($\"Total: {total}\");\n",
    "gdscript" to "#== player.gd\nextends CharacterBody2D\n\nconst SPEED = 300\n\nfunc _physics_process(_delta):\n    velocity = Input.get_vector(\"left\", \"right\", \"up\", \"down\") * SPEED\n    move_and_slide()\n" +
        "#== main.tscn\nMain: Node2D\n  Grass: ColorRect  size=Vector2(1152, 648) color=seagreen\n  Player: CharacterBody2D (player.gd)  position=Vector2(576, 324)\n    Sprite2D  texture=hero.png hframes=4 scale=Vector2(6, 6)\n    CollisionShape2D  shape=RectangleShape2D(size=Vector2(60, 90))\n" +
        "  Crate: StaticBody2D  position=Vector2(850, 324)\n    Sprite2D  texture=crate.png scale=Vector2(6, 6)\n    CollisionShape2D  shape=RectangleShape2D(size=Vector2(96, 96))\n",
    "html" to "<style>\n  body { font-family: sans-serif; padding: 16px; }\n  h1 { color: #e0501f; }\n</style>\n<h1>Hello!</h1>\n<p>Edit me and press Preview.</p>\n",
)

@Composable
fun PlaygroundScreen(state: AppState, initialLanguage: String?, initialCode: String?) {
    val runnable = state.courses.index.filter { it.runnable }
    var language by rememberSaveable { mutableStateOf(initialLanguage ?: state.progress.recent.firstOrNull { r -> runnable.any { it.language == r } } ?: "luau") }
    // a text program, or a game with raylib: each language keeps a draft of both
    val canGame = language in state.courses.games
    var wantsGame by rememberSaveable { mutableStateOf(initialCode != null && com.codr.app.run.isGame(initialCode)) }
    val game = canGame && wantsGame
    val fresh = (if (game) state.courses.games[language] else starterCode[language]) ?: ""
    val draftKey = if (game) "play_${language}_game" else "play_$language"
    val code = remember(language, game) {
        val text = if (language == initialLanguage && initialCode != null && com.codr.app.run.isGame(initialCode) == game) initialCode
        else state.progress.draft(draftKey) ?: fresh
        EditedCode(text)
    }
    var input by rememberSaveable { mutableStateOf("") }
    var showInput by rememberSaveable { mutableStateOf(false) }
    val output = remember(language) { OutputBuffer() }
    var running by remember { mutableStateOf(false) }
    var preview by remember(language) { mutableStateOf<Page?>(null) }
    val scope = rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(language) { runCatching { state.runners.forLanguage(language)?.warmUp() } }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        TopBar("Playground", onBack = { state.back() })
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (info in runnable) {
                FilterChip(
                    selected = info.language == language,
                    onClick = { if (!running) language = info.language },
                    label = { Text(info.name) },
                    leadingIcon = { LanguageDot(languageColor(info.language), 8) },
                )
            }
        }
        // the two game engines, side by side
        val godot = language == "gdscript"
        var lastText by rememberSaveable { mutableStateOf("python") }
        if (canGame) lastText = language
        if (canGame || godot) Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            fun pick(to: String, asGame: Boolean) { if (!running) { language = to; wantsGame = asGame } }
            FilterChip(selected = !game && !godot, onClick = { pick(lastText, false) }, label = { Text("Text program") })
            FilterChip(selected = game, onClick = { pick(lastText, true) }, label = { Text("Game with raylib") })
            FilterChip(selected = godot, onClick = { pick("gdscript", false) }, label = { Text("Game with Godot") })
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EditedCodeView(code, language, minLines = 14) { state.progress.saveDraft(draftKey, it) }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val runner = state.runners.forLanguage(language)
                Button(onClick = {
                    if (language == "html") {
                        output.clear()
                        preview = Page(code.text)
                        state.progress.markActiveToday()
                        return@Button
                    }
                    if (running) {
                        runner?.stop(); return@Button
                    }
                    running = true
                    output.clear()
                    scope.launch {
                        try {
                            runner?.run(code.text, input) { k, t -> output.add(k, t) }
                        } catch (e: Throwable) {
                            output.add(OutKind.ERROR, (e.message ?: e.toString()) + "\n")
                        }
                        output.finish()
                        running = false
                    }
                }) { Text(if (language == "html") "Preview" else if (running) "Stop" else "Run") }
                if (language in readsInput && !game) {
                    OutlinedButton(onClick = { showInput = !showInput }) { Text(if (showInput) "Hide input" else "Input") }
                }
                if (runner is com.codr.app.run.StepRunner && !code.several && code.head == null && !com.codr.app.run.isGame(code.text)) {
                    OutlinedButton(enabled = !running, onClick = { state.go(Screen.Steps(language, code.text, input)) }) { Text("Steps") }
                }
                if (language == "luau") {
                    OutlinedButton(onClick = { state.go(Screen.Workspace(code = code.text)) }) { Text("Open in 3D") }
                }
                TextButton(onClick = {
                    code.set(fresh)
                    state.progress.saveDraft(draftKey, fresh)
                    output.clear()
                }) { Text("Reset") }
            }
            if (showInput && language in readsInput && !game) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(if (language == "python") "Input, one line per input() call" else "Input the program reads") },
                    textStyle = CodeStyle,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }
            if (language == "html") {
                preview?.let { HtmlPreview(it, Modifier.fillMaxWidth().height(380.dp)) { k, t -> output.add(k, t + "\n") } }
                    ?: Text("Press Preview to see your page.", color = extra.muted)
                if (output.lines.isNotEmpty()) OutputPanel(output.lines, false, Modifier.fillMaxWidth())
            } else {
                OutputPanel(output.lines, running, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
