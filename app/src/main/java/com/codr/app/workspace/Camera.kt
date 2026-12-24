package com.codr.app.workspace

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Orbit camera, or wherever a script puts it. Read and written from the UI thread and the GL thread. */
class Camera {
    @Volatile var yaw = 0.7f
    @Volatile var pitch = 0.45f
    @Volatile var distance = 60f
    @Volatile var targetX = 0f
    @Volatile var targetY = 4f
    @Volatile var targetZ = 0f
    @Volatile var fov = 55f
    /** Set while playing: the camera keeps the character in the middle. */
    @Volatile var follow = false
    /** A part to follow in place of the character (Camera.CameraSubject). */
    @Volatile var subject: Int? = null
    /** Position and rotation rows from a script (CameraType Scriptable), or null. */
    @Volatile var script: FloatArray? = null
    @Volatile var minDistance = 5f
    @Volatile var maxDistance = 400f
    @Volatile var width = 1
    @Volatile var height = 1

    /** While following: how far back the camera can go before something is in the way. */
    @Volatile var room = 400f
    private val away get() = if (follow) minOf(distance, room) else distance
    /** So close that the character would fill the screen. */
    val inside get() = script == null && follow && away < 1.5f
    val firstPerson get() = script == null && follow && distance < 1.5f

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.008f
        pitch = (pitch + dy * 0.008f).coerceIn(lowest(), 1.5f)
    }

    fun zoom(factor: Float) {
        distance = (distance / factor).coerceIn(minDistance, maxDistance)
        pitch = maxOf(pitch, lowest())
    }

    /** While building, the camera stays above the ground: from below you'd see nothing but its dark underside. */
    private fun lowest() = if (follow) -1.35f else asin(((1f - targetY) / distance).coerceIn(-0.2f, 0.2f))

    /** Moves the target in the camera's ground plane. */
    fun pan(dx: Float, dy: Float) {
        if (follow) return
        val s = distance * 0.0025f
        val rx = cos(yaw)
        val rz = -sin(yaw)
        val fx = sin(yaw)
        val fz = cos(yaw)
        targetX += (-dx * rx + dy * fx) * s
        targetZ += (-dx * rz + dy * fz) * s
    }

    fun reset() {
        yaw = 0.7f; pitch = 0.45f; distance = 60f; fov = 55f
        targetX = 0f; targetY = 4f; targetZ = 0f
        script = null; subject = null; minDistance = 5f; maxDistance = 400f
    }

    /** What stage.luau says about the camera. */
    fun command(data: String) {
        val f = data.split('\t')
        fov = f[1].toFloatOrNull()?.coerceIn(1f, 120f) ?: 55f
        if (f[0] == "script") {
            val s = f[2].numbers()
            if (s.size == 12) script = s
        } else {
            script?.let { s ->
                // carry on looking the way the script did
                yaw = atan2(s[5], s[11])
                pitch = asin(s[8].coerceIn(-1f, 1f))
            }
            script = null
            subject = f[2].toIntOrNull()
            if (follow) {
                minDistance = f[4].toFloat()
                maxDistance = maxOf(f[5].toFloat(), minDistance)
                distance = if (f[3] == "1") minDistance else distance.coerceIn(minDistance, maxDistance)
            }
        }
    }

    /** From what we look at towards the camera. */
    fun back() = floatArrayOf(cos(pitch) * sin(yaw), sin(pitch), cos(pitch) * cos(yaw))

    /** Where the camera is and its rotation, row by row, like a CFrame. */
    fun frame(): FloatArray {
        script?.let { return it }
        val cy = cos(yaw); val sy = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        // back points from what we look at towards the camera
        val bx = cp * sy; val bz = cp * cy
        val d = away
        return floatArrayOf(
            targetX + bx * d, targetY + sp * d, targetZ + bz * d,
            cy, -sp * sy, bx,
            0f, cp, sp,
            -sy, -sp * cy, bz,
        )
    }

    /** The view matrix for OpenGL. */
    fun view(m: FloatArray, f: FloatArray) {
        for (c in 0..2) for (r in 0..2) m[c * 4 + r] = f[3 + c * 3 + r]
        for (r in 0..2) m[12 + r] = -(f[3 + r] * f[0] + f[6 + r] * f[1] + f[9 + r] * f[2])
        m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
    }

    /** The ray from the camera through a point on screen (pixels). */
    fun ray(x: Float, y: Float, width: Int, height: Int, origin: DoubleArray, dir: DoubleArray) {
        val f = frame()
        val tall = tan(Math.toRadians(fov / 2.0))
        val nx = (2.0 * x / width - 1.0) * tall * width / height
        val ny = (1.0 - 2.0 * y / height) * tall
        for (i in 0..2) {
            origin[i] = f[i].toDouble()
            dir[i] = f[3 + i * 3] * nx + f[4 + i * 3] * ny - f[5 + i * 3]
        }
        val l = kotlin.math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        for (i in 0..2) dir[i] /= l
    }

    /** Where a point in the world is on screen (pixels), or null when it's behind the camera. */
    fun screen(x: Double, y: Double, z: Double): Pair<Float, Float>? {
        val f = frame()
        val d = doubleArrayOf(x - f[0], y - f[1], z - f[2])
        fun along(k: Int) = d[0] * f[3 + k] + d[1] * f[6 + k] + d[2] * f[9 + k]
        val depth = -along(2)
        if (depth < 0.1) return null
        val s = height / 2 / tan(Math.toRadians(fov / 2.0)) / depth
        return (width / 2 + along(0) * s).toFloat() to (height / 2 - along(1) * s).toFloat()
    }

    /** Which way "up" on the thumbstick goes, as an angle around the up axis. */
    fun heading(): Double = script?.let { atan2(it[5].toDouble(), it[11].toDouble()) } ?: yaw.toDouble()
}

/** The corner and the two edges (in studs) of a sign or billboard, where they are right now. */
class PanelPlace(val corner: FloatArray, val right: FloatArray, val down: FloatArray, val distance: Float)

fun panelPlace(p: GuiPanel, part: Part, cam: FloatArray, fov: Float, viewHeightDp: Float): PanelPlace? {
    if (p.width <= 0 || p.height <= 0) return null
    if (!p.billboard) {
        val h = FloatArray(3) { part.size[it].toFloat() / 2 }
        // facing the side: which way is right and which is down, as Roblox lays text on it
        val (corner, right, down) = when (p.face) {
            0 -> Triple(floatArrayOf(h[0], h[1], h[2]), floatArrayOf(0f, 0f, -2 * h[2]), floatArrayOf(0f, -2 * h[1], 0f))
            1 -> Triple(floatArrayOf(-h[0], h[1], -h[2]), floatArrayOf(2 * h[0], 0f, 0f), floatArrayOf(0f, 0f, 2 * h[2]))
            2 -> Triple(floatArrayOf(-h[0], h[1], h[2]), floatArrayOf(2 * h[0], 0f, 0f), floatArrayOf(0f, -2 * h[1], 0f))
            3 -> Triple(floatArrayOf(-h[0], h[1], -h[2]), floatArrayOf(0f, 0f, 2 * h[2]), floatArrayOf(0f, -2 * h[1], 0f))
            4 -> Triple(floatArrayOf(-h[0], -h[1], h[2]), floatArrayOf(2 * h[0], 0f, 0f), floatArrayOf(0f, 0f, -2 * h[2]))
            else -> Triple(floatArrayOf(h[0], h[1], -h[2]), floatArrayOf(-2 * h[0], 0f, 0f), floatArrayOf(0f, -2 * h[1], 0f))
        }
        val at = part.world(corner)
        return PanelPlace(at, part.turn(right), part.turn(down), 0f)
    }
    val at = part.world(p.offset)
    for (k in 0..2) at[k] += p.worldOffset[k]
    var depth = 0f
    for (k in 0..2) depth -= (at[k] - cam[k]) * cam[5 + k * 3]
    if (depth < 0.3f || (p.maxDistance > 0 && depth > p.maxDistance)) return null
    val perDp = if (p.inStuds) 1 / 50f else 2 * tan(Math.toRadians(fov / 2.0)).toFloat() * depth / viewHeightDp
    val w = p.width * perDp
    val h = p.height * perDp
    val right = FloatArray(3) { cam[3 + it * 3] * w }
    val down = FloatArray(3) { -cam[4 + it * 3] * h }
    val corner = FloatArray(3) {
        at[it] + cam[3 + it * 3] * p.viewOffset[0] + cam[4 + it * 3] * p.viewOffset[1] + cam[5 + it * 3] * p.viewOffset[2] - right[it] / 2 - down[it] / 2
    }
    return PanelPlace(corner, right, down, depth)
}
