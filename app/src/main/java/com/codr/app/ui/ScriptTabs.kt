package com.codr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.codr.app.project.LessonScripts
import com.codr.app.ui.theme.extra

/** Code being edited. Lesson code with several scripts is edited one script at a time; [text] is always all of it. */
class EditedCode(initial: String, startAt: Int = 0) {
    private class Part(val head: String?, code: String) {
        var value by mutableStateOf(TextFieldValue(code, TextRange(code.length)))
    }

    private val parts = mutableStateListOf<Part>()
    var current by mutableIntStateOf(0)

    init {
        set(initial)
        current = startAt.coerceIn(parts.indices)
    }

    val names: List<String> get() = parts.map { p -> p.head?.let(LessonScripts::title) ?: "Script" }
    val head: String? get() = parts[current].head
    val several: Boolean get() = parts.size > 1

    var value: TextFieldValue
        get() = parts[current].value
        set(v) { parts[current].value = v }

    val text: String get() = parts.joinToString("\n") { p -> (p.head?.let { it + "\n" } ?: "") + p.value.text }

    fun set(code: String) {
        parts.clear()
        parts += LessonScripts.pieces(code).map { (head, body) -> Part(head, body) }
        current = current.coerceIn(parts.indices)
    }
}

/** The editor, with a tab for each script when there are several. */
@Composable
fun EditedCodeView(code: EditedCode, language: String, minLines: Int, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (code.several) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                code.names.forEachIndexed { i, name ->
                    val on = i == code.current
                    Text(
                        name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (on) MaterialTheme.colorScheme.onSurface else extra.muted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (on) extra.codeBg else MaterialTheme.colorScheme.background)
                            .clickable { code.current = i }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
        code.head?.let(LessonScripts::describe)?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = extra.muted) }
        CodeEditor(
            value = code.value,
            onValueChange = {
                code.value = it
                onChange(code.text)
            },
            language = language,
            modifier = Modifier.fillMaxWidth(),
            minLines = minLines,
        )
        SymbolBar(
            onInsert = {
                code.value = code.value.insert(it)
                onChange(code.text)
            },
            modifier = Modifier.clip(RoundedCornerShape(6.dp)),
        )
    }
}
