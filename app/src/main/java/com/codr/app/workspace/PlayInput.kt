package com.codr.app.workspace

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs
import kotlin.math.sqrt

/** What a finger is doing in the 3D view. */
private class Finger(val item: GuiItem?, val start: Offset, val time: Long, val number: Int) {
    var moved = 0f
    var at = start
}

/**
 * Every touch on the 3D view: the game's buttons, boxes and scrolling lists first, then the camera.
 * Tells the runtime with the "touch", "g", "scroll" and "focus" events screen.luau listens for.
 */
suspend fun PointerInputScope.playTouches(
    camera: Camera,
    page: () -> GuiPage,
    /** Taps that reach the world: a part, or something on a sign. */
    onWorldTap: (Offset) -> Unit,
    onPressed: (Int) -> Unit,
    onHold: (Boolean) -> Unit,
    send: (String) -> Unit,
) {
    var count = 0
    awaitEachGesture {
        val fingers = HashMap<PointerId, Finger>()
        do {
            val event = awaitPointerEvent()
            val looking = ArrayList<PointerId>()
            for (c in event.changes) {
                val x = c.position.x / density
                val y = c.position.y / density
                if (c.changedToDown() && !c.isConsumed) {
                    val item = page().hit(x, y)
                    val f = Finger(item, c.position, c.uptimeMillis, ++count)
                    fingers[c.id] = f
                    send("touch ${f.number} b $x $y ${if (item != null) 1 else 0} ${item?.id ?: 0}")
                    if (item?.isButton == true) { send("g ${item.id} down"); onPressed(item.id) }
                    if (item == null) onHold(true)
                    c.consume()
                    continue
                }
                val f = fingers[c.id] ?: continue
                if (c.changedToUp()) {
                    fingers.remove(c.id)
                    val item = f.item
                    val quick = f.moved < 18f * density / 2.5f && c.uptimeMillis - f.time < 350
                    send("touch ${f.number} e $x $y ${if (item != null) 1 else 0}")
                    if (item?.isButton == true) {
                        send("g ${item.id} up")
                        if (item.holds(x, y)) send("g ${item.id} click")
                    } else if (item?.kind == "box" && quick) {
                        send("focus ${item.id}")
                    } else if (item == null) {
                        if (fingers.values.none { it.item == null }) onHold(false)
                        if (quick) { send("taps $x $y 0"); onWorldTap(c.position) }
                    }
                    if (item != null) onPressed(0)
                    c.consume()
                } else if (c.pressed) {
                    val d = c.positionChange()
                    if (d != Offset.Zero) {
                        f.moved += abs(d.x) + abs(d.y)
                        send("touch ${f.number} c $x $y ${if (f.item != null) 1 else 0}")
                        if (f.item?.kind == "scroll") send("scroll ${f.item.id} ${-d.x / density} ${-d.y / density}")
                        f.at = c.position
                        c.consume()
                    }
                    if (f.item == null) looking += c.id
                }
            }
            val moving = event.changes.filter { it.id in looking }
            if (moving.size == 1) {
                val d = moving[0].position - moving[0].previousPosition
                camera.orbit(d.x * 2.5f / density, d.y * 2.5f / density)
            } else if (moving.size >= 2) {
                val (a, b) = moving
                fun apart(p: Offset, q: Offset) = sqrt((p.x - q.x) * (p.x - q.x) + (p.y - q.y) * (p.y - q.y)).coerceAtLeast(1f)
                camera.zoom(apart(a.position, b.position) / apart(a.previousPosition, b.previousPosition))
                val mid = (a.position - a.previousPosition + b.position - b.previousPosition) / 2f
                camera.pan(mid.x, mid.y)
            }
        } while (event.changes.any { it.pressed })
        onPressed(0)
    }
}

/** Finds what a tap in the world lands on: an item on a sign or billboard, or a part. */
fun worldTap(scene: Scene, camera: Camera, page: GuiPage, at: Offset, width: Int, height: Int, density: Float): Pair<GuiItem?, Int?> {
    val o = DoubleArray(3)
    val d = DoubleArray(3)
    camera.ray(at.x, at.y, width, height, o, d)
    val parts = scene.snapshot().associateBy { it.id }
    val picked = scene.pick(o, d)
    val stop = picked?.let { id -> scene.distance(o, d, id) } ?: Double.MAX_VALUE
    val frame = camera.frame()
    var best: GuiItem? = null
    var bestAt = Double.MAX_VALUE
    for (p in page.panels) {
        val place = panelPlace(p, parts[p.part] ?: continue, frame, camera.fov, height / density) ?: continue
        val r = place.right; val s = place.down; val c = place.corner
        val n = doubleArrayOf((r[1] * s[2] - r[2] * s[1]).toDouble(), (r[2] * s[0] - r[0] * s[2]).toDouble(), (r[0] * s[1] - r[1] * s[0]).toDouble())
        val slope = n[0] * d[0] + n[1] * d[1] + n[2] * d[2]
        if (abs(slope) < 1e-9 || (!p.billboard && slope < 0)) continue // edge on, or from behind
        val t = (0..2).sumOf { (c[it] - o[it]) * n[it] } / slope
        if (t < 0 || t > bestAt || (!p.onTop && t > stop + 0.3)) continue
        val h = DoubleArray(3) { o[it] + d[it] * t - c[it] }
        val u = (0..2).sumOf { h[it] * r[it] } / (0..2).sumOf { (r[it] * r[it]).toDouble() }
        val v = (0..2).sumOf { h[it] * s[it] } / (0..2).sumOf { (s[it] * s[it]).toDouble() }
        val item = GuiPage.hit(p.items, (u * p.width).toFloat(), (v * p.height).toFloat()) ?: continue
        best = item
        bestAt = t
    }
    return best to picked
}
