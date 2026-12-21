package com.codr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codr.app.data.CourseInfo
import com.codr.app.ui.theme.Mono
import com.codr.app.ui.theme.extra
import com.codr.app.ui.theme.languageColor
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(state: AppState) {
    val p = state.progress
    val courses = state.courses.index
    val mine = courses.filter { p.isInstalled(it.language) }
    val others = courses.filter { !p.isInstalled(it.language) }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("codr", style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp))
            Text(
                "_",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { state.go(Screen.Settings) }) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
            }
        }
        Spacer(Modifier.height(16.dp))

        StreakCard(state)
        Spacer(Modifier.height(16.dp))

        ContinueCard(state)

        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolButton("Playground", "Write and run code", Modifier.weight(1f)) { state.go(Screen.Playground()) }
            ToolButton("3D Workspace", "Build with Luau", Modifier.weight(1f)) { state.go(Screen.Workspace()) }
        }

        if (mine.isNotEmpty()) {
            SectionLabel("Your languages")
            for (info in mine) CourseRow(state, info)
        }

        SectionLabel(if (mine.isEmpty()) "Pick a language to start" else "Add a language")
        for (info in others) AddCourseRow(state, info)
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = extra.muted,
        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
    )
}

@Composable
private fun StreakCard(state: AppState) {
    val p = state.progress
    // reading activeDays here makes this recompose when it changes
    @Suppress("UNUSED_VARIABLE") val days = p.activeDays
    val streak = p.currentStreak()
    val today = LocalDate.now()
    val c = extra
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Flame(if (streak > 0) c.streak else c.streakOff, Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "$streak",
                    fontFamily = Mono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 34.sp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "day streak",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.muted,
                )
                Spacer(Modifier.weight(1f))
                Text("best ${p.bestStreak}", style = MaterialTheme.typography.labelSmall, color = c.muted)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (i in 6 downTo 0) {
                    val day = today.minusDays(i.toLong())
                    val active = p.wasActive(day)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) c.streak else c.streakOff),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (i == 0) MaterialTheme.colorScheme.onSurface else c.muted,
                            fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    p.doneToday() -> "Done for today. Come back tomorrow to keep it going."
                    streak > 0 -> "Finish a lesson today to keep your $streak-day streak."
                    else -> "Finish a lesson or a quiz to start a streak."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
            )
        }
    }
}

/** A small hand-drawn flame, so we don't rely on emoji. */
@Composable
fun Flame(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * 0.5f, 0f)
            cubicTo(w * 0.62f, h * 0.22f, w * 0.95f, h * 0.38f, w * 0.9f, h * 0.66f)
            cubicTo(w * 0.86f, h * 0.9f, w * 0.68f, h, w * 0.5f, h)
            cubicTo(w * 0.32f, h, w * 0.12f, h * 0.9f, w * 0.1f, h * 0.66f)
            cubicTo(w * 0.08f, h * 0.45f, w * 0.25f, h * 0.35f, w * 0.3f, h * 0.18f)
            cubicTo(w * 0.38f, h * 0.3f, w * 0.42f, h * 0.36f, w * 0.44f, h * 0.42f)
            cubicTo(w * 0.5f, h * 0.28f, w * 0.52f, h * 0.15f, w * 0.5f, 0f)
            close()
        }
        drawPath(outer, color)
        val inner = Path().apply {
            moveTo(w * 0.5f, h * 0.52f)
            cubicTo(w * 0.6f, h * 0.64f, w * 0.7f, h * 0.72f, w * 0.66f, h * 0.84f)
            cubicTo(w * 0.62f, h * 0.94f, w * 0.38f, h * 0.94f, w * 0.34f, h * 0.84f)
            cubicTo(w * 0.31f, h * 0.74f, w * 0.42f, h * 0.66f, w * 0.5f, h * 0.52f)
            close()
        }
        drawPath(inner, Color.White.copy(alpha = 0.45f))
    }
}

@Composable
private fun ContinueCard(state: AppState) {
    val last = state.progress.lastLesson ?: return
    val (lang, id) = last.split("/", limit = 2).takeIf { it.size == 2 } ?: return
    val course = runCatching { state.courses.course(lang) }.getOrNull() ?: return
    val idx = course.lessons.indexOfFirst { it.id == id }
    if (idx < 0) return
    // continue with the first unfinished lesson from where they were
    val next = (course.lessons.drop(idx) + course.lessons.take(idx)).firstOrNull { !state.progress.isDone(it.id) }
        ?: return
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { state.go(Screen.Lesson(lang, next.id)) },
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("CONTINUE · ${course.info.name.uppercase()}", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(4.dp))
                Text(next.title, style = MaterialTheme.typography.titleLarge)
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
        }
    }
}

@Composable
private fun ToolButton(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
    }
}

@Composable
private fun CourseRow(state: AppState, info: CourseInfo) {
    val done = state.courses.course(info.language).lessons.count { state.progress.isDone(it.id) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { state.go(Screen.Course(info.language)) },
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LanguageDot(languageColor(info.language), 12)
                Spacer(Modifier.width(10.dp))
                Text(info.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("$done/${info.lessonCount}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { done.toFloat() / info.lessonCount },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = languageColor(info.language),
                trackColor = extra.streakOff,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
    }
}

@Composable
private fun AddCourseRow(state: AppState, info: CourseInfo) {
    val install = state.installState(info.language)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { state.go(Screen.Course(info.language)) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanguageDot(languageColor(info.language), 12)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(info.name, style = MaterialTheme.typography.titleMedium)
                if (!info.runnable) {
                    Spacer(Modifier.width(8.dp))
                    Pill("read + quiz", extra.muted)
                }
            }
            Text(info.blurb, style = MaterialTheme.typography.bodySmall, color = extra.muted)
            state.installErrors[info.language]?.let {
                Text("Couldn't install: $it", style = MaterialTheme.typography.bodySmall, color = extra.error)
            }
        }
        Spacer(Modifier.width(10.dp))
        InstallButton(state, info)
    }
}

@Composable
fun InstallButton(state: AppState, info: CourseInfo) {
    when (state.installState(info.language)) {
        InstallState.INSTALLING -> Box(Modifier.size(width = 88.dp, height = 40.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        InstallState.INSTALLED -> {}
        else -> OutlinedButton(onClick = { state.install(info.language) }) {
            Text(if (info.runnable) "Install" else "Add")
        }
    }
}
