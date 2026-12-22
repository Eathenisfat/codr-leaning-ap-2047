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
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.Star
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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

            LessonPath(state, course, startHere)
            Spacer(Modifier.height(32.dp))
        }
    }
}

private fun unitColor(level: Level, c: com.codr.app.ui.theme.Extra, primary: Color) = when (level) {
    Level.BEGINNER -> c.teal
    Level.INTERMEDIATE -> primary
    Level.ADVANCED -> c.level
}

/** Lessons as round buttons on a winding path, one unit per level. */
@Composable
private fun LessonPath(state: AppState, course: Course, startHere: String?) {
    val p = state.progress
    val language = course.info.language
    var open by remember { mutableStateOf<String?>(null) }
    var number = 0
    for ((unitIndex, level) in Level.entries.withIndex()) {
        val lessons = course.lessonsAt(level)
        if (lessons.isEmpty()) continue
        val color = unitColor(level, extra, MaterialTheme.colorScheme.primary)
        // unit banner
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 22.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(color.shade(0.18f))
                .padding(bottom = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(color)
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Column {
                Text("UNIT ${unitIndex + 1} · ${level.label.uppercase()}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                Text(
                    "${lessons.count { p.isDone(it.id) }} of ${lessons.size} lessons done",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
            }
        }
        for ((i, lesson) in lessons.withIndex()) {
            number++
            val done = p.isDone(lesson.id)
            val current = lesson.id == startHere
            // zig-zag: left, centre, right, centre...
            val shift = (kotlin.math.sin(i * 1.15 + unitIndex) * 78).dp
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(vertical = 6.dp).offset(x = shift), contentAlignment = Alignment.Center) {
                    if (current) {
                        Mascot(Mood.NEUTRAL, size = 64.dp, modifier = Modifier.offset(x = if (shift.value > 0) (-92).dp else 92.dp))
                    }
                    PathNode(
                        done = done,
                        current = current,
                        color = color,
                        label = "$number",
                        onClick = { open = if (open == lesson.id) null else lesson.id },
                    )
                }
                if (open == lesson.id) {
                    ChunkyCard(Modifier.fillMaxWidth(0.86f).padding(bottom = 8.dp), color = color, edge = color.shade(0.2f)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(lesson.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            val parts = buildList {
                                if (lesson.exercise != null) add("coding exercise")
                                if (lesson.quiz.isNotEmpty()) add("${lesson.quiz.size} question${if (lesson.quiz.size == 1) "" else "s"}")
                            }
                            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                            Spacer(Modifier.height(12.dp))
                            ChunkyButton(
                                text = if (done) "Review" else "Start  +15 XP",
                                onClick = { state.go(Screen.Lesson(language, lesson.id)) },
                                color = Color.White,
                                contentColor = color,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PathNode(done: Boolean, current: Boolean, color: Color, label: String, onClick: () -> Unit) {
    val face = when {
        done -> extra.xp
        current -> color
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val ring = if (LocalStaticUi.current || !current) 1.1f else {
        val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "node")
        pulse.animateFloat(
            1f, 1.18f,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "ring",
        ).value
    }
    Box(contentAlignment = Alignment.Center) {
        if (current) {
            Box(Modifier.size((84 * ring).dp).clip(CircleShape).background(color.copy(alpha = 0.18f)))
        }
        Box(
            Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(face.shade(0.2f))
                .clickable(onClick = onClick)
                .padding(bottom = 6.dp)
                .clip(CircleShape)
                .background(face),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> Icon(Icons.Outlined.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(34.dp))
                current -> Icon(Icons.Outlined.Star, contentDescription = "Start here", tint = Color.White, modifier = Modifier.size(34.dp))
                else -> Text(label, style = MaterialTheme.typography.titleLarge, color = extra.muted)
            }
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
