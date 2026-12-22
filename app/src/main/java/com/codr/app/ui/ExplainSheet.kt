package com.codr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import com.codr.app.ai.ChatTurn
import com.codr.app.ai.Claude
import com.codr.app.data.Exercise
import com.codr.app.data.Question
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.launch

/** What the learner wants explained. */
sealed interface ExplainRequest {
    data class Quiz(val q: Question, val selected: Int?, val language: String, val lessonTitle: String) : ExplainRequest
    data class Exercise(val ex: com.codr.app.data.Exercise, val code: String, val output: String, val problems: List<String>, val language: String) : ExplainRequest
    data class Code(val code: String, val language: String, val context: String) : ExplainRequest
}

private fun firstQuestion(r: ExplainRequest): String = when (r) {
    is ExplainRequest.Quiz -> buildString {
        append("I'm doing a ${r.language} lesson called \"${r.lessonTitle}\". Here's a quiz question:\n\n")
        append(r.q.text).append("\n")
        r.q.code?.let { append("```${r.language}\n$it\n```\n") }
        r.q.options.forEachIndexed { i, o -> append("${'A' + i}. $o\n") }
        append("\nThe correct answer is ${'A' + r.q.answer}. ")
        if (r.selected != null && r.selected != r.q.answer) append("I picked ${'A' + r.selected}. Why is mine wrong and the other one right?")
        else append("I got it right but I'm not sure why. Can you explain?")
    }
    is ExplainRequest.Exercise -> buildString {
        append("I'm working on this ${r.language} exercise:\n\n")
        append(r.ex.prompt.joinToString("\n") { b -> (b as? com.codr.app.data.Block.Paragraph)?.text ?: "" }.trim()).append("\n\n")
        append("My code:\n```${r.language}\n${r.code}\n```\n")
        if (r.output.isNotBlank()) append("What it printed:\n```\n${r.output.take(2000)}\n```\n")
        r.ex.output?.let { append("Expected output:\n```\n$it\n```\n") }
        if (r.problems.isNotEmpty()) append("The checker said: ${r.problems.joinToString("; ")}\n")
        append(if (r.problems.isEmpty()) "It passed. Can you explain why my code works, line by line?" else "Can you explain what's wrong and how to think about fixing it? Give me a hint before the full answer.")
    }
    is ExplainRequest.Code -> "Can you explain how this ${r.language} code works, step by step? It's from a lesson about ${r.context}.\n```${r.language}\n${r.code}\n```"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplainSheet(state: AppState, request: ExplainRequest, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val turns = remember(request) { mutableStateListOf<ChatTurn>() }
    var streaming by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val hasKey = state.claudeSettings.hasKey

    fun ask(text: String) {
        turns.add(ChatTurn(true, text))
        streaming = ""
        error = null
        scope.launch {
            try {
                val answer = state.claude.reply(Claude.TUTOR, turns.toList()) { partial -> streaming = partial }
                turns.add(ChatTurn(false, answer))
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
                turns.removeAt(turns.lastIndex)
            }
            streaming = null
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mascot(Mood.THINKING, size = 64.dp)
                Spacer(Modifier.width(8.dp))
                Text("Let's look at why", style = MaterialTheme.typography.titleLarge)
            }

            // What's in the lesson, always available offline
            when (request) {
                is ExplainRequest.Quiz -> {
                    val q = request.q
                    Text(rich(q.text), style = MaterialTheme.typography.titleMedium)
                    q.code?.let { CodeBlock(it, request.language) }
                    Text("Correct answer", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    Text(rich(q.options[q.answer]), style = MaterialTheme.typography.bodyLarge, color = extra.success)
                    if (request.selected != null && request.selected != q.answer) {
                        Text("You picked", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        Text(rich(q.options[request.selected]), style = MaterialTheme.typography.bodyLarge, color = extra.error)
                    }
                    q.explain?.let { TipBox(it) }
                }
                is ExplainRequest.Exercise -> {
                    val ex = request.ex
                    ex.why?.let {
                        Text("Why the answer works", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        Text(rich(it), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (request.problems.isNotEmpty()) {
                        Text("What the checker noticed", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        for (p in request.problems) Text(rich(p), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("One way to solve it", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    CodeBlock(ex.solution, request.language)
                }
                is ExplainRequest.Code -> CodeBlock(request.code, request.language)
            }

            // Asking Claude for more
            Text("ASK BIT", style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            if (!hasKey) {
                Text(
                    "Bit can explain in more detail and answer follow-up questions using Claude. Add an Anthropic API key in Settings → Claude to turn this on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.muted,
                )
                TextButton(onClick = { onDismiss(); state.go(Screen.Settings) }) { Text("Open settings") }
            } else {
                for (t in turns.drop(1)) ChatBubble(t)
                if (turns.size <= 1 && streaming == null) {
                    // the first question is written for the learner, from the lesson
                    if (turns.isEmpty()) {
                        ChunkyButton(
                            text = "Explain it in more detail",
                            onClick = { ask(firstQuestion(request)) },
                            modifier = Modifier.fillMaxWidth(),
                            color = extra.teal,
                        )
                    }
                }
                streaming?.let { s ->
                    if (s.isEmpty()) Text("Bit is thinking…", color = extra.muted, style = MaterialTheme.typography.bodyMedium)
                    else ChatBubble(ChatTurn(false, s))
                }
                error?.let { Text(it, color = extra.error, style = MaterialTheme.typography.bodyMedium) }
                if (turns.size >= 2 && streaming == null) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("Ask a follow-up question") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ChunkyButton(
                        text = "Ask",
                        onClick = { if (input.isNotBlank()) { ask(input.trim()); input = "" } },
                        enabled = input.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        color = extra.teal,
                    )
                }
                Text(
                    "Answers come from ${state.claudeSettings.model.label} and can be wrong. Each question uses your Anthropic account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Shows Claude's reply, rendering ```code``` fences as code blocks. */
@Composable
fun ChatBubble(t: ChatTurn) {
    val bg = if (t.fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val parts = t.text.split("```")
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1) {
                val lang = part.substringBefore('\n').trim()
                CodeBlock(part.substringAfter('\n').trimEnd(), lang.ifEmpty { "luau" })
            } else if (part.isNotBlank()) {
                for (para in part.trim().split(Regex("\n\\s*\n"))) {
                    Text(rich(para.replace(Regex("^#+ ", RegexOption.MULTILINE), "")), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
