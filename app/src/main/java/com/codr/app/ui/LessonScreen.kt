package com.codr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.codr.app.data.Exercise
import com.codr.app.data.Question
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.launch

data class CheckResult(val passed: Boolean, val problems: List<String>)

private fun norm(s: String) = s.replace("\r", "").trim('\n').lines().joinToString("\n") { it.trimEnd() }.trim()

/** Same rules as tools/build_content.py, so verified solutions always pass here. */
fun checkExercise(ex: Exercise, code: String, printed: String, ranOk: Boolean): CheckResult {
    val problems = mutableListOf<String>()
    if (!ranOk) problems += "Your code stopped with an error. Fix that first (see the red text in the output)."
    ex.output?.let { want ->
        if (ranOk && norm(printed) != norm(want)) {
            problems += if (norm(printed).isEmpty()) "Nothing was printed. Expected:\n$want"
            else "The output isn't quite right. Expected:\n${want.trim()}"
        }
    }
    ex.contains?.let { want ->
        for (line in norm(want).lines()) if (line !in printed) problems += "The output should include: $line"
    }
    for (r in ex.require) if (!r.regex.containsMatchIn(code)) problems += r.message
    return CheckResult(problems.isEmpty(), problems)
}

@Composable
fun LessonScreen(state: AppState, language: String, lessonId: String) {
    val course = state.courses.course(language)
    val index = course.lessons.indexOfFirst { it.id == lessonId }
    val lesson = course.lessons[index]
    val info = course.info
    val installed = state.progress.isInstalled(language)
    val canRun = info.runnable && installed

    LaunchedEffect(lessonId) { state.progress.setLastLesson(language, lessonId) }

    // picks up where the learner left off (answers and a passed exercise are saved as they happen)
    val saved = remember(lessonId) { state.progress.lessonState(lessonId) }
    var exercisePassed by remember(lessonId) { mutableStateOf(lesson.exercise == null || state.progress.isDone(lessonId) || saved.second) }
    val answers = remember(lessonId) { mutableStateMapOf<Int, Int>().apply { putAll(saved.first) } }
    fun persist() {
        if (!state.progress.isDone(lessonId)) state.progress.saveLessonState(lessonId, answers.toMap(), exercisePassed)
    }
    val quizDone = answers.size == lesson.quiz.size
    val alreadyDone = state.progress.isDone(lessonId)
    val scroll = rememberScrollState()

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        TopBar("${info.name} · ${index + 1} of ${course.lessons.size}", onBack = { state.back() })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(lesson.level.label, extra.muted)
                if (alreadyDone) {
                    Spacer(Modifier.width(8.dp))
                    Pill("done", extra.success)
                }
            }
            Text(lesson.title, style = MaterialTheme.typography.headlineSmall)

            val tryCode: ((String) -> Unit)? = if (canRun) { code -> state.go(Screen.Playground(language, code)) } else null
            for (block in lesson.body) BlockView(block, language, tryCode)

            lesson.exercise?.let { ex ->
                Spacer(Modifier.height(8.dp))
                SectionHeader("Your turn")
                if (!installed && info.runnable) {
                    for (block in ex.prompt) BlockView(block, language)
                    InstallBanner(state, language)
                } else {
                    if (exercisePassed && saved.second) {
                        Text("You already passed this exercise. You can try it again below.", color = extra.success, style = MaterialTheme.typography.bodyMedium)
                    }
                    ExerciseView(state, language, lessonId, ex) { exercisePassed = true; persist() }
                }
            }

            if (lesson.quiz.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SectionHeader("Quick check")
                lesson.quiz.forEachIndexed { i, q ->
                    QuestionView(q, language, answers[i]) { answers[i] = it; persist() }
                }
            }

            Spacer(Modifier.height(8.dp))
            val canFinish = exercisePassed && quizDone
            val next = course.lessons.getOrNull(index + 1)
            Button(
                onClick = {
                    state.progress.complete(lessonId, language)
                    if (next != null) state.replace(Screen.Lesson(language, next.id)) else state.back()
                },
                enabled = canFinish,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(
                    when {
                        !exercisePassed -> "Pass the exercise to continue"
                        !quizDone -> "Answer the questions to continue"
                        next != null -> "Finish · next: ${next.title}"
                        else -> "Finish course"
                    },
                    maxLines = 1,
                )
            }
            if (alreadyDone && next != null) {
                TextButton(onClick = { state.replace(Screen.Lesson(language, next.id)) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Skip to next lesson")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun ExerciseView(state: AppState, language: String, lessonId: String, ex: Exercise, onPass: () -> Unit) {
    val draftKey = "ex_$lessonId"
    var code by remember(lessonId) {
        val start = state.progress.draft(draftKey) ?: ex.starter
        mutableStateOf(TextFieldValue(start, TextRange(start.length)))
    }
    val output = remember(lessonId) { OutputBuffer() }
    var running by remember { mutableStateOf(false) }
    var result by remember(lessonId) { mutableStateOf<CheckResult?>(null) }
    var fails by remember(lessonId) { mutableIntStateOf(0) }
    var showHint by remember(lessonId) { mutableStateOf(false) }
    var showSolution by remember(lessonId) { mutableStateOf(false) }
    var previewHtml by remember(lessonId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val runner = state.runners.forLanguage(language)

    for (block in ex.prompt) BlockView(block, language)

    CodeEditor(
        value = code,
        onValueChange = {
            code = it
            state.progress.saveDraft(draftKey, it.text)
        },
        language = language,
        modifier = Modifier.fillMaxWidth(),
        minLines = 6,
    )
    SymbolBar(onInsert = { code = code.insert(it) }, modifier = Modifier.clip(RoundedCornerShape(6.dp)))

    fun run(check: Boolean) {
        if (language == "html") {
            previewHtml = code.text
            if (check) {
                val r = checkExercise(ex, code.text, "", true)
                result = r
                if (r.passed) {
                    onPass(); state.progress.markActiveToday()
                } else fails++
            }
            return
        }
        if (runner == null || running) return
        running = true
        output.clear()
        scope.launch {
            val ok = try {
                runner.run(code.text, "") { kind, text -> output.add(kind, text) }
            } catch (e: Throwable) {
                output.add(com.codr.app.run.OutKind.ERROR, (e.message ?: e.toString()) + "\n")
                false
            }
            output.finish()
            running = false
            if (check) {
                val r = checkExercise(ex, code.text, output.printed(), ok)
                result = r
                if (r.passed) {
                    onPass()
                    state.progress.markActiveToday()
                } else fails++
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { if (running) runner?.stop() else run(false) }) {
            Text(if (running) "Stop" else if (language == "html") "Preview" else "Run")
        }
        Button(onClick = { run(true) }, enabled = !running) { Text("Check") }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = {
            code = TextFieldValue(ex.starter, TextRange(ex.starter.length))
            state.progress.saveDraft(draftKey, ex.starter)
        }) { Text("Reset") }
    }

    if (language == "html") {
        previewHtml?.let { HtmlPreview(it, Modifier.fillMaxWidth().height(260.dp)) }
    } else {
        OutputPanel(output.lines, running, Modifier.fillMaxWidth())
    }

    result?.let { r ->
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = (if (r.passed) extra.success else extra.error).copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (r.passed) "Correct. Nice work." else "Not yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (r.passed) extra.success else extra.error,
                )
                for (msg in r.problems) Text(rich(msg), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    Row {
        if (ex.hint != null) TextButton(onClick = { showHint = !showHint }) { Text(if (showHint) "Hide hint" else "Hint") }
        if (fails >= 2 || showSolution) {
            TextButton(onClick = { showSolution = !showSolution }) { Text(if (showSolution) "Hide solution" else "Show solution") }
        }
    }
    if (showHint && ex.hint != null) TipBox(ex.hint)
    if (showSolution) {
        CodeBlock(ex.solution, language)
        TextButton(onClick = {
            code = TextFieldValue(ex.solution, TextRange(ex.solution.length))
            state.progress.saveDraft(draftKey, ex.solution)
        }) { Text("Copy into editor") }
    }
}

@Composable
fun QuestionView(q: Question, language: String, selected: Int?, onSelect: (Int) -> Unit) {
    val c = extra
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(rich(q.text), style = MaterialTheme.typography.titleMedium)
        q.code?.let { CodeBlock(it, language) }
        q.options.forEachIndexed { i, opt ->
            val answered = selected != null
            val isRight = i == q.answer
            val border = when {
                answered && isRight -> c.success
                answered && i == selected -> c.error
                else -> MaterialTheme.colorScheme.outline
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    answered && isRight -> c.success.copy(alpha = 0.1f)
                    answered && i == selected -> c.error.copy(alpha = 0.1f)
                    else -> MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(if (answered && (isRight || i == selected)) 1.5.dp else 1.dp, border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !answered) { onSelect(i) },
            ) {
                Text(
                    rich(opt),
                    style = if (opt.startsWith("<") || opt.contains("(") && !opt.contains(" ")) CodeStyle else MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
        if (selected != null) {
            val right = selected == q.answer
            Text(
                (if (right) "Right. " else "Not quite. ") + (q.explain ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = if (right) c.success else c.error,
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}
