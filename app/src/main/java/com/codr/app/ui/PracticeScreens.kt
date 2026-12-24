package com.codr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.codr.app.data.Course
import com.codr.app.data.Lesson
import com.codr.app.data.Review
import com.codr.app.ui.theme.extra

// Bug hunts, reviewing and the map of what you know.

@Composable
fun SmallCard(title: String, about: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ChunkyCard(modifier, onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            Text(about, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1)
        }
    }
}

// ---- bug hunts ------------------------------------------------------------------------------

@Composable
fun HuntsScreen(state: AppState, language: String) {
    var shown by remember { mutableStateOf(language) }
    val course = state.courses.course(shown)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Bug hunts", onBack = { state.back() })
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (info in state.courses.index) FilterChip(selected = shown == info.language, onClick = { shown = info.language }, label = { Text(info.name) })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(8.dp))
            Text("These programs run, but they do something wrong. Find out why.", style = MaterialTheme.typography.bodyLarge, color = extra.muted)
            Spacer(Modifier.height(14.dp))
            for (hunt in course.hunts) {
                val done = state.progress.isDone(hunt.id)
                ChunkyCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { state.go(Screen.Hunt(shown, hunt.id)) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (done) Icons.Outlined.Check else Icons.Outlined.BugReport,
                            contentDescription = if (done) "Found" else null,
                            tint = if (done) extra.success else extra.error,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(hunt.title, style = MaterialTheme.typography.titleMedium)
                            Text(hunt.level.label, style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun HuntScreen(state: AppState, language: String, id: String) {
    val course = state.courses.course(language)
    val index = course.hunts.indexOfFirst { it.id == id }
    val hunt = course.hunts.getOrNull(index) ?: return
    val ex = hunt.exercise ?: return
    var found by remember(id) { mutableStateOf(false) }
    var earned by remember(id) { mutableIntStateOf(0) }
    LaunchedEffect(language) { runCatching { state.runners.forLanguage(language)?.warmUp() } }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        TopBar("${course.info.name} · bug ${index + 1} of ${course.hunts.size}", onBack = { state.back() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(hunt.title, style = MaterialTheme.typography.headlineSmall)
            for (block in hunt.body) BlockView(block, language)
            ExerciseView(state, language, id, ex, onFail = {}) {
                found = true
                if (!state.progress.isDone(id)) {
                    earned = 10
                    state.progress.addXp(10)
                }
                state.progress.completeHunt(id)
            }
            if (found) {
                Text("What was wrong", style = MaterialTheme.typography.titleLarge)
                ex.why?.let { Text(rich(it), style = MaterialTheme.typography.bodyLarge) }
                val next = (course.hunts.drop(index + 1) + course.hunts.take(index)).firstOrNull { !state.progress.isDone(it.id) }
                ChunkyButton(
                    text = (if (next != null) "Next bug" else "Done") + (if (earned > 0) "  +$earned XP" else ""),
                    onClick = { if (next != null) state.replace(Screen.Hunt(language, next.id)) else state.back() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---- review ---------------------------------------------------------------------------------

/** What's due in the languages with finished lessons. */
@Composable
fun dueNow(state: AppState): List<Review.Item> {
    val p = state.progress
    return remember(p.completed, p.cards) { Review.due(state.courses.index.map { state.courses.course(it.language) }, p.completed, p.cards) }
}

@Composable
fun ReviewScreen(state: AppState) {
    val due = dueNow(state)
    // the list stays as it was while you're going through it
    var items by remember { mutableStateOf(Review.session(due)) }
    var at by remember { mutableIntStateOf(0) }
    val answers = remember { mutableStateMapOf<String, Boolean>() }
    var picked by remember(at) { mutableStateOf<Int?>(null) }
    var failed by remember(at) { mutableStateOf(false) }
    var explaining by remember(at) { mutableStateOf<ExplainRequest?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        TopBar("Review", onBack = { state.back() })
        val item = items.getOrNull(at)
        if (item == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(1f))
                Mascot(if (items.isEmpty()) Mood.NEUTRAL else Mood.CHEER, size = 130.dp)
                Spacer(Modifier.height(12.dp))
                if (items.isEmpty()) {
                    Text("Nothing to review today", style = MaterialTheme.typography.headlineSmall)
                    Text("Finished lessons come back here after a day, then after longer and longer breaks.", style = MaterialTheme.typography.bodyLarge, color = extra.muted)
                } else {
                    val right = answers.values.count { it }
                    Text("$right of ${items.size} remembered", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (right == items.size) "They'll be back later than last time." else "The others come back tomorrow.",
                        style = MaterialTheme.typography.bodyLarge, color = extra.muted,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (items.isNotEmpty() && due.isNotEmpty()) {
                    ChunkyButton("More (${due.size} left)", onClick = { answers.clear(); at = 0; items = Review.session(due) }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                }
                ChunkyButton("Done", onClick = { state.back() }, modifier = Modifier.fillMaxWidth())
            }
            return@Column
        }

        fun answered(right: Boolean) {
            if (item.key in answers) return
            answers[item.key] = right
            state.progress.remember(mapOf(item.key to right))
            state.progress.addXp(if (right) 2 else 1)
            state.progress.markActiveToday()
        }
        LinearProgressIndicator(
            progress = { at.toFloat() / items.size },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(10.dp).clip(RoundedCornerShape(5.dp)),
            color = extra.success, trackColor = extra.streakOff, drawStopIndicator = {}, gapSize = 0.dp,
        )
        val scroll = remember(at, items) { androidx.compose.foundation.ScrollState(0) }
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(state.courses.info(item.language).name, extra.muted)
                Text(item.lesson.title, style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1)
                TextButton(onClick = { state.go(Screen.Lesson(item.language, item.lesson.id)) }) { Text("Lesson") }
            }
            val q = item.question
            if (q != null) {
                QuestionView(q, item.language, picked, onExplain = { explaining = ExplainRequest.Quiz(q, picked, item.language, item.lesson.title) }) {
                    picked = it
                    answered(it == q.answer)
                }
            } else {
                val ex = item.lesson.exercise!!
                Text("Can you still write it?", style = MaterialTheme.typography.titleLarge)
                androidx.compose.runtime.key(at, items) {
                    // starts empty again, whatever was written last time
                    remember { state.progress.saveDraft("ex_review", ex.starter) }
                    ExerciseView(state, item.language, "review", ex, onFail = { failed = true }) { answered(!failed) }
                }
            }
            if (item.key in answers) {
                ChunkyButton("Next", onClick = { at++ }, modifier = Modifier.fillMaxWidth())
            } else {
                TextButton(onClick = { answered(false); at++ }) { Text("I don't remember") }
            }
            Spacer(Modifier.height(24.dp))
        }
        explaining?.let { ExplainSheet(state, it, onDismiss = { explaining = null }) }
    }
}

// ---- the map --------------------------------------------------------------------------------

private fun mastery(state: AppState, language: String, lessons: List<Lesson>): Float =
    if (lessons.isEmpty()) 0f else lessons.map { Review.strength(language, it, state.progress.completed, state.progress.cards) }.average().toFloat()

fun mastery(state: AppState, course: Course) = mastery(state, course.info.language, course.lessons)

/** Every lesson as a small tile that gets stronger in colour the longer it has been remembered. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapScreen(state: AppState, language: String) {
    val course = state.courses.course(language)
    val p = state.progress
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val strong = extra.success
    fun tile(s: Float) = if (s == 0f) empty else lerp(empty, strong, 0.15f + 0.85f * s)
    var open by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("What you know · ${course.info.name}", onBack = { state.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("${(mastery(state, course) * 100).toInt()}%", style = MaterialTheme.typography.headlineLarge, color = strong)
            Text("A lesson gets darker each time you remember it in a review, and fades when it's time to go over it again.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((s, label) in listOf(0f to "Not yet", 0.4f to "Learned", 0.7f to "Remembered", 1f to "Solid")) {
                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(5.dp)).background(tile(s)))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = extra.muted, modifier = Modifier.padding(end = 6.dp))
                }
            }
            for (unit in course.units) {
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(unit.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("${(mastery(state, language, unit.lessons) * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = extra.muted)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (l in unit.lessons) {
                        val s = Review.strength(language, l, p.completed, p.cards)
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tile(s))
                                .then(if (open == l.id) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
                                .clickable { open = if (open == l.id) null else l.id }
                                .semantics { contentDescription = "${l.title}, ${(s * 100).toInt()}%" }
                        )
                    }
                }
                unit.lessons.firstOrNull { it.id == open }?.let { l ->
                    ChunkyCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.title, style = MaterialTheme.typography.titleMedium)
                                Text(comesBack(state, language, l), style = MaterialTheme.typography.bodySmall, color = extra.muted)
                            }
                            TextButton(onClick = { state.go(Screen.Lesson(language, l.id)) }) { Text("Open") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private fun comesBack(state: AppState, language: String, l: Lesson): String {
    if (!state.progress.isDone(l.id)) return "Not done yet"
    if (l.reviewItems.isEmpty()) return "Done"
    val today = java.time.LocalDate.now().toEpochDay()
    val days = l.reviewItems.minOf { state.progress.cards["$language/$it"]?.due ?: today } - today
    return when {
        days <= 0 -> "Due for a review"
        days == 1L -> "Comes back tomorrow"
        else -> "Comes back in $days days"
    }
}
