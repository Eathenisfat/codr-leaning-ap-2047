package com.codr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codr.app.data.Course
import com.codr.app.data.Level
import com.codr.app.ui.theme.Mono
import com.codr.app.ui.theme.extra
import com.codr.app.ui.theme.languageColor

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** Where the learner should start: first unfinished lesson at or above their placement level. */
fun recommendedLesson(state: AppState, course: Course): String? {
    val placed = state.progress.placement(course.info.language) ?: Level.BEGINNER
    return course.lessons.firstOrNull { it.level >= placed && !state.progress.isDone(it.id) }?.id
        ?: course.lessons.firstOrNull { !state.progress.isDone(it.id) }?.id
}

@Composable
fun CourseScreen(state: AppState, language: String) {
    val course = state.courses.course(language)
    val p = state.progress
    @Suppress("UNUSED_VARIABLE") val v = p.placementVersion
    val placed = p.placement(language)
    val startHere = recommendedLesson(state, course)
    val installed = p.isInstalled(language)
    val info = course.info

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(info.name, onBack = { state.back() })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LanguageDot(languageColor(language), 14)
                Spacer(Modifier.width(10.dp))
                Text(info.name, style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(info.blurb, style = MaterialTheme.typography.bodyLarge, color = extra.muted)
            Spacer(Modifier.height(16.dp))

            if (!installed) {
                InstallBanner(state, language)
                Spacer(Modifier.height(16.dp))
            } else if (!info.runnable) {
                Text(
                    "Codr can't run ${info.name} on a phone, so this course is reading and quizzes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.muted,
                )
                Spacer(Modifier.height(16.dp))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (placed == null) {
                            Text("Not sure where to start?", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Take a ${course.placement.size}-question placement quiz, or just pick any lesson below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extra.muted,
                            )
                        } else {
                            Text("Placed at ${placed.label}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Earlier lessons are still open if you want a refresher.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extra.muted,
                            )
                        }
                    }
                    TextButton(onClick = { state.go(Screen.Placement(language)) }) {
                        Text(if (placed == null) "Take quiz" else "Retake")
                    }
                }
            }

            if (info.runnable && installed) {
                Spacer(Modifier.height(10.dp))
                Row {
                    TextButton(onClick = { state.go(Screen.Playground(language)) }) { Text("Open ${info.name} playground") }
                    if (language == "luau") {
                        TextButton(onClick = { state.go(Screen.Workspace()) }) { Text("3D Workspace") }
                    }
                }
            }

            var number = 1
            for (level in Level.entries) {
                val lessons = course.lessonsAt(level)
                if (lessons.isEmpty()) continue
                Row(Modifier.padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(level.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = extra.muted)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${lessons.count { p.isDone(it.id) }}/${lessons.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.muted,
                    )
                }
                for (lesson in lessons) {
                    val n = number++
                    val done = p.isDone(lesson.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { state.go(Screen.Lesson(language, lesson.id)) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .then(
                                    if (done) Modifier.background(languageColor(language))
                                    else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (done) {
                                Icon(Icons.Outlined.Check, contentDescription = "Done", tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(18.dp))
                            } else {
                                Text("$n", fontFamily = Mono, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lesson.title, style = MaterialTheme.typography.bodyLarge)
                            val parts = buildList {
                                if (lesson.exercise != null) add("exercise")
                                if (lesson.quiz.isNotEmpty()) add("${lesson.quiz.size} question${if (lesson.quiz.size == 1) "" else "s"}")
                            }
                            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                        if (lesson.id == startHere) Pill("start here", MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun InstallBanner(state: AppState, language: String) {
    val info = state.courses.info(language)
    val installing = state.installState(language) == InstallState.INSTALLING
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (info.runnable) "Install ${info.name} to run code" else "Add ${info.name} to your languages",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (info.runnable) "${info.name} comes with Codr. Installing sets it up on this phone and runs a quick test. You can read the lessons without it."
                else "Codr can't run ${info.name} on a phone, so this course is reading and quizzes.",
                style = MaterialTheme.typography.bodyMedium,
            )
            state.installErrors[language]?.let {
                Spacer(Modifier.height(6.dp))
                Text("Install failed: $it", color = extra.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = { state.install(language) }, enabled = !installing) {
                Text(if (installing) "Installing…" else if (info.runnable) "Install ${info.name}" else "Add course")
            }
        }
    }
}
