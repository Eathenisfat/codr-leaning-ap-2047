package com.codr.app.workspace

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
    var reflectance = 0f
    /** Enum.Material's number. */
    var material = 256
    var anchored = false
    var canCollide = true
    var isCharacter = false
    var head = false

    fun place(t: DoubleArray, at: Int = 0) {
        for (i in 0..2) pos[i] = t[at + i]
        for (i in 0..8) rot[i] = t[at + 3 + i]
    }

    fun copy(): Part = Part(id).also {
        it.shape = shape
        pos.copyInto(it.pos); size.copyInto(it.size); rot.copyInto(it.rot); color.copyInto(it.color)
        it.transparency = transparency; it.reflectance = reflectance; it.material = material
        it.anchored = anchored; it.canCollide = canCollide; it.isCharacter = isCharacter; it.head = head
    }
}

/** What world.cpp calls the terrain where a part's id would go. */
private const val TERRAIN = -2

/**
 * The parts a 3D script has made. How they look is kept here; how they move is worked out by
 * [Physics]. The script thread changes things, the renderer's thread steps and draws them.
 */
class Scene(private val physics: Physics? = Physics.open()) {
    val stage = Stage()
    private val parts = LinkedHashMap<Int, Part>()

    /** The walking character in play mode, or null. */
    @Volatile var character: PlayerCharacter? = null
        private set

    /** True while scripts run. Like in Roblox, nothing moves until they wait. */
    private var busy = false
    private var owed = 0.0
    /** While building, nothing falls. */
    @Volatile var still = false

    init {
        // an empty baseplate so the view isn't just sky before the first run
        update(-1, doubleArrayOf(1.0, 0.0, -8.0, 0.0, 512.0, 16.0, 512.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0,
            91 / 255.0, 93 / 255.0, 105 / 255.0, 0.0, 1.0, 1.0, 1.0))
    }

    @Synchronized
    fun clear() {
        character = null
        looks.clear()
        stage.clear()
        busy = false
        parts.clear()
        physics?.clear()
    }

    @Synchronized
    fun close() {
        parts.clear()
        physics?.close()
    }

    /** Called from the script thread. Field order matches codr::PartField. */
    @Synchronized
    fun update(id: Int, f: DoubleArray) {
        val fresh = id !in parts
        val p = parts.getOrPut(id) { Part(id) }
        p.shape = f[0].toInt()
        if (fresh || f[22] != 0.0) {
            for (i in 0..2) p.pos[i] = f[1 + i]
            for (i in 0..8) p.rot[i] = f[7 + i]
        }
        p.size[0] = f[4]; p.size[1] = f[5]; p.size[2] = f[6]
        p.color[0] = f[16].toFloat(); p.color[1] = f[17].toFloat(); p.color[2] = f[18].toFloat()
        p.transparency = f[19].toFloat()
        p.anchored = f[20] != 0.0
        p.canCollide = f[21] != 0.0
        if (f.size > 23) p.material = f[23].toInt()
        if (f.size > 31) p.reflectance = f[31].toFloat()
        physics?.setPart(id, f)
    }

    @Synchronized
    fun remove(id: Int) {
        parts.remove(id)
        physics?.removePart(id)
    }

    @Synchronized
    fun transform(id: Int): DoubleArray? {
        physics?.transform(id)?.let { return it }
        val p = parts[id] ?: return null
        return p.pos + p.rot
    }

    @Synchronized
    fun position(id: Int): DoubleArray? = transform(id)?.copyOf(3)

    /** Anything else the Luau runtime wants to do to the world (see World::command in world.cpp). */
    @Synchronized
    fun command(cmd: String, a: DoubleArray): DoubleArray? {
        when (cmd) {
            "busy" -> { busy = true; return null }
            "idle" -> { busy = false; return null }
            "spawn" -> character = PlayerCharacter(IntArray(7) { a[3 + it].toInt() }, a[0], a[1], a[2])
            "paint" -> {
                looks[a[0].toInt()] = Look(floatArrayOf(a[1].toFloat(), a[2].toFloat(), a[3].toFloat()), a[4].toFloat())
                return null
            }
            "stats" -> character?.apply { health = a[2]; maxHealth = a[3] }
            "die" -> character?.apply { alive = false; health = 0.0 }
        }
        return physics?.command(cmd, a)
    }

    @Synchronized
    fun pollTouches(): IntArray = physics?.pollTouches() ?: IntArray(0)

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

    /** How far you can see from a point before something solid is in the way, or null when nothing is. */
    @Synchronized
    fun clearView(x: Float, y: Float, z: Float, dir: FloatArray, distance: Float): Float? {
        val o = doubleArrayOf(x.toDouble(), y.toDouble(), z.toDouble())
        val d = DoubleArray(3) { dir[it].toDouble() }
        var best: Double? = null
        for (p in parts.values) {
            if (p.id < 0 || p.isCharacter || !p.canCollide || !p.anchored || p.transparency > 0.25f) continue
            val t = rayHit(o, d, p) ?: continue
            if (t < (best ?: distance.toDouble())) best = t
        }
        if (physics != null && physics.terrainVersion() > 0) {
            val hits = physics.command("ray", doubleArrayOf(o[0], o[1], o[2], d[0] * distance, d[1] * distance, d[2] * distance))
            // for each hit: what, how far along, and four numbers about the surface
            if (hits != null) for (i in 0 until hits.size / 6) if (hits[i * 6].toInt() == TERRAIN) {
                val t = hits[i * 6 + 1] * distance
                if (t < (best ?: distance.toDouble())) best = t
            }
        }
        return best?.toFloat()
    }

    /** How far along the ray a part is. */
    @Synchronized
    fun distance(o: DoubleArray, d: DoubleArray, id: Int): Double? = parts[id]?.let { rayHit(o, d, it) }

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
        if (character?.alive != true) return list
        val body = physics?.command("body") ?: return list
        for (i in 0 until body.size / 13) {
            list.add(Part(body[i * 13].toInt()).apply {
                isCharacter = true
                head = i == 1
                place(body, i * 13 + 1)
                val look = looks[id]
                val s = BODY_SIZES[i]
                for (k in 0..2) size[k] = s[k]
                look?.color?.copyInto(color)
                transparency = look?.transparency ?: if (i == 0) 1f else 0f
                material = 272
            })
        }
        return list
    }

    private class Look(val color: FloatArray, val transparency: Float)
    private val looks = HashMap<Int, Look>()

    @Synchronized
    fun step(dt: Double) {
        val physics = physics ?: return
        if (still) return
        if (busy) {
            owed = minOf(owed + dt, 0.1)
            return
        }
        character?.let { physics.command("input", doubleArrayOf(it.inputX, it.inputZ, if (it.jumpHeld) 1.0 else 0.0)) }
        physics.step(minOf(dt + owed, 0.1))
        owed = 0.0
        val m = physics.moving()
        for (i in 0 until m.size / 13) parts[m[i * 13].toInt()]?.place(m, i * 13 + 1)
        character?.let { c ->
            val p = physics.command("player")
            if (p.size >= 3) for (i in 0..2) c.pos[i] = p[i]
        }
    }

    /** Terrain pieces that changed since [since], and the version to ask with next time. */
    @Synchronized
    fun terrain(since: Int): Pair<Int, Map<Int, FloatArray>>? {
        val physics = physics ?: return null
        val now = physics.terrainVersion()
        if (now == since) return null
        return now to physics.terrainChanges(since).associateWith { physics.terrainMesh(it) }
    }

    private companion object {
        val BODY_SIZES = arrayOf(
            doubleArrayOf(2.0, 2.0, 1.0), doubleArrayOf(2.0, 1.0, 1.0), doubleArrayOf(2.0, 2.0, 1.0),
            doubleArrayOf(1.0, 2.0, 1.0), doubleArrayOf(1.0, 2.0, 1.0), doubleArrayOf(1.0, 2.0, 1.0), doubleArrayOf(1.0, 2.0, 1.0),
        )
    }
}
