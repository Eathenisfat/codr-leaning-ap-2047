package com.codr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codr.app.data.Block
import com.codr.app.run.OutKind
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.Mono
import com.codr.app.ui.theme.NO_LIGATURES
import com.codr.app.ui.theme.extra

/** `inline code` and **bold** inside lesson text. */
@Composable
fun rich(text: String): AnnotatedString {
    val c = extra
    val codeBg = c.codeBg
    return remember(text, c) {
        buildAnnotatedString {
            val re = Regex("""`([^`]+)`|\*\*([^*]+)\*\*""")
            var last = 0
            for (m in re.findAll(text)) {
                append(text.substring(last, m.range.first))
                val code = m.groups[1]?.value
                if (code != null) {
                    pushStyle(SpanStyle(fontFamily = Mono, background = codeBg, fontSize = 14.sp, fontFeatureSettings = NO_LIGATURES))
                    append("\u2009$code\u2009")
                } else {
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                    append(m.groups[2]!!.value)
                }
                pop()
                last = m.range.last + 1
            }
            append(text.substring(last))
        }
    }
}

@Composable
fun BlockView(block: Block, language: String, onTryCode: ((String) -> Unit)? = null, onExplainCode: ((String) -> Unit)? = null, onOpen: ((String, String) -> Unit)? = null) {
    when (block) {
        is Block.Paragraph -> Text(rich(block.text), style = MaterialTheme.typography.bodyLarge)
        is Block.Heading -> Text(block.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
        is Block.Code -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WorldNote(block.world)
            CodeBlock(
            block.code, block.lang.ifBlank { language },
            if (block.open != null && onOpen != null) ({ onOpen(com.codr.app.project.LessonScripts.inWorld(block.world, it), block.open) }) else onTryCode?.takeIf { block.canTry }?.let { go -> { _: String -> go(block.full ?: block.code) } }, onExplainCode,
            tryLabel = if (block.open == null || onOpen == null) "Try it" else if (block.open == "play") "Play it" else "Run in 3D",
            )
        }
        is Block.Tip -> TipBox(block.text)
        is Block.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            block.items.forEachIndexed { i, item ->
                Row {
                    Text(
                        if (block.ordered) "${i + 1}." else "–",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extra.muted,
                        modifier = Modifier.width(22.dp),
                    )
                    Text(rich(item), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Which parts are in the Workspace before the code runs. */
@Composable
fun WorldNote(world: String?) {
    if (world == null) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val names by androidx.compose.runtime.produceState(emptyList<String>(), world) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.codr.app.project.Bake.names(context, world) }
    }
    if (names.isEmpty()) return
    val shown = names.take(8).joinToString(", ") { "`$it`" } + if (names.size > 8) " and ${names.size - 8} more" else ""
    Text(rich("In the Workspace: $shown"), style = MaterialTheme.typography.bodyMedium, color = extra.muted)
}

@Composable
fun TipBox(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Text(
            rich(text),
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
fun CodeBlock(code: String, language: String, onTry: ((String) -> Unit)? = null, onExplain: ((String) -> Unit)? = null, tryLabel: String = "Try it") {
    val c = extra
    val highlighted = remember(code, language, c) { highlight(code, language, c) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(c.codeBg)
    ) {
        SelectionContainer {
            Text(
                highlighted,
                style = CodeStyle,
                color = c.codeText,
                softWrap = false,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        if (onTry != null || onExplain != null) {
            Row(Modifier.align(Alignment.End)) {
                if (onExplain != null) Text(
                    "How does this work?",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onExplain(code) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
                if (onTry != null) Text(
                    tryLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onTry(code) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Keeps the indentation of the previous line when Enter is pressed, and indents after block openers. */
fun autoIndent(old: TextFieldValue, new: TextFieldValue, language: String): TextFieldValue {
    val inserted = new.text.length - old.text.length == 1 &&
        new.selection.collapsed && new.selection.start > 0 &&
        new.text[new.selection.start - 1] == '\n' &&
        new.text.removeRange(new.selection.start - 1, new.selection.start) == old.text
    if (!inserted) return new
    val pos = new.selection.start
    val lineStart = new.text.lastIndexOf('\n', pos - 2) + 1
    val prevLine = new.text.substring(lineStart, pos - 1)
    var indent = prevLine.takeWhile { it == ' ' || it == '\t' }
    val trimmed = prevLine.trimEnd()
    val opens = when (language) {
        "luau" -> Regex("""(\bthen|\bdo|\belse|\brepeat|\bfunction\s*[\w.:]*\s*\([^)]*\)|[{(])$""").containsMatchIn(trimmed) && !trimmed.endsWith("end")
        "python", "gdscript" -> trimmed.endsWith(":")
        "html" -> Regex("""<(?!/)(?!br|img|input|meta|link|hr)[a-zA-Z][^>]*[^/]?>$""").containsMatchIn(trimmed) || trimmed.endsWith("{")
        else -> trimmed.endsWith("{") || trimmed.endsWith("(") || trimmed.endsWith("[")
    }
    if (opens) indent += "    "
    val text = new.text.substring(0, pos) + indent + new.text.substring(pos)
    return TextFieldValue(text, TextRange(pos + indent.length))
}

fun TextFieldValue.insert(s: String): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val t = text.substring(0, start) + s + text.substring(end)
    return TextFieldValue(t, TextRange(start + s.length))
}

@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    language: String,
    modifier: Modifier = Modifier,
    minLines: Int = 6,
    readOnly: Boolean = false,
) {
    val c = extra
    val lines = value.text.count { it == '\n' } + 1
    val transformation = remember(language, c) { HighlightTransformation(language, c) }
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.codeBg)
            .heightIn(min = (minLines * 20 + 24).dp)
    ) {
        Text(
            (1..lines).joinToString("\n"),
            style = CodeStyle,
            color = c.comment.copy(alpha = 0.7f),
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 12.dp, bottom = 12.dp).width(if (lines >= 100) 30.dp else 20.dp),
        )
        BoxWithConstraints(Modifier.weight(1f)) {
            val minW = maxWidth
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                BasicTextField(
                    value = value,
                    onValueChange = { onValueChange(autoIndent(value, it, language)) },
                    textStyle = CodeStyle.copy(color = c.codeText),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = transformation,
                    readOnly = readOnly,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.None,
                    ),
                    modifier = Modifier
                        .defaultMinSize(minWidth = minW)
                        .padding(start = 6.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                )
            }
        }
    }
}

/** A row of symbols that are awkward to type on a phone keyboard. */
@Composable
fun SymbolBar(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val symbols = listOf("⇥" to "    ", "(" to "(", ")" to ")", "{" to "{", "}" to "}", "[" to "[", "]" to "]", "\"" to "\"", "'" to "'", "=" to "=", "." to ".", "," to ",", ":" to ":", ";" to ";", "<" to "<", ">" to ">", "+" to "+", "-" to "-", "*" to "*", "/" to "/", "#" to "#", "_" to "_", "`" to "`", "~" to "~", "%" to "%")
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((label, text) in symbols) {
            Box(
                Modifier
                    .size(width = 38.dp, height = 36.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onInsert(text) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = CodeStyle.copy(fontSize = 16.sp))
            }
        }
    }
}

data class OutLine(val kind: OutKind, val text: String)

/** Appends streamed output, splitting into lines and keeping the list a sensible size. */
class OutputBuffer {
    val lines = androidx.compose.runtime.mutableStateListOf<OutLine>()
    private val partial = StringBuilder()
    private var partialKind = OutKind.OUT

    @Synchronized
    fun add(kind: OutKind, text: String) {
        if (partial.isNotEmpty() && kind != partialKind) flushPartial()
        partialKind = kind
        partial.append(text)
        while (true) {
            val nl = partial.indexOf("\n")
            if (nl < 0) break
            push(OutLine(kind, partial.substring(0, nl)))
            partial.delete(0, nl + 1)
        }
    }

    @Synchronized
    fun finish() = flushPartial()

    private fun flushPartial() {
        if (partial.isNotEmpty()) {
            push(OutLine(partialKind, partial.toString()))
            partial.clear()
        }
    }

    private fun push(line: OutLine) {
        lines.add(line)
        if (lines.size > 1500) lines.removeRange(0, lines.size - 1500)
    }

    @Synchronized
    fun clear() {
        lines.clear()
        partial.clear()
    }

    /** All printed output (not errors or info), as the checker sees it. */
    fun printed(): String = lines.filter { it.kind == OutKind.OUT || it.kind == OutKind.WARN }.joinToString("\n") { it.text }
}

@Composable
fun OutputPanel(lines: List<OutLine>, running: Boolean, modifier: Modifier = Modifier, placeholder: String = "Output appears here") {
    val c = extra
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("OUTPUT", style = MaterialTheme.typography.labelSmall, color = c.muted)
                if (running) {
                    Spacer(Modifier.width(8.dp))
                    Text("running…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (lines.isEmpty() && !running) {
                Text(placeholder, style = CodeStyle, color = c.muted.copy(alpha = 0.7f))
            }
            SelectionContainer {
                Column {
                    for (line in lines) {
                        Text(
                            line.text.ifEmpty { " " },
                            style = CodeStyle,
                            color = when (line.kind) {
                                OutKind.OUT -> LocalContentColor.current
                                OutKind.WARN -> c.warn
                                OutKind.ERROR -> c.error
                                OutKind.INFO -> c.muted
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun LanguageDot(color: Color, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(2.dp)).background(color))
}
