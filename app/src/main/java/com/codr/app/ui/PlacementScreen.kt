package com.codr.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.codr.app.data.Level
import com.codr.app.data.Question
import com.codr.app.ui.theme.Mono
import com.codr.app.ui.theme.extra
import com.codr.app.ui.theme.languageColor

/** Two out of three right at a level means you know it; start at the first level you don't. */
fun placementLevel(questions: List<Question>, answers: List<Int>): Level {
    for (level in Level.entries) {
        val qs = questions.withIndex().filter { it.value.level == level }
        if (qs.isEmpty()) continue
        val right = qs.count { answers.getOrNull(it.index) == it.value.answer }
        if (right * 3 < qs.size * 2) return level
    }
    return Level.ADVANCED
}

@Composable
fun PlacementScreen(state: AppState, language: String) {
    val course = state.courses.course(language)
    val questions = course.placement
    val answers = remember { mutableStateListOf<Int>() }
    var index by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    val finished = index >= questions.size

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("${course.info.name} placement", onBack = { state.back() })
        LinearProgressIndicator(
            progress = { index.toFloat() / questions.size },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = languageColor(language),
            trackColor = extra.streakOff,
            drawStopIndicator = {},
            gapSize = 0.dp,
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!finished) {
                val q = questions[index]
                Text(
                    "QUESTION ${index + 1} OF ${questions.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.muted,
                )
                QuestionView(q, language, picked) { picked = it }
                ChunkyButton(
                    text = if (index == questions.size - 1) "See result" else "Next",
                    onClick = {
                        answers.add(picked!!)
                        picked = null
                        index++
                        if (index >= questions.size) {
                            state.progress.setPlacement(language, placementLevel(questions, answers))
                            state.progress.addXp(10)
                        }
                    },
                    enabled = picked != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Don't know? Pick your best guess. The quiz just suggests a starting point.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
            } else {
                val level = placementLevel(questions, answers)
                Mascot(Mood.CHEER, size = 110.dp)
                Text("+10 XP", style = MaterialTheme.typography.titleMedium, color = extra.xp)
                Text("Start at", style = MaterialTheme.typography.titleMedium, color = extra.muted)
                Text(level.label, style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(4.dp))
                for (lv in Level.entries) {
                    val qs = questions.withIndex().filter { it.value.level == lv }
                    if (qs.isEmpty()) continue
                    val right = qs.count { answers.getOrNull(it.index) == it.value.answer }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(lv.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(130.dp))
                        Text("$right / ${qs.size}", fontFamily = Mono)
                    }
                }
                Text(
                    when (level) {
                        Level.BEGINNER -> "Starting from the beginning is the quickest way to get solid basics."
                        Level.INTERMEDIATE -> "You know the basics. The beginner lessons are still there if you want a refresher."
                        Level.ADVANCED -> "You know your way around. Jump into the advanced lessons."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(8.dp))
                ChunkyButton(
                    text = "Start lesson",
                    onClick = {
                        val target = recommendedLesson(state, course)
                        state.back()
                        if (target != null) state.go(Screen.Lesson(language, target))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
