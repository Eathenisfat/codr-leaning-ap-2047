package com.codr.app.workspace

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Draws the game's ScreenGuis. Touches are handled by [playTouches]. */
@Composable
fun GameGui(page: GuiPage, painter: GuiPainter, pressed: Int, version: Int = 0) {
    Canvas(Modifier.fillMaxSize()) {
        version.hashCode() // redraw when a picture arrives
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save()
            n.scale(density, density)
            painter.draw(n, page.screen, pressed)
            n.restore()
        }
    }
}

/** The leaderboard in the top right, like Roblox's player list. */
@Composable
fun Leaderstats(stats: List<Pair<String, String>>, playerName: String, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    Column(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row {
            Text("Player", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.width(70.dp))
            for ((name, _) in stats) Text(name, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
        }
        Row {
            Text(playerName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(70.dp))
            for ((_, value) in stats) Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
        }
    }
}

data class PromptInfo(val id: Int, val action: String, val objectText: String, val hold: Double)

fun parsePrompts(data: String): List<PromptInfo> = data.lineSequence().filter { it.isNotBlank() }.mapNotNull {
    val f = it.split('\t')
    runCatching { PromptInfo(f[0].toInt(), f[1], f[2], f[3].toDouble()) }.getOrNull()
}.toList()

fun parseLeaderstats(data: String): List<Pair<String, String>> = data.lineSequence().filter { it.isNotBlank() }.mapNotNull {
    val f = it.split('\t')
    if (f.size >= 2) f[0] to f[1] else null
}.toList()

/** A ProximityPrompt button. Press it, or hold it for HoldDuration seconds. */
@Composable
fun PromptButton(p: PromptInfo, onTrigger: () -> Unit) {
    val progress = remember(p.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(p.id, p.hold) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    if (p.hold <= 0.0) {
                        onTrigger()
                        do {
                            val e = awaitPointerEvent()
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                    } else {
                        val job = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween((p.hold * 1000).toInt(), easing = LinearEasing))
                            onTrigger()
                        }
                        do {
                            val e = awaitPointerEvent()
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                        job.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().padding(top = (34 * (1 - progress.value)).dp).background(Color(0xFFFFC94D)))
            Text("E", fontWeight = FontWeight.Bold, color = Color.Black, fontSize = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            if (p.objectText.isNotEmpty()) Text(p.objectText, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
            Text(p.action, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (p.hold > 0) Text("hold", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
        }
    }
}

/** The tools the player carries, along the bottom like on Roblox. */
@Composable
fun Hotbar(tools: List<ToolSlot>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for ((i, t) in tools.withIndex()) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = if (t.held) 0.65f else 0.4f))
                    .border(2.dp, if (t.held) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { onPick(t.id) },
                contentAlignment = Alignment.Center,
            ) {
                Text("${i + 1}", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 1.dp))
                Text(t.name, color = Color.White, fontSize = 11.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(3.dp))
            }
        }
    }
}

data class ToolSlot(val id: Int, val name: String, val held: Boolean)

fun parseTools(data: String) = data.lineSequence().filter { it.isNotBlank() }.mapNotNull {
    val f = it.split('\t')
    runCatching { ToolSlot(f[0].toInt(), f[1], f[2] == "1") }.getOrNull()
}.toList()

/** A button from ContextActionService. Tells when it goes down and when it comes up. */
@Composable
fun ActionButton(title: String, onHeld: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var held by remember { mutableStateOf(false) }
    Box(
        modifier.size(58.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = if (held) 0.5f else 0.3f))
            .border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .pointerInput(title) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    held = true
                    onHeld(true)
                    do {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    held = false
                    onHeld(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(title, color = Color.White, fontSize = 11.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(4.dp))
    }
}
