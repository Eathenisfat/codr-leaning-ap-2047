package com.codr.app.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.codr.app.ui.theme.extra
import com.codr.app.ui.theme.languageColor
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** The greeting Bit says depends on how today is going. */
private fun greeting(state: AppState): Pair<String, Mood> {
    val p = state.progress
    val today = p.xpToday()
    val streak = p.currentStreak()
    return when {
        p.completed.isEmpty() -> "Hi, I'm Bit! Pick a language below and let's write your first line of code." to Mood.NEUTRAL
        today >= p.dailyGoal -> "Daily goal done! Anything more today is a bonus." to Mood.CHEER
        today > 0 -> "Nice start. ${p.dailyGoal - today} XP to go for today's goal." to Mood.HAPPY
        streak > 0 -> "Your $streak-day streak is waiting. One lesson keeps it going!" to Mood.NEUTRAL
        else -> "Welcome back! Ready for a quick lesson?" to Mood.NEUTRAL
    }
}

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
            .padding(horizontal = 18.dp)
    ) {
        TopStats(state)
        Spacer(Modifier.height(10.dp))

        val (line, mood) = greeting(state)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(mood, size = 92.dp)
            Spacer(Modifier.width(8.dp))
            SpeechBubble(line, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))

        DailyGoalCard(state)
        Spacer(Modifier.height(14.dp))

        ContinueCard(state)

        if (mine.isNotEmpty()) {
            SectionLabel("Your courses")
            for (info in mine) CourseRow(state, info)
        }

        SectionLabel(if (mine.isEmpty()) "Pick a language" else "Add a language")
        for (info in others) AddCourseRow(state, info)
        Spacer(Modifier.height(24.dp))
    }
}

/** Streak, XP and level along the top, like a game's status bar. */
@Composable
private fun TopStats(state: AppState) {
    val p = state.progress
    @Suppress("UNUSED_VARIABLE") val days = p.activeDays
    val streak = p.currentStreak()
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { state.switchTab(Screen.Profile) }) {
            Flame(if (streak > 0) extra.streak else extra.streakOff, Modifier.size(26.dp))
            Spacer(Modifier.width(4.dp))
            Text("$streak", style = MaterialTheme.typography.titleLarge, color = if (streak > 0) extra.streak else extra.muted)
            Spacer(Modifier.width(18.dp))
            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = extra.xp, modifier = Modifier.size(26.dp))
            Text("${p.xp}", style = MaterialTheme.typography.titleLarge, color = extra.xp)
            Spacer(Modifier.width(18.dp))
            LevelBadge(p.level())
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { state.go(Screen.Settings) }) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = extra.muted)
        }
    }
}

@Composable
fun LevelBadge(level: Int, size: Int = 30) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        val c = extra.level
        Canvas(Modifier.fillMaxSize()) {
            // a little shield
            val w = this.size.width
            val h = this.size.height
            val shield = Path().apply {
                moveTo(w * 0.5f, 0f)
                lineTo(w, h * 0.18f)
                lineTo(w * 0.92f, h * 0.68f)
                lineTo(w * 0.5f, h)
                lineTo(w * 0.08f, h * 0.68f)
                lineTo(0f, h * 0.18f)
                close()
            }
            drawPath(shield, c)
        }
        Text("$level", color = Color.White, fontSize = (size * 0.42).sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = extra.muted,
        modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun DailyGoalCard(state: AppState) {
    val p = state.progress
    val today = p.xpToday()
    val goal = p.dailyGoal
    val todayDate = LocalDate.now()
    ChunkyCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(today.toFloat() / goal, extra.xp, Modifier.size(74.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$today", style = MaterialTheme.typography.titleLarge)
                    Text("/ $goal XP", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Daily goal", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    for (i in 6 downTo 0) {
                        val day = todayDate.minusDays(i.toLong())
                        val active = p.wasActive(day)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(24.dp).clip(CircleShape).background(if (active) extra.streak else extra.streakOff),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) Flame(Color.White, Modifier.size(13.dp))
                            }
                            Text(
                                day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (i == 0) MaterialTheme.colorScheme.onSurface else extra.muted,
                            )
                        }
                    }
                }
            }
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
    val next = (course.lessons.drop(idx) + course.lessons.take(idx)).firstOrNull { !state.progress.isDone(it.id) } ?: return
    ChunkyButton(
        text = "",
        onClick = { state.go(Screen.Lesson(lang, next.id)) },
        modifier = Modifier.fillMaxWidth(),
        height = 76.dp,
    ) {
        Column(Modifier.weight(1f)) {
            Text("CONTINUE · ${course.info.name.uppercase()}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            Text(next.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
        }
        Text("+15 XP", style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun CourseRow(state: AppState, info: CourseInfo) {
    val done = state.courses.course(info.language).lessons.count { state.progress.isDone(it.id) }
    ChunkyCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { state.go(Screen.Course(info.language)) }) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(done.toFloat() / info.lessonCount, languageColor(info.language), Modifier.size(48.dp), stroke = 5.dp) {
                LanguageDot(languageColor(info.language), 14)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(info.name, style = MaterialTheme.typography.titleMedium)
                Text("$done of ${info.lessonCount} lessons", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

@Composable
private fun AddCourseRow(state: AppState, info: CourseInfo) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { state.go(Screen.Course(info.language)) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanguageDot(languageColor(info.language), 14)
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
        InstallState.INSTALLING -> Box(Modifier.size(width = 96.dp, height = 44.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        InstallState.INSTALLED -> {}
        else -> ChunkyButton(
            text = if (info.runnable) "Install" else "Add",
            onClick = { state.install(info.language) },
            modifier = Modifier.width(104.dp),
            height = 40.dp,
            color = extra.teal,
        )
    }
}
