package com.codr.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codr.app.data.Progress
import com.codr.app.ui.theme.extra
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.random.Random

/** Shown after finishing a lesson: XP earned, how it went, and Bit celebrating. */
@Composable
fun LessonDoneScreen(state: AppState, s: Screen.LessonDone) {
    val p = state.progress
    val levelBefore = remember { Progress.levelFor(p.xp - s.xp) }
    val leveledUp = p.level() > levelBefore
    val goalJustMet = p.xpToday() >= p.dailyGoal && p.xpToday() - s.xp < p.dailyGoal
    Box(Modifier.fillMaxSize()) {
        Confetti()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Mascot(Mood.CHEER, size = 150.dp)
            Spacer(Modifier.height(12.dp))
            Text("Lesson complete!", style = MaterialTheme.typography.headlineMedium, color = extra.xp)
            if (leveledUp) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelBadge(p.level(), 28)
                    Spacer(Modifier.width(8.dp))
                    Text("You reached level ${p.level()}!", style = MaterialTheme.typography.titleMedium, color = extra.level)
                }
            }
            if (goalJustMet) {
                Spacer(Modifier.height(6.dp))
                Text("Daily goal reached", style = MaterialTheme.typography.titleMedium, color = extra.streak)
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("XP", "+${s.xp}", extra.xp, Modifier.weight(1f))
                StatTile("Accuracy", "${s.accuracy}%", extra.success, Modifier.weight(1f))
                StatTile("Streak", "${p.currentStreak()}", extra.streak, Modifier.weight(1f))
            }
            Spacer(Modifier.weight(1f))
            ChunkyButton(
                text = if (s.nextId != null) "Continue" else "Back to course",
                onClick = {
                    if (s.nextId != null) state.replace(Screen.Lesson(s.language, s.nextId)) else state.back()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Confetti() {
    val colors = listOf(Color(0xFFFF6B2C), Color(0xFFFFB020), Color(0xFF12B5A6), Color(0xFF8E5CF7), Color(0xFFE5394F))
    val pieces = remember {
        List(70) { Triple(Random.nextFloat(), Random.nextFloat() * 0.6f + 0.4f, colors[it % colors.size]) }
    }
    val fall = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fall.animateTo(1f, tween(2600)) }
    Canvas(Modifier.fillMaxSize()) {
        for ((i, piece) in pieces.withIndex()) {
            val (x, speed, color) = piece
            val y = (fall.value * speed * 1.4f - 0.15f + (i % 7) * -0.03f) * size.height
            if (y < -20 || y > size.height) continue
            val wobble = kotlin.math.sin((fall.value * 10 + i) * 1.3f) * 14f
            drawRoundRect(
                color.copy(alpha = 1f - fall.value * 0.5f),
                Offset(x * size.width + wobble, y),
                Size(10f, 16f),
                CornerRadius(3f),
            )
        }
    }
}

/** Your stats: level, streak, XP this week, and the daily goal setting. */
@Composable
fun ProfileScreen(state: AppState) {
    val p = state.progress
    @Suppress("UNUSED_VARIABLE") val watch = p.xpByDay
    val (into, needed) = p.levelProgress()
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Mascot(Mood.HAPPY, size = 84.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Your progress", style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelBadge(p.level(), 24)
                    Spacer(Modifier.width(6.dp))
                    Text("Level ${p.level()}", style = MaterialTheme.typography.titleMedium, color = extra.level)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { into.toFloat() / needed },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    color = extra.level,
                    trackColor = extra.streakOff,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
                Text("${needed - into} XP to level ${p.level() + 1}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Streak", "${p.currentStreak()}", extra.streak, Modifier.weight(1f))
            StatTile("Best", "${p.bestStreak}", extra.streak, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Total XP", "${p.xp}", extra.xp, Modifier.weight(1f))
            StatTile("Lessons", "${p.completed.size}", extra.teal, Modifier.weight(1f))
        }

        ChunkyCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("XP this week", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                WeekChart(p)
            }
        }

        ChunkyCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Daily goal", style = MaterialTheme.typography.titleMedium)
                Text("How much XP you want to earn each day. A lesson is about 15 XP.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, goal) in listOf("Casual" to 15, "Regular" to 30, "Serious" to 50, "Intense" to 80)) {
                        FilterChip(
                            selected = p.dailyGoal == goal,
                            onClick = { p.changeDailyGoal(goal) },
                            label = { Text("$label\n$goal XP", textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }
        }

        TextButton(onClick = { state.go(Screen.Settings) }) { Text("Settings") }
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * Seven bars, one per day, in one colour. Today is labelled; tap any bar for its value.
 * A dashed line marks the daily goal.
 */
@Composable
private fun WeekChart(p: Progress) {
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = days.map { p.xpOn(it) }
    val goal = p.dailyGoal
    val max = maxOf(goal, values.maxOrNull() ?: 0, 1)
    var picked by remember { mutableIntStateOf(6) }
    val barColor = extra.chart
    val gridColor = MaterialTheme.colorScheme.outline
    // unselected bars are a solid lighter shade (not transparent), so overlapping shapes don't darken
    val fadedBar = androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surface, barColor, 0.7f)
    val pickedValue = values[picked]
    Text(
        "${days[picked].dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}: $pickedValue XP",
        style = MaterialTheme.typography.titleMedium,
    )
    Spacer(Modifier.height(6.dp))
    val description = days.zip(values).joinToString { (d, v) -> "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} $v XP" }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(130.dp)
            .semantics { contentDescription = "XP per day: $description. Daily goal $goal XP." }
            .pointerInput(Unit) {
                detectTapGestures { pos -> picked = (pos.x / (size.width / 7f)).toInt().coerceIn(0, 6) }
            }
    ) {
        val slot = size.width / 7f
        val barW = slot * 0.5f
        val h = size.height
        // baseline and goal line, kept faint
        drawLine(gridColor, Offset(0f, h), Offset(size.width, h), strokeWidth = 2f)
        val gy = h - h * goal / max
        drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        for (i in 0 until 7) {
            val v = values[i]
            if (v == 0) continue
            val bh = (h * v / max).coerceAtLeast(4f)
            val x = slot * i + (slot - barW) / 2
            val fill = if (i == picked) barColor else fadedBar
            drawRoundRect(
                fill,
                Offset(x, h - bh),
                Size(barW, bh),
                CornerRadius(4.dp.toPx()),
            )
            // square off the bottom so bars sit on the baseline
            drawRect(fill, Offset(x, h - minOf(bh, 4.dp.toPx())), Size(barW, minOf(bh, 4.dp.toPx())))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        for ((i, d) in days.withIndex()) {
            Text(
                d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                color = if (i == 6) MaterialTheme.colorScheme.onSurface else extra.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clickable { picked = i },
            )
        }
    }
    Text("Dashed line: your daily goal ($goal XP)", style = MaterialTheme.typography.bodySmall, color = extra.muted)
}
