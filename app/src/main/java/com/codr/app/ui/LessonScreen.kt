package com.codr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import com.codr.app.data.Exercise
import com.codr.app.data.Question
import com.codr.app.project.LessonScripts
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

private const val CHECK = "local function check(c, m) if not c then print('\\1' .. (m or '')) coroutine.yield() end end "

/** The learner's code with the exercise's check attached. Same as tools/build_content.py. */
fun checkedCode(ex: Exercise, code: String, language: String = "luau"): String {
    if (ex.check == null && ex.run == null) return code
    if (language == "cpp") return code + "\n#line 1 \"check\"\n" +
        "static void check(bool ok, const char* why) { if (!ok) { std::printf(\"\\1%s\\n\", why); std::fflush(stdout); std::_Exit(0); } }\n" +
        "extern \"C\" void codr_check() {\n${ex.check}\nstd::printf(\"\\1ok\\n\"); }\n"
    if (language == "java") return code + "\nclass CodrCheck {\nstatic class Stop extends RuntimeException {}\n" +
        "static void check(boolean ok, String why) { if (!ok) { System.out.println(\"\\1\" + why); throw new Stop(); } }\n" +
        "static void run() throws Throwable {\n${ex.check}\nSystem.out.println(\"\\1ok\"); } }\n"
    if (language == "csharp") return code + "\nstatic class CodrCheck {\nclass Stop : System.Exception;\n" +
        "static void check(bool ok, string why) { if (!ok) { System.Console.WriteLine(\"\\u0001\" + why); throw new Stop(); } }\n" +
        "public static void Run() {\n${ex.check}\nSystem.Console.WriteLine(\"\\u0001ok\"); } }\n"
    if (language == "python") return code + "\n\ndef check(ok, why):\n    if not ok:\n        print(\"\\1\" + why)\n        raise SystemExit\n" + ex.check + "\nprint(\"\\1ok\")\n"
    if (language == "javascript") return code + "\n;(async () => { const check = (ok, why) => { if (!ok) { console.log(\"\\x01\" + why); throw 0; } };" +
        " const wait = (ms) => new Promise((r) => setTimeout(r, ms));\n${ex.check}\n;console.log(\"\\x01ok\"); })();"
    val check = CHECK + (ex.check ?: "") + " print('\\1ok')"
    // without a check nothing says when a game is done, so: after two seconds
    val after = ex.after ?: if (ex.check == null) 2 else null
    return when {
        LessonScripts.several(code) -> "$code\n--== Check\ntask.wait(${after ?: 1}) $check"
        after != null -> "task.delay($after, function() $check end) $code"
        else -> "$code\ndo $check end"
    }
}

@Composable
fun LessonScreen(state: AppState, language: String, lessonId: String) {
    val course = state.courses.course(language)
    val index = course.lessons.indexOfFirst { it.id == lessonId }
    val lesson = course.lessons[index]
    val info = course.info
    val canRun = info.runnable

    LaunchedEffect(lessonId) { state.progress.setLastLesson(language, lessonId) }
    // the compiled languages take a while to get going, so that starts while the lesson is being read
    if (canRun) LaunchedEffect(language) { runCatching { state.runners.forLanguage(language)?.warmUp() } }

    // picks up where the learner left off (answers and a passed exercise are saved as they happen)
    val saved = remember(lessonId) { state.progress.lessonState(lessonId) }
    var exercisePassed by remember(lessonId) { mutableStateOf(lesson.exercise == null || state.progress.isDone(lessonId) || saved.second) }
    val answers = remember(lessonId) { mutableStateMapOf<Int, Int>().apply { putAll(saved.first) } }
    var exerciseFails by remember(lessonId) { mutableIntStateOf(0) }
    var explaining by remember(lessonId) { mutableStateOf<ExplainRequest?>(null) }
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
                Pill(if (lesson.unit >= 0) course.units[lesson.unit].title else lesson.level.label, extra.muted)
                if (alreadyDone) {
                    Spacer(Modifier.width(8.dp))
                    Pill("done", extra.success)
                }
            }
            Text(lesson.title, style = MaterialTheme.typography.headlineSmall)

            val tryCode: ((String) -> Unit)? = if (canRun) { code -> state.go(Screen.Playground(language, code)) } else null
            val tryPage: ((String) -> Unit) = { code -> state.go(Screen.Playground("html", code)) }
            for (block in lesson.body) BlockView(block, language, if (block is com.codr.app.data.Block.Code && block.lang == "html") tryPage else tryCode, onExplainCode = if (!state.claudeSettings.hasKey) null else { c -> // only Bit can explain these
                explaining = ExplainRequest.Code(c, language, lesson.title)
            }, onOpen = { code, how -> state.go(Screen.Workspace(code = code, start = if (how == "play") "play" else "run", title = lesson.title)) })

            lesson.exercise?.let { ex ->
                Spacer(Modifier.height(8.dp))
                SectionHeader("Your turn")
                if (exercisePassed && saved.second) {
                    Text("You already passed this exercise. You can try it again below.", color = extra.success, style = MaterialTheme.typography.bodyMedium)
                }
                ExerciseView(state, language, lessonId, ex, onFail = { exerciseFails++ }) { exercisePassed = true; persist() }
            }

            if (lesson.quiz.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SectionHeader("Quick check")
                lesson.quiz.forEachIndexed { i, q ->
                    QuestionView(q, language, answers[i], onExplain = { explaining = ExplainRequest.Quiz(q, answers[i], language, lesson.title) }) {
                        answers[i] = it
                        persist()
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            val canFinish = exercisePassed && quizDone
            val next = course.lessons.getOrNull(index + 1)
            ChunkyButton(
                text = when {
                    !exercisePassed -> "Pass the exercise first"
                    !quizDone -> "Answer the questions first"
                    else -> "Finish lesson"
                },
                onClick = {
                    // XP: 15 for a new lesson, +5 if everything was right first time; 5 for a review
                    val right = lesson.quiz.withIndex().count { (i, q) -> answers[i] == q.answer }
                    val items = lesson.quiz.size + (if (lesson.exercise != null) 1 else 0)
                    val exerciseRight = if (lesson.exercise != null && exerciseFails == 0) 1 else 0
                    val accuracy = if (items == 0) 100 else ((right + exerciseRight) * 100 / items)
                    val xp = if (alreadyDone) 5 else 15 + if (accuracy == 100) 5 else 0
                    if (!alreadyDone) state.progress.remember(lesson.reviewItems.associate { k ->
                        val part = k.substringAfterLast('/')
                        "$language/$k" to if (part == "x") exerciseFails == 0 else answers[part.drop(1).toInt()] == lesson.quiz[part.drop(1).toInt()].answer
                    })
                    state.progress.complete(lessonId, language)
                    state.progress.addXp(xp)
                    state.replace(Screen.LessonDone(language, lessonId, xp, accuracy, next?.id))
                },
                enabled = canFinish,
                modifier = Modifier.fillMaxWidth(),
            )
            if (alreadyDone && next != null) {
                TextButton(onClick = { state.replace(Screen.Lesson(language, next.id)) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Skip to next lesson")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    explaining?.let { ExplainSheet(state, it, onDismiss = { explaining = null }) }
}

@Composable
fun SectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}

@Composable
fun ExerciseView(state: AppState, course: String, lessonId: String, ex: Exercise, onFail: () -> Unit, onPass: () -> Unit) {
    val language = if (ex.run == "page") "html" else course // JavaScript in a web page
    val draftKey = "ex_$lessonId"
    val todo = remember(lessonId) { LessonScripts.changed(ex.starter, ex.solution) }
    val code = remember(lessonId) { EditedCode(state.progress.draft(draftKey) ?: ex.starter, todo.firstOrNull() ?: 0) }
    val output = remember(lessonId) { OutputBuffer() }
    var running by remember { mutableStateOf(false) }
    var result by remember(lessonId) { mutableStateOf<CheckResult?>(null) }
    var fails by remember(lessonId) { mutableIntStateOf(0) }
    var showHint by remember(lessonId) { mutableStateOf(false) }
    var showSolution by remember(lessonId) { mutableStateOf(false) }
    var preview by remember(lessonId) { mutableStateOf<Page?>(null) }
    val scope = rememberCoroutineScope()
    val runner = state.runners.forLanguage(language)

    for (block in ex.prompt) BlockView(block, language)
    WorldNote(ex.world)
    if (ex.input != null) {
        Text("When it runs, this gets typed in:", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
        CodeBlock(ex.input, "text")
    }

    EditedCodeView(code, language, minLines = 6) { state.progress.saveDraft(draftKey, it) }

    fun finished(r: CheckResult) {
        result = r
        if (r.passed) {
            onPass()
            state.progress.markActiveToday()
        } else { fails++; onFail() }
    }

    fun run(check: Boolean) {
        if (language == "html") {
            output.clear()
            val text = code.text
            preview = Page(text, if (check) ex.check else null)
            if (check && ex.check == null) finished(checkExercise(ex, text, "", true))
            return
        }
        if (runner == null || running) return
        running = true
        output.clear()
        var mark: String? = null
        scope.launch {
            val ok = try {
                val sink = { kind: com.codr.app.run.OutKind, text: String ->
                    // the check says it's done with a line starting \u0001; nothing after that matters
                    if (mark == null) {
                        val at = text.indexOf('\u0001')
                        if (at != 0) output.add(kind, if (at < 0) text else text.take(at))
                        if (at >= 0) { mark = text.drop(at + 1).trim(); runner.stop() }
                    }
                }
                val whole = LessonScripts.inWorld(ex.world, if (check) checkedCode(ex, code.text, language) else code.text)
                if (runner is com.codr.app.run.LuauRunner && (ex.run != null || check && ex.check != null)) {
                    com.codr.app.workspace.runExercise(runner, state, whole, ex.run, sink) || mark != null
                } else if (check && ex.play != null) {
                    runner.check(whole, ex.input.orEmpty(), ex.play, sink) || mark != null
                } else runner.run(whole, ex.input.orEmpty(), sink) || mark != null
            } catch (e: Throwable) {
                output.add(com.codr.app.run.OutKind.ERROR, (e.message ?: e.toString()) + "\n")
                false
            }
            output.finish()
            running = false
            if (check) {
                var r = checkExercise(ex, code.text, output.printed(), ok)
                if ((ex.check != null || ex.run != null || ex.play != null) && ok && mark != "ok") {
                    r = CheckResult(false, r.problems + (mark ?: "Your code didn't get to the end, so it couldn't be checked. Is something waiting for ever?"))
                }
                finished(r)
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ChunkyButton(
            text = if (running) "Stop" else if (language == "html") "Preview" else "Run",
            onClick = { if (running) runner?.stop() else run(false) },
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(110.dp),
            height = 46.dp,
        )
        ChunkyButton(text = "Check", onClick = { run(true) }, enabled = !running, modifier = Modifier.width(120.dp), height = 46.dp, color = extra.success)
    }
    Row {
        if (ex.run != null && ex.run != "page") TextButton(onClick = {
            state.go(Screen.Workspace(code = LessonScripts.inWorld(ex.world, code.text), start = if (ex.run == "play") "play" else "run", title = "Exercise"))
        }) { Text("See it") }
        if (runner is com.codr.app.run.StepRunner && ex.run == null && ex.play == null && ex.world == null && !code.several && code.head == null) {
            TextButton(enabled = !running, onClick = { state.go(Screen.Steps(language, code.text, ex.input.orEmpty())) }) { Text("Step through") }
        }
        TextButton(onClick = {
            code.set(ex.starter)
            state.progress.saveDraft(draftKey, ex.starter)
        }) { Text("Reset") }
    }

    if (language == "html") {
        preview?.let { page ->
            HtmlPreview(page, Modifier.fillMaxWidth().height(300.dp), onChecked = { mark ->
                if (page === preview && page.check != null) {
                    val r = checkExercise(ex, page.html, "", true)
                    finished(if (mark == "ok") r else CheckResult(false, r.problems + mark))
                }
            }) { k, t -> output.add(k, t + "\n") }
        }
        if (output.lines.isNotEmpty()) OutputPanel(output.lines, false, Modifier.fillMaxWidth())
    } else {
        OutputPanel(output.lines, running, Modifier.fillMaxWidth())
    }

    var explain by remember(lessonId) { mutableStateOf(false) }
    result?.let { r ->
        FeedbackBanner(
            right = r.passed,
            title = if (r.passed) "Correct. Nice work!" else "Not yet",
            onExplain = { explain = true },
        ) {
            for (msg in r.problems) Text(rich(msg), style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (explain) {
        ExplainSheet(
            state,
            ExplainRequest.Exercise(ex, code.text, output.lines.joinToString("\n") { it.text }, result?.problems ?: emptyList(), language),
            onDismiss = { explain = false },
        )
    }

    Row {
        if (ex.hint != null) TextButton(onClick = { showHint = !showHint }) { Text(if (showHint) "Hide hint" else "Hint") }
        if (fails >= 2 || showSolution) {
            TextButton(onClick = { showSolution = !showSolution }) { Text(if (showSolution) "Hide solution" else "Show solution") }
        }
    }
    if (showHint && ex.hint != null) TipBox(ex.hint)
    if (showSolution) {
        // of several scripts, only the ones that had something missing
        val parts = remember(lessonId) { LessonScripts.pieces(ex.solution) }
        for (i in todo.ifEmpty { parts.indices.toList() }) {
            val (head, body) = parts[i]
            if (head != null) Text(LessonScripts.title(head), style = MaterialTheme.typography.labelLarge)
            CodeBlock(body, language)
        }
        TextButton(onClick = {
            code.set(ex.solution)
            state.progress.saveDraft(draftKey, ex.solution)
        }) { Text("Copy into editor") }
    }
}

@Composable
fun QuestionView(q: Question, language: String, selected: Int?, onExplain: (() -> Unit)? = null, onSelect: (Int) -> Unit) {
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
            ChunkyCard(
                modifier = Modifier.fillMaxWidth(),
                color = when {
                    answered && isRight -> c.success.copy(alpha = 0.12f)
                    answered && i == selected -> c.error.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surface
                },
                edge = border,
                onClick = if (answered) null else ({ onSelect(i) }),
            ) {
                Text(
                    rich(opt),
                    style = if (opt.startsWith("<") || opt.contains("(") && !opt.contains(" ")) CodeStyle else MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
        if (selected != null) {
            val right = selected == q.answer
            FeedbackBanner(right = right, title = if (right) "Correct!" else "Not quite", onExplain = onExplain) {
                q.explain?.let { Text(rich(it), style = MaterialTheme.typography.bodyMedium) }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Green or red feedback with Bit's reaction and an Explain button. */
@Composable
fun FeedbackBanner(right: Boolean, title: String, onExplain: (() -> Unit)?, body: @Composable () -> Unit) {
    val color = if (right) extra.success else extra.error
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.13f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mascot(if (right) Mood.HAPPY else Mood.SAD, size = 56.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            body()
            if (onExplain != null) {
                Text(
                    "Explain why",
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onExplain).padding(vertical = 4.dp),
                )
            }
        }
    }
}
