package com.codr.app.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import kotlin.math.sqrt

/** Thumbstick. Reports x/y in -1..1 (y is down on screen), and 0,0 when released. */
@Composable
fun Joystick(onMove: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Canvas(
        modifier
            .size(140.dp)
            .pointerInput(Unit) {
                val radius = size.width / 2f
                val center = Offset(radius, radius)
                fun update(p: Offset) {
                    var d = p - center
                    val len = sqrt(d.x * d.x + d.y * d.y)
                    if (len > radius * 0.8f) d *= radius * 0.8f / len
                    knob = d
                    val nx = d.x / (radius * 0.8f)
                    val ny = d.y / (radius * 0.8f)
                    // small dead zone so resting a thumb doesn't drift
                    if (sqrt(nx * nx + ny * ny) < 0.15f) onMove(0f, 0f) else onMove(nx, ny)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    update(down.position)
                    do {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.pressed) update(c.position)
                        c.consume()
                    } while (c.pressed)
                    knob = Offset.Zero
                    onMove(0f, 0f)
                }
            }
    ) {
        val r = min(size.width, size.height) / 2f
        drawCircle(Color.Black.copy(alpha = 0.22f), radius = r)
        drawCircle(Color.White.copy(alpha = 0.5f), radius = r, style = Stroke(width = 2.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.38f, center = center + knob)
    }
}

/** Hold to keep jumping, like Roblox's mobile jump button. */
@Composable
fun JumpButton(onHeld: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var held by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = if (held) 0.38f else 0.22f))
            .border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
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
        Canvas(Modifier.size(26.dp)) {
            // an upward chevron
            val w = size.width
            val h = size.height
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h * 0.75f)
                lineTo(w / 2, h * 0.2f)
                lineTo(w, h * 0.75f)
            }
            drawPath(path, Color.White, style = Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

@Composable
fun HealthBar(health: Double, maxHealth: Double, modifier: Modifier = Modifier) {
    val frac = if (maxHealth <= 0) 0f else (health / maxHealth).toFloat().coerceIn(0f, 1f)
    val color = when {
        frac > 0.5f -> Color(0xFF4CC27A)
        frac > 0.2f -> Color(0xFFE8B25A)
        else -> Color(0xFFE5534B)
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .width(150.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color.Black.copy(alpha = 0.35f))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(color))
        }
        Text(
            "${health.toInt()} / ${maxHealth.toInt()}",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            style = androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 3f)
            ),
        )
    }
}
