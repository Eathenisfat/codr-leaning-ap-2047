package com.codr.app.workspace

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/** One GuiObject or ScreenGui, as sent by shim.luau `serializeGui`. */
data class GuiItem(
    val id: Int,
    val cls: String,
    val parent: Int,
    val visible: Boolean,
    val z: Int,
    val pos: DoubleArray = DoubleArray(4),
    val size: DoubleArray = DoubleArray(4),
    val anchor: DoubleArray = DoubleArray(2),
    val bg: DoubleArray = doubleArrayOf(0.64, 0.64, 0.65, 0.0),
    val textColor: DoubleArray = DoubleArray(3),
    val textSize: Double = 14.0,
    val scaled: Boolean = false,
    val text: String = "",
    val isButton: Boolean = false,
    val layout: String = "",
    val corner: Int = 0,
    val order: Int = 0,
)

fun parseGui(data: String): List<GuiItem> = data.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
    val f = line.split('\t')
    fun nums(i: Int) = f.getOrNull(i)?.split(',')?.map { it.toDoubleOrNull() ?: 0.0 }?.toDoubleArray()
    runCatching {
        if (f[1] == "ScreenGui") {
            GuiItem(f[0].toInt(), f[1], f[2].toInt(), f[3] == "1", f[4].toDouble().toInt())
        } else {
            GuiItem(
                id = f[0].toInt(), cls = f[1], parent = f[2].toInt(), visible = f[3] == "1", z = f[4].toDouble().toInt(),
                pos = nums(5)!!, size = nums(6)!!, anchor = nums(7)!!, bg = nums(8)!!, textColor = nums(9)!!,
                textSize = f[10].toDouble(), scaled = f[11] == "1", text = f[12], isButton = f[13] == "1",
                layout = f.getOrElse(14) { "" }, corner = f.getOrElse(15) { "0" }.toIntOrNull() ?: 0,
                order = f.getOrElse(16) { "0" }.toDoubleOrNull()?.toInt() ?: 0,
            )
        }
    }.getOrNull()
}.toList()

private fun rgb(c: DoubleArray, alpha: Float = 1f) =
    Color(c[0].toFloat().coerceIn(0f, 1f), c[1].toFloat().coerceIn(0f, 1f), c[2].toFloat().coerceIn(0f, 1f), alpha)

/** Draws the game's ScreenGuis. Roblox pixel offsets are treated as dp. */
@Composable
fun GameGui(items: List<GuiItem>, onButton: (Int) -> Unit) {
    val children = remember(items) { items.groupBy { it.parent } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        for (screen in children[0].orEmpty().filter { it.cls == "ScreenGui" && it.visible }.sortedBy { it.z }) {
            Box(Modifier.fillMaxSize().zIndex(screen.z.toFloat())) {
                for (item in children[screen.id].orEmpty()) GuiNode(item, children, w, h, onButton)
            }
        }
    }
}

@Composable
private fun GuiNode(item: GuiItem, children: Map<Int, List<GuiItem>>, parentW: Dp, parentH: Dp, onButton: (Int) -> Unit, inLayout: Boolean = false) {
    if (!item.visible) return
    val w = (parentW.value * item.size[0] + item.size[1]).coerceAtLeast(0.0).dp
    val h = (parentH.value * item.size[2] + item.size[3]).coerceAtLeast(0.0).dp
    val x = (parentW.value * item.pos[0] + item.pos[1] - item.anchor[0] * w.value).dp
    val y = (parentH.value * item.pos[2] + item.pos[3] - item.anchor[1] * h.value).dp
    val bgAlpha = (1 - item.bg[3]).toFloat().coerceIn(0f, 1f)
    val shape = RoundedCornerShape(item.corner.dp)
    var mod = (if (inLayout) Modifier else Modifier.offset(x, y))
        .size(w, h)
        .zIndex(item.z.toFloat())
        .clip(shape)
        .background(rgb(item.bg, bgAlpha), shape)
    if (item.isButton) mod = mod.clickable { onButton(item.id) }
    Box(mod, contentAlignment = Alignment.Center) {
        if (item.text.isNotEmpty()) {
            val size = if (item.scaled) (h.value * 0.55f).coerceIn(8f, 64f) else item.textSize.toFloat()
            Text(
                item.text,
                color = rgb(item.textColor),
                fontSize = size.sp,
                lineHeight = (size * 1.15f).sp,
                textAlign = TextAlign.Center,
                maxLines = if (item.scaled) 1 else 4,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
            )
        }
        val kids = children[item.id].orEmpty()
        if (item.layout.isNotEmpty()) {
            // UIListLayout: stack children in LayoutOrder, ignoring their positions
            val vertical = item.layout.startsWith("V")
            val gap = item.layout.substringAfter(":").toFloatOrNull() ?: 0f
            val sorted = kids.sortedBy { it.order }
            if (vertical) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap.dp)) {
                    for (k in sorted) GuiNode(k, children, w, h, onButton, inLayout = true)
                }
            } else {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                    for (k in sorted) GuiNode(k, children, w, h, onButton, inLayout = true)
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                for (k in kids) GuiNode(k, children, w, h, onButton)
            }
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
