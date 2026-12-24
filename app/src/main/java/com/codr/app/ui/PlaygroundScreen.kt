package com.codr.app.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
    "html" to "<style>\n  body { font-family: sans-serif; padding: 16px; }\n  h1 { color: #e0501f; }\n</style>\n<h1>Hello!</h1>\n<p>Edit me and press Preview.</p>\n",
)

/** Wraps a fragment in a full page with a phone-friendly viewport. */
fun wrapHtml(code: String): String =
    if (code.contains("<html", ignoreCase = true)) code
    else "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"></head><body>$code</body></html>"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreview(html: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = androidx.compose.ui.graphics.Color.White,
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    webViewClient = WebViewClient()
                }
            },
            update = { it.loadDataWithBaseURL("https://preview.codr.invalid/", wrapHtml(html), "text/html", "utf-8", null) },
        )
    }
}

@Composable
fun PlaygroundScreen(state: AppState, initialLanguage: String?, initialCode: String?) {
    val runnable = state.courses.index.filter { it.runnable }
    var language by rememberSaveable { mutableStateOf(initialLanguage ?: state.progress.recent.firstOrNull { r -> runnable.any { it.language == r } } ?: "luau") }
    val draftKey = "play_$language"
    val code = remember(language) {
        val text = if (language == initialLanguage && initialCode != null) initialCode
        else state.progress.draft(draftKey) ?: starterCode[language] ?: ""
        EditedCode(text)
    }
    var input by rememberSaveable { mutableStateOf("") }
    var showInput by rememberSaveable { mutableStateOf(false) }
    val output = remember(language) { OutputBuffer() }
    var running by remember { mutableStateOf(false) }
    var preview by remember(language) { mutableStateOf<String?>(null) }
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
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EditedCodeView(code, language, minLines = 14) { state.progress.saveDraft(draftKey, it) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val runner = state.runners.forLanguage(language)
                Button(onClick = {
                    if (language == "html") {
                        preview = code.text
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
                if (language in readsInput) {
                    OutlinedButton(onClick = { showInput = !showInput }) { Text(if (showInput) "Hide input" else "Input") }
                }
                if (runner is com.codr.app.run.StepRunner && !code.several && code.head == null) {
                    OutlinedButton(enabled = !running, onClick = { state.go(Screen.Steps(language, code.text, input)) }) { Text("Steps") }
                }
                if (language == "luau") {
                    OutlinedButton(onClick = { state.go(Screen.Workspace(code = code.text)) }) { Text("Open in 3D") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    val s = starterCode[language] ?: ""
                    code.set(s)
                    state.progress.saveDraft(draftKey, s)
                    output.clear()
                }) { Text("Reset") }
            }
            if (showInput && language in readsInput) {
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
                preview?.let { HtmlPreview(it, Modifier.fillMaxWidth().height(380.dp)) }
                    ?: Text("Press Preview to see your page.", color = extra.muted)
            } else {
                OutputPanel(output.lines, running, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
