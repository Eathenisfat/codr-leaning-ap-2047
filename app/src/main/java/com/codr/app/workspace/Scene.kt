package com.codr.app.workspace

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Shapes, numbered like Enum.PartType in the Luau runtime. */
object Shape {
    const val BALL = 0
    const val BLOCK = 1
    const val CYLINDER = 2
    const val WEDGE = 3
    const val CORNER_WEDGE = 4
}

class Part(val id: Int) {
    var shape = Shape.BLOCK
    val pos = DoubleArray(3)
    val size = doubleArrayOf(4.0, 1.0, 2.0)
    val rot = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0) // row major
    val color = floatArrayOf(0.64f, 0.63f, 0.65f)
    var transparency = 0f
    var anchored = false
    var canCollide = true
    var isCharacter = false
    val vel = DoubleArray(3)

    /** Half size of the axis-aligned box around the (possibly rotated) part. */
    fun halfExtents(out: DoubleArray) {
        for (i in 0..2) {
            out[i] = 0.5 * (abs(rot[i * 3]) * size[0] + abs(rot[i * 3 + 1]) * size[1] + abs(rot[i * 3 + 2]) * size[2])
        }
    }

    fun copy(): Part = Part(id).also {
        it.shape = shape
        pos.copyInto(it.pos); size.copyInto(it.size); rot.copyInto(it.rot); color.copyInto(it.color)
        it.transparency = transparency; it.anchored = anchored; it.canCollide = canCollide
        it.isCharacter = isCharacter
    }
}

/**
 * The parts a 3D script has made, plus a very small physics simulation: gravity, boxes pushing
 * each other apart, and Touched events. Rotation is ignored for collisions (boxes stay upright),
 * which is good enough for learning but not the same as Roblox's physics.
 */
class Scene {
    private val parts = LinkedHashMap<Int, Part>()
    private val touching = HashSet<Long>()
    private val newTouches = ArrayList<Int>()
    var gravity = 196.2
    @Volatile var version = 0
        private set

    init {
        // an empty baseplate so the view isn't just sky before the first run
        update(-1, doubleArrayOf(1.0, 0.0, -8.0, 0.0, 512.0, 16.0, 512.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0,
            91 / 255.0, 93 / 255.0, 105 / 255.0, 0.0, 1.0, 1.0, 1.0))
    }

    /** The walking character in play mode, or null. */
    @Volatile var character: CharacterSim? = null
        private set
    private val charTouching = HashSet<Long>()

    @Synchronized
    fun clear() {
        character = null
        charTouching.clear()
        parts.clear()
        touching.clear()
        newTouches.clear()
        version++
    }

    /** Called from the script thread. Field order matches codr::PART_FIELDS. */
    @Synchronized
    fun update(id: Int, f: DoubleArray) {
        val p = parts.getOrPut(id) { Part(id) }
        p.shape = f[0].toInt()
        val setPos = f[22] != 0.0
        if (setPos || p.anchored || f[20] != 0.0) {
            p.pos[0] = f[1]; p.pos[1] = f[2]; p.pos[2] = f[3]
            for (i in 0..8) p.rot[i] = f[7 + i]
            if (setPos) p.vel.fill(0.0)
        }
        p.size[0] = f[4]; p.size[1] = f[5]; p.size[2] = f[6]
        p.color[0] = f[16].toFloat(); p.color[1] = f[17].toFloat(); p.color[2] = f[18].toFloat()
        p.transparency = f[19].toFloat()
        p.anchored = f[20] != 0.0
        p.canCollide = f[21] != 0.0
        version++
    }

    @Synchronized
    fun remove(id: Int) {
        parts.remove(id)
        touching.removeAll { (it shr 32).toInt() == id || it.toInt() == id }
        version++
    }

    @Synchronized
    fun position(id: Int): DoubleArray? {
        parts[id]?.let { return it.pos.copyOf() }
        val c = character ?: return null
        if (id !in c.ids) return null
        return c.bodyParts().firstOrNull { it.id == id }?.pos
    }

    /** Commands from the Luau runtime about the character (see shim.luau). */
    @Synchronized
    fun charCommand(cmd: String, a: DoubleArray): DoubleArray? {
        when (cmd) {
            "spawn" -> {
                character = CharacterSim(IntArray(7) { a[3 + it].toInt() }, a[0], a[1], a[2])
                charTouching.clear()
                version++
            }
            "stats" -> character?.apply {
                walkSpeed = a[0]; jumpPower = a[1]; health = a[2]; maxHealth = a[3]
            }
            "die" -> character?.apply {
                alive = false
                health = 0.0
                vel.fill(0.0)
            }
            "move" -> character?.apply {
                pos[0] = a[0]; pos[1] = a[1]; pos[2] = a[2]
                vel.fill(0.0)
                fell = false
                version++
            }
            "poll" -> {
                val c = character ?: return doubleArrayOf(0.0, 0.0, 0.0)
                val fell = c.fell
                c.fell = false
                return doubleArrayOf(if (fell) 1.0 else 0.0, c.moveX, c.moveZ)
            }
        }
        return null
    }

    @Synchronized
    fun pollTouches(): IntArray {
        val out = newTouches.toIntArray()
        newTouches.clear()
        return out
    }

    /** The part a ray hits first (not the character, not invisible parts), or null. */
    @Synchronized
    fun pick(o: DoubleArray, d: DoubleArray, maxDistance: Double = 1000.0): Int? {
        var best: Int? = null
        var bestT = maxDistance
        for (p in parts.values) {
            if (p.transparency >= 0.99f || p.id < 0) continue
            val t = rayHit(o, d, p) ?: continue
            if (t < bestT) { bestT = t; best = p.id }
        }
        return best
    }

    /** Slab test in the part's own (rotated) space. */
    private fun rayHit(o: DoubleArray, d: DoubleArray, p: Part): Double? {
        val r = p.rot
        val px = o[0] - p.pos[0]; val py = o[1] - p.pos[1]; val pz = o[2] - p.pos[2]
        val lo = doubleArrayOf(r[0] * px + r[3] * py + r[6] * pz, r[1] * px + r[4] * py + r[7] * pz, r[2] * px + r[5] * py + r[8] * pz)
        val ld = doubleArrayOf(r[0] * d[0] + r[3] * d[1] + r[6] * d[2], r[1] * d[0] + r[4] * d[1] + r[7] * d[2], r[2] * d[0] + r[5] * d[1] + r[8] * d[2])
        var tmin = Double.NEGATIVE_INFINITY
        var tmax = Double.POSITIVE_INFINITY
        for (k in 0..2) {
            val h = p.size[k] / 2
            if (kotlin.math.abs(ld[k]) < 1e-9) {
                if (lo[k] < -h || lo[k] > h) return null
            } else {
                var t1 = (-h - lo[k]) / ld[k]
                var t2 = (h - lo[k]) / ld[k]
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                tmin = maxOf(tmin, t1)
                tmax = minOf(tmax, t2)
                if (tmin > tmax) return null
            }
        }
        if (tmax < 0) return null
        return maxOf(tmin, 0.0)
    }

    /** A copy the renderer can draw without holding the lock. Includes the character's body. */
    @Synchronized
    fun snapshot(): List<Part> {
        val list = parts.values.mapTo(ArrayList()) { it.copy() }
        character?.takeIf { it.alive }?.let { list.addAll(it.bodyParts()) }
        return list
    }

    @Synchronized
    fun step(dtIn: Double) {
        val dt = min(dtIn, 1.0 / 30)
        if (dt <= 0) return
        val list = parts.values.toList()
        val dynamic = list.filter { !it.anchored }
        stepCharacter(dt, list)
        if (dynamic.isEmpty() && touching.isEmpty()) return
        for (p in dynamic) {
            p.vel[1] -= gravity * dt
            for (i in 0..2) p.pos[i] += p.vel[i] * dt
            // Roblox removes parts that fall too far; we just stop them
            if (p.pos[1] < -500) {
                p.pos[1] = -500.0; p.vel.fill(0.0)
            }
        }
        val ha = DoubleArray(3)
        val hb = DoubleArray(3)
        val nowTouching = HashSet<Long>()
        // a few passes so stacks settle
        repeat(3) { pass ->
            for (i in list.indices) {
                val a = list[i]
                for (j in i + 1 until list.size) {
                    val b = list[j]
                    if (a.anchored && b.anchored) continue
                    a.halfExtents(ha)
                    b.halfExtents(hb)
                    var minPen = Double.MAX_VALUE
                    var axis = -1
                    var overlapAll = true
                    for (k in 0..2) {
                        val d = b.pos[k] - a.pos[k]
                        val pen = ha[k] + hb[k] - abs(d)
                        if (pen < -0.02) { overlapAll = false; break }
                        if (pen < minPen) { minPen = pen; axis = k }
                    }
                    if (!overlapAll) continue
                    if (pass == 0) nowTouching.add(pairKey(a.id, b.id))
                    if (!a.canCollide || !b.canCollide || minPen <= 0) continue
                    val dir = if (b.pos[axis] >= a.pos[axis]) 1.0 else -1.0
                    when {
                        a.anchored -> push(b, axis, dir * minPen)
                        b.anchored -> push(a, axis, -dir * minPen)
                        else -> {
                            push(a, axis, -dir * minPen / 2)
                            push(b, axis, dir * minPen / 2)
                        }
                    }
                }
            }
        }
        // friction for things resting on something
        for (p in dynamic) {
            if (abs(p.vel[1]) < 0.5) {
                val f = max(0.0, 1.0 - 6 * dt)
                p.vel[0] *= f; p.vel[2] *= f
            }
        }
        for (key in nowTouching) if (key !in touching) {
            newTouches.add((key shr 32).toInt())
            newTouches.add(key.toInt())
        }
        touching.clear()
        touching.addAll(nowTouching)
        if (dynamic.isNotEmpty()) version++
    }

    private fun stepCharacter(dt: Double, list: List<Part>) {
        val c = character ?: return
        c.step(dt, list, gravity)
        val now = ArrayList<Pair<Int, Int>>()
        c.contacts(list, now)
        val keys = HashSet<Long>()
        for ((body, part) in now) {
            val key = (body.toLong() shl 32) or (part.toLong() and 0xffffffffL)
            keys.add(key)
            if (key !in charTouching) {
                newTouches.add(body)
                newTouches.add(part)
            }
        }
        charTouching.clear()
        charTouching.addAll(keys)
        version++
    }

    private fun push(p: Part, axis: Int, amount: Double) {
        p.pos[axis] += amount
        // stop moving into the thing we hit
        if (p.vel[axis] * amount < 0) p.vel[axis] = 0.0
    }

    private fun pairKey(a: Int, b: Int): Long {
        val lo = min(a, b)
        val hi = max(a, b)
        return (lo.toLong() shl 32) or (hi.toLong() and 0xffffffffL)
    }
}
