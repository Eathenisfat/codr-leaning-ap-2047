package com.codr.app.workspace

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The walking character in play mode. Movement works like a Roblox character: you move at
 * WalkSpeed instantly (no sliding), gravity pulls you down, and you can step up small ledges.
 * The body is treated as an upright box 2 wide, 5 tall, 2 deep for collisions.
 *
 * Positions are of the HumanoidRootPart, which sits 3 studs above the feet.
 */
class CharacterSim(
    /** Part ids the Luau runtime gave the body parts, in shim.luau `bodyLayout` order. */
    val ids: IntArray,
    x: Double, y: Double, z: Double,
) {
    val pos = doubleArrayOf(x, y, z)
    val vel = DoubleArray(3)
    var facing = 0.0 // radians around Y; 0 = looking towards -Z
    var walkSpeed = 16.0
    var jumpPower = 50.0
    var health = 100.0
    var maxHealth = 100.0
    var alive = true
    var grounded = false
    var walkCycle = 0.0
    var fell = false

    // input, set from the UI thread, already turned into world directions
    @Volatile var inputX = 0.0
    @Volatile var inputZ = 0.0
    @Volatile var jumpHeld = false

    val moveX get() = if (alive) inputX else 0.0
    val moveZ get() = if (alive) inputZ else 0.0

    fun step(dt: Double, parts: Collection<Part>, gravity: Double) {
        if (!alive) return
        val mx = inputX
        val mz = inputZ
        vel[0] = mx * walkSpeed
        vel[2] = mz * walkSpeed
        if (mx * mx + mz * mz > 0.01) {
            facing = atan2(-mx, -mz)
            walkCycle += dt * walkSpeed * 0.55
        } else {
            walkCycle *= 0.8
        }
        if (grounded && jumpHeld && jumpPower > 0) {
            vel[1] = jumpPower
            grounded = false
        }
        // average of start and end speed: exact for constant gravity, so jumps reach the right height
        val vy0 = vel[1]
        vel[1] = max(vy0 - gravity * dt, -250.0)
        val vyAvg = (vy0 + vel[1]) / 2

        // small sub-steps so fast falls don't pass through thin parts
        val travel = (abs(vel[0]) + abs(vyAvg) + abs(vel[2])) * dt
        val n = max(1, ceil(travel / 0.4).toInt())
        val h = dt / n
        grounded = false
        repeat(n) {
            moveAxis(0, vel[0] * h, parts)
            moveAxis(2, vel[2] * h, parts)
            moveAxis(1, vyAvg * h, parts)
        }
        if (pos[1] < -100) fell = true
    }

    private val he = DoubleArray(3)

    // character box: x/z ±1, y from -3 (feet) to +2 (top of head)
    private fun overlaps(p: Part): Boolean {
        p.halfExtents(he)
        return abs(pos[0] - p.pos[0]) < 1 + he[0] &&
            abs(pos[2] - p.pos[2]) < 1 + he[2] &&
            pos[1] - 3 < p.pos[1] + he[1] && pos[1] + 2 > p.pos[1] - he[1]
    }

    private fun moveAxis(axis: Int, amount: Double, parts: Collection<Part>) {
        if (amount == 0.0) return
        pos[axis] += amount
        for (p in parts) {
            if (!p.canCollide || p.isCharacter || !overlaps(p)) continue
            p.halfExtents(he)
            val top = p.pos[1] + he[1]
            val bottom = p.pos[1] - he[1]
            if (axis == 1) {
                if (amount < 0) {
                    pos[1] = top + 3
                    grounded = true
                } else {
                    pos[1] = bottom - 2
                }
                vel[1] = 0.0
            } else {
                val feet = pos[1] - 3
                // step up onto ledges up to 1.2 studs high, if there's room above
                if (top - feet in 0.0..1.2 && grounded.or(vel[1] <= 0)) {
                    val old = pos[1]
                    pos[1] = top + 3 + 0.01
                    if (parts.none { it !== p && it.canCollide && !it.isCharacter && overlaps(it) }) continue
                    pos[1] = old
                }
                // push back out along this axis
                pos[axis] = if (amount > 0) p.pos[axis] - he[axis] - 1 - 1e-4 else p.pos[axis] + he[axis] + 1 + 1e-4
            }
        }
    }

    /** Parts the character is touching right now, for Touched events. Returns (bodyPartId, partId). */
    fun contacts(parts: Collection<Part>, out: MutableList<Pair<Int, Int>>) {
        if (!alive) return
        for (p in parts) {
            if (p.isCharacter) continue
            p.halfExtents(he)
            val pad = 0.08
            val touching = abs(pos[0] - p.pos[0]) < 1 + he[0] + pad &&
                abs(pos[2] - p.pos[2]) < 1 + he[2] + pad &&
                pos[1] - 3 - pad < p.pos[1] + he[1] && pos[1] + 2 + pad > p.pos[1] - he[1]
            if (!touching) continue
            // a part under the feet is touched by a leg; anything else by the torso
            val feetContact = p.pos[1] + he[1] <= pos[1] - 2.5
            out.add((if (feetContact) ids[5] else ids[2]) to p.id)
        }
    }

    /** World-space body parts for drawing and for scripts reading their positions. */
    fun bodyParts(): List<Part> {
        val swing = if (grounded || vel[1] > 0) sin(walkCycle) * 0.75 else 0.35
        val cosF = cos(facing)
        val sinF = sin(facing)
        fun place(id: Int, lx: Double, ly: Double, sx: Double, sy: Double, sz: Double,
                  color: FloatArray, pivotY: Double = 0.0, angle: Double = 0.0, transparent: Boolean = false): Part {
            // rotate a limb around its shoulder/hip (local X axis), then turn the whole body by `facing`
            val c = cos(angle)
            val s = sin(angle)
            val dy = -pivotY
            // offset of the limb centre from the pivot after swinging
            val oy = dy * c
            val oz = dy * s
            val localY = ly + pivotY + oy
            val localZ = oz
            // computed out here: inside `apply` below, `pos` would mean the new Part's position
            val wx = pos[0] + lx * cosF + localZ * sinF
            val wy = pos[1] + localY
            val wz = pos[2] - lx * sinF + localZ * cosF
            return Part(id).apply {
                isCharacter = true
                this.pos[0] = wx; this.pos[1] = wy; this.pos[2] = wz
                size[0] = sx; size[1] = sy; size[2] = sz
                // R = Ry(facing) * Rx(angle)
                rot[0] = cosF; rot[1] = sinF * s; rot[2] = sinF * c
                rot[3] = 0.0; rot[4] = c; rot[5] = -s
                rot[6] = -sinF; rot[7] = cosF * s; rot[8] = cosF * c
                color.copyInto(this.color)
                transparency = if (transparent) 1f else 0f
            }
        }
        return listOf(
            place(ids[0], 0.0, 0.0, 2.0, 2.0, 1.0, SKIN, transparent = true),
            place(ids[1], 0.0, 1.5, 2.0, 1.0, 1.0, SKIN),
            place(ids[2], 0.0, 0.0, 2.0, 2.0, 1.0, SHIRT),
            place(ids[3], -1.5, 0.0, 1.0, 2.0, 1.0, SKIN, pivotY = 1.0, angle = swing),
            place(ids[4], 1.5, 0.0, 1.0, 2.0, 1.0, SKIN, pivotY = 1.0, angle = -swing),
            place(ids[5], -0.5, -2.0, 1.0, 2.0, 1.0, PANTS, pivotY = 1.0, angle = -swing),
            place(ids[6], 0.5, -2.0, 1.0, 2.0, 1.0, PANTS, pivotY = 1.0, angle = swing),
        )
    }

    companion object {
        // our own colours (not Roblox's default avatar)
        val SKIN = floatArrayOf(0.93f, 0.78f, 0.62f)
        val SHIRT = floatArrayOf(0.88f, 0.36f, 0.2f)
        val PANTS = floatArrayOf(0.2f, 0.25f, 0.33f)
    }
}

/** Turns a joystick vector into a world direction relative to where the camera looks. */
fun cameraRelative(camera: Camera, jx: Float, jy: Float): Pair<Double, Double> {
    val yaw = camera.yaw.toDouble()
    // forward = from camera towards target, flattened
    val fx = -sin(yaw); val fz = -cos(yaw)
    val rx = cos(yaw); val rz = -sin(yaw)
    var x = rx * jx + fx * -jy
    var z = rz * jx + fz * -jy
    val len = sqrt(x * x + z * z)
    if (len > 1) { x /= len; z /= len }
    return x to z
}
