package com.codr.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codr.app.ui.theme.extra
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** True in screenshot tests: looping animations draw one still frame instead (they'd never settle). */
val LocalStaticUi = androidx.compose.runtime.staticCompositionLocalOf { false }

/** A darker shade of a colour, for the "3D" edge under chunky buttons and cards. */
fun Color.shade(amount: Float = 0.22f) = lerp(this, Color.Black, amount)

/**
 * A big, rounded button with a solid edge underneath that it sinks into when pressed.
 */
@Composable
fun ChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.White,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    content: (@Composable RowScope.() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val depth = 4.dp
    val face = if (enabled) color else MaterialTheme.colorScheme.surfaceContainerHighest
    val edge = if (enabled) color.shade() else MaterialTheme.colorScheme.outline
    val fg = if (enabled) contentColor else extra.muted
    val sink by animateFloatAsState(if (pressed && enabled) 1f else 0f, tween(60), label = "sink")
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(height + depth)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().height(height).offset(y = depth).clip(shape).background(edge))
        Row(
            Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = depth * sink)
                .clip(shape)
                .background(face)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                if (content != null) content() else Text(
                    text.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.8.sp, fontSize = 15.sp),
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A white card with a soft edge underneath, used all over the new look. */
@Composable
fun ChunkyCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    edge: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .clip(shape)
            .background(edge)
            .padding(bottom = 3.dp)
            .clip(shape)
            .background(color)
            .border(2.dp, edge, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

@Composable
fun ProgressRing(progress: Float, color: Color, modifier: Modifier = Modifier, stroke: Dp = 7.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val track = extra.streakOff
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val inset = s / 2
            val arcSize = Size(size.width - s, size.height - s)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(s, cap = StrokeCap.Round))
            if (p > 0f) drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .border(2.dp, color, RoundedCornerShape(16.dp))
    ) {
        Box(Modifier.fillMaxWidth().background(color).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(label.uppercase(), color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(value, color = color, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Bit, Codr's mascot: a small, round robot. Drawn in code so it's crisp at any size.
// ---------------------------------------------------------------------------------------------

enum class Mood { HAPPY, NEUTRAL, SAD, CHEER, THINKING }

@Composable
fun Mascot(mood: Mood, modifier: Modifier = Modifier, size: Dp = 96.dp) {
    val body = MaterialTheme.colorScheme.primary
    val face = Color(0xFFFFF3E8)
    val ink = Color(0xFF2B2522)
    val glow = extra.xp
    if (LocalStaticUi.current) {
        MascotFrame(mood, modifier, size, body, face, ink, glow, 0.5f, 1f)
        return
    }
    val t = rememberInfiniteTransition(label = "bit")
    val bob by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(if (mood == Mood.CHEER) 420 else 1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    // blink: eyes stay open most of the time, close briefly every few seconds
    val blink by t.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes {
            durationMillis = 3600
            1f at 0; 1f at 3300; 0.1f at 3420; 1f at 3560
        }),
        label = "blink",
    )
    MascotFrame(mood, modifier, size, body, face, ink, glow, bob, blink)
}

@Composable
private fun MascotFrame(mood: Mood, modifier: Modifier, size: Dp, body: Color, face: Color, ink: Color, glow: Color, bob: Float, blink: Float) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val lift = -bob * h * (if (mood == Mood.CHEER) 0.08f else 0.03f)
        // shadow
        drawOval(Color.Black.copy(alpha = 0.10f), Offset(w * 0.25f, h * 0.9f), Size(w * 0.5f * (1 - bob * 0.15f), h * 0.07f))
        translateBy(lift) {
            // antenna (droops when sad)
            val tip = if (mood == Mood.SAD) Offset(w * 0.62f, h * 0.08f) else Offset(w * 0.5f, h * 0.03f)
            drawLine(body.shade(0.15f), Offset(w * 0.5f, h * 0.2f), tip, strokeWidth = w * 0.04f, cap = StrokeCap.Round)
            drawCircle(glow, w * 0.065f, tip)
            drawCircle(Color.White.copy(alpha = 0.6f), w * 0.022f, tip + Offset(-w * 0.018f, -w * 0.018f))
            // arms: up when cheering, down otherwise
            val armUp = mood == Mood.CHEER
            listOf(-1f, 1f).forEach { side ->
                val shoulder = Offset(w * (0.5f + side * 0.34f), h * 0.55f)
                val hand = if (armUp) Offset(w * (0.5f + side * 0.46f), h * 0.28f) else Offset(w * (0.5f + side * 0.44f), h * 0.7f)
                drawLine(body.shade(0.15f), shoulder, hand, strokeWidth = w * 0.07f, cap = StrokeCap.Round)
            }
            // feet
            drawRoundRect(body.shade(0.25f), Offset(w * 0.3f, h * 0.8f), Size(w * 0.14f, h * 0.08f), CornerRadius(w * 0.04f))
            drawRoundRect(body.shade(0.25f), Offset(w * 0.56f, h * 0.8f), Size(w * 0.14f, h * 0.08f), CornerRadius(w * 0.04f))
            // body with a darker bottom edge, like the buttons
            drawRoundRect(body.shade(0.2f), Offset(w * 0.17f, h * 0.22f), Size(w * 0.66f, h * 0.62f), CornerRadius(w * 0.2f))
            drawRoundRect(body, Offset(w * 0.17f, h * 0.2f), Size(w * 0.66f, h * 0.6f), CornerRadius(w * 0.2f))
            // face screen
            drawRoundRect(face, Offset(w * 0.25f, h * 0.29f), Size(w * 0.5f, h * 0.34f), CornerRadius(w * 0.13f))
            drawFace(mood, w, h, ink, blink)
            // cheeks
            drawCircle(Color(0xFFFF9A8A).copy(alpha = 0.55f), w * 0.04f, Offset(w * 0.31f, h * 0.53f))
            drawCircle(Color(0xFFFF9A8A).copy(alpha = 0.55f), w * 0.04f, Offset(w * 0.69f, h * 0.53f))
            if (mood == Mood.CHEER) sparkles(w, h, glow, bob)
        }
    }
}

private inline fun DrawScope.translateBy(dy: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(0f, dy)
    block()
    drawContext.transform.translate(0f, -dy)
}

private fun DrawScope.drawFace(mood: Mood, w: Float, h: Float, ink: Color, blink: Float) {
    val le = Offset(w * 0.4f, h * 0.43f)
    val re = Offset(w * 0.6f, h * 0.43f)
    val eye = w * 0.055f
    val line = Stroke(w * 0.035f, cap = StrokeCap.Round)
    when (mood) {
        Mood.HAPPY, Mood.CHEER -> {
            // closed, smiling eyes: ^ ^
            for (c in listOf(le, re)) {
                val p = Path().apply {
                    moveTo(c.x - eye, c.y + eye * 0.4f)
                    quadraticTo(c.x, c.y - eye * 1.1f, c.x + eye, c.y + eye * 0.4f)
                }
                drawPath(p, ink, style = line)
            }
            // open smile
            val m = Path().apply {
                moveTo(w * 0.42f, h * 0.52f)
                quadraticTo(w * 0.5f, h * 0.62f, w * 0.58f, h * 0.52f)
                close()
            }
            drawPath(m, ink)
        }
        Mood.SAD -> {
            for (c in listOf(le, re)) drawCircle(ink, eye * 0.8f, c + Offset(0f, eye * 0.5f))
            // worried brows
            drawLine(ink, le + Offset(-eye, -eye * 1.2f), le + Offset(eye * 0.8f, -eye * 0.6f), strokeWidth = w * 0.025f, cap = StrokeCap.Round)
            drawLine(ink, re + Offset(eye, -eye * 1.2f), re + Offset(-eye * 0.8f, -eye * 0.6f), strokeWidth = w * 0.025f, cap = StrokeCap.Round)
            val m = Path().apply {
                moveTo(w * 0.44f, h * 0.57f)
                quadraticTo(w * 0.5f, h * 0.52f, w * 0.56f, h * 0.57f)
            }
            drawPath(m, ink, style = line)
        }
        Mood.THINKING -> {
            drawCircle(ink, eye, le + Offset(eye * 0.4f, -eye * 0.4f))
            drawCircle(ink, eye, re + Offset(eye * 0.4f, -eye * 0.4f))
            drawLine(ink, Offset(w * 0.45f, h * 0.56f), Offset(w * 0.56f, h * 0.55f), strokeWidth = w * 0.03f, cap = StrokeCap.Round)
        }
        Mood.NEUTRAL -> {
            for (c in listOf(le, re)) {
                drawOval(ink, Offset(c.x - eye, c.y - eye * blink), Size(eye * 2, eye * 2 * blink))
                if (blink > 0.5f) drawCircle(Color.White, eye * 0.35f, c + Offset(eye * 0.35f, -eye * 0.35f))
            }
            val m = Path().apply {
                moveTo(w * 0.44f, h * 0.53f)
                quadraticTo(w * 0.5f, h * 0.58f, w * 0.56f, h * 0.53f)
            }
            drawPath(m, ink, style = line)
        }
    }
}

private fun DrawScope.sparkles(w: Float, h: Float, color: Color, phase: Float) {
    val spots = listOf(Offset(w * 0.1f, h * 0.18f), Offset(w * 0.9f, h * 0.22f), Offset(w * 0.86f, h * 0.62f), Offset(w * 0.12f, h * 0.6f))
    spots.forEachIndexed { i, c ->
        val s = w * (0.035f + 0.02f * sin((phase + i * 0.3f) * PI.toFloat()))
        rotate(45f * i, c) {
            for (k in 0 until 4) {
                val a = (k * 90f) * PI.toFloat() / 180f
                drawLine(color, c, c + Offset(cos(a) * s * 1.6f, sin(a) * s * 1.6f), strokeWidth = w * 0.02f, cap = StrokeCap.Round)
            }
        }
    }
}
