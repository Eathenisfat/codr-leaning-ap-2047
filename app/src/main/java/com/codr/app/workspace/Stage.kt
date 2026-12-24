package com.codr.app.workspace

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Effects, lights and camera, as described line by line by stage.luau. */
class Emitter(f: List<String>) {
    val part = f[2].toInt()
    val at = f[3].numbers()
    val fillsPart = f[4] == "1"
    val on = f[5] == "1"
    val rate = f[6].toFloat()
    val life = f[7].toFloat()..max(f[7].toFloat(), f[8].toFloat())
    val speed = f[9].toFloat() to f[10].toFloat()
    val spread = f[11].toFloat() to f[12].toFloat()
    val accel = f[13].numbers()
    val drag = f[14].toFloat()
    val size = Track(f[15])
    val fade = Track(f[16])
    val color = Track(f[17])
    val glow = f[18].toFloat()
    val direction = f[19].toInt()
    val spin = f[20].toFloat() to f[21].toFloat()
    val locked = f[22] == "1"
    val look = f.getOrElse(23) { "" }
}

class Ribbon(f: List<String>, val trail: Boolean) {
    val part0 = f[2].toInt()
    val at0 = f[3].numbers()
    val part1 = f[4].toInt()
    val at1 = f[5].numbers()
    val width0 = if (trail) 0f else f[6].toFloat()
    val width1 = if (trail) 0f else f[7].toFloat()
    val curve0 = if (trail) 0f else f[8].toFloat()
    val curve1 = if (trail) 0f else f[9].toFloat()
    val segments = if (trail) 1 else f[10].toInt().coerceIn(1, 40)
    val lifetime = if (trail) f[6].toFloat() else 0f
    val color = Track(f[if (trail) 7 else 11])
    val fade = Track(f[if (trail) 8 else 12])
    val glow = f[if (trail) 9 else 13].toFloat()
    val on = !trail || f[10] == "1"
    val faceCamera = !trail && f[14] == "1"
}

class PartLight(f: List<String>) {
    val part = f[2].toInt()
    val at = f[3].numbers()
    val dir = f[5].numbers()
    val range = f[6].toFloat()
    val angle = f[7].toFloat()
    val brightness = f[8].toFloat()
    val color = f[9].numbers()
}

class Glow(f: List<String>) {
    val parts = f[2].split(',').mapNotNull { it.toIntOrNull() }
    val fill = f[3].numbers()
    val fillFade = f[4].toFloat()
    val outline = f[5].numbers()
    val outlineFade = f[6].toFloat()
}

class MeshLook(f: List<String>) {
    val kind = f[3]
    val scale = f[4].numbers()
    val offset = f[5].numbers()
    val mesh = f[6]
    val texture = f[7]
    val tint = f[8].numbers()
}

class Picture(f: List<String>) {
    val part = f[2].toInt()
    val face = f[3].toInt()
    val color = f[4].numbers()
    val fade = f[5].toFloat()
    val image = f[6]
    val tileU = f[7].toFloat()
    val tileV = f[8].toFloat()
}

/** A NumberSequence or ColorSequence. */
class Track(text: String) {
    private val keys = text.split(';').map { k -> k.split(':').map { it.toFloatOrNull() ?: 0f }.toFloatArray() }
    fun at(t: Float, k: Int = 1): Float {
        if (t <= keys[0][0]) return keys[0].getOrElse(k) { 0f }
        for (i in 1 until keys.size) {
            val b = keys[i]
            if (t <= b[0]) {
                val a = keys[i - 1]
                val f = if (b[0] > a[0]) (t - a[0]) / (b[0] - a[0]) else 1f
                return a.getOrElse(k) { 0f } * (1 - f) + b.getOrElse(k) { 0f } * f
            }
        }
        return keys.last().getOrElse(k) { 0f }
    }
}

internal fun String.numbers(): FloatArray = split(',').map { it.toFloatOrNull() ?: 0f }.toFloatArray()

class Effects(val emitters: Map<Int, Emitter>, val ribbons: Map<Int, Ribbon>, val lights: List<PartLight>, val glows: List<Glow>, val meshes: Map<Int, MeshLook>, val pictures: List<Picture>) {
    companion object {
        val NONE = Effects(emptyMap(), emptyMap(), emptyList(), emptyList(), emptyMap(), emptyList())
        fun parse(text: String): Effects {
            val emitters = HashMap<Int, Emitter>()
            val ribbons = HashMap<Int, Ribbon>()
            val lights = ArrayList<PartLight>()
            val glows = ArrayList<Glow>()
            val meshes = HashMap<Int, MeshLook>()
            val pictures = ArrayList<Picture>()
            for (line in text.lineSequence()) {
                val f = line.split('\t')
                runCatching {
                    when (f.getOrNull(1)) {
                        "P" -> emitters[f[0].toInt()] = Emitter(f)
                        "B" -> ribbons[f[0].toInt()] = Ribbon(f, false)
                        "T" -> ribbons[f[0].toInt()] = Ribbon(f, true)
                        "L" -> lights += PartLight(f)
                        "H" -> glows += Glow(f)
                        "M" -> meshes[f[2].toInt()] = MeshLook(f)
                        "D" -> pictures += Picture(f)
                    }
                }
            }
            return Effects(emitters, ribbons, lights, glows, meshes, pictures)
        }
    }
}

class Daylight(
    val sun: FloatArray = floatArrayOf(-0.47f, 0.82f, 0.33f), val brightness: Float = 2f,
    val ambient: FloatArray = floatArrayOf(0.5f, 0.5f, 0.5f), val fog: FloatArray = floatArrayOf(0.75f, 0.75f, 0.75f),
    val fogStart: Float = 0f, val fogEnd: Float = 100000f, val exposure: Float = 0f,
    /** brightness, contrast, saturation, tint red, green, blue */
    val grade: FloatArray = floatArrayOf(0f, 0f, 0f, 1f, 1f, 1f),
) {
    companion object {
        fun parse(text: String): Daylight? = runCatching {
            val f = text.split('\t')
            val inside = f[3].numbers()
            val outside = f[4].numbers()
            Daylight(f[1].numbers(), f[2].toFloat(), FloatArray(3) { max(inside[it], outside[it]) }, f[5].numbers(), f[6].toFloat(), f[7].toFloat(), f[8].toFloat(), f[9].numbers())
        }.getOrNull()
    }
}

class Particle(val x: FloatArray, val v: FloatArray, val life: Float, var angle: Float, val spin: Float, val wide: Float) { var age = 0f }

/** What happens on stage besides the parts: written by the script thread, moved and read by the renderer. */
class Stage {
    @Volatile var effects = Effects.NONE
    @Volatile var daylight = Daylight()
    private val random = Random(7)
    private val particles = HashMap<Int, ArrayList<Particle>>()
    private val owed = HashMap<Int, Float>()
    private val extra = HashMap<Int, Int>()
    private val trails = HashMap<Int, ArrayDeque<FloatArray>>() // 7 numbers: both ends and an age
    class Blast(val at: FloatArray, val radius: Float) { var age = 0f }
    private val blasts = ArrayList<Blast>()

    @Synchronized
    fun clear() {
        effects = Effects.NONE
        daylight = Daylight()
        particles.clear(); owed.clear(); extra.clear(); trails.clear(); blasts.clear()
    }

    /** True if [cmd] was one of ours. */
    @Synchronized
    fun command(cmd: String, data: String): Boolean {
        when (cmd) {
            "effects" -> effects = Effects.parse(data)
            "lighting" -> Daylight.parse(data)?.let { daylight = it }
            "emit" -> {
                val (id, n) = data.split('\t').map { it.toDouble().toInt() }
                if (n < 0) { particles.remove(id); trails.remove(id) } else extra[id] = (extra[id] ?: 0) + n
            }
            "burst" -> {
                val f = data.split('\t').map { it.toFloat() }
                if (f[4] != 0f) blasts += Blast(floatArrayOf(f[0], f[1], f[2]), f[3])
            }
            else -> return false
        }
        return true
    }

    @Synchronized
    fun step(dt: Float, parts: Map<Int, Part>) {
        val e = effects
        particles.keys.retainAll(e.emitters.keys)
        trails.keys.retainAll(e.ribbons.keys)
        for ((id, em) in e.emitters) {
            val list = particles.getOrPut(id) { ArrayList() }
            val drag = if (em.drag > 0) Math.pow(0.5, (dt * em.drag).toDouble()).toFloat() else 1f
            val it = list.iterator()
            while (it.hasNext()) {
                val p = it.next()
                p.age += dt
                if (p.age >= p.life) { it.remove(); continue }
                for (k in 0..2) { p.v[k] = (p.v[k] + em.accel[k] * dt) * drag; p.x[k] += p.v[k] * dt }
                p.angle += p.spin * dt
            }
            val part = parts[em.part] ?: continue
            var n = extra.remove(id) ?: 0
            if (em.on) {
                val due = (owed[id] ?: 0f) + em.rate * dt
                n += due.toInt()
                owed[id] = due - due.toInt()
            }
            repeat(minOf(n, 400 - list.size)) { list += born(em, part) }
        }
        extra.clear()
        for ((id, r) in e.ribbons) if (r.trail) {
            val list = trails.getOrPut(id) { ArrayDeque() }
            for (p in list) p[6] += dt
            while (list.isNotEmpty() && list.first()[6] > r.lifetime) list.removeFirst()
            val a = parts[r.part0]
            val b = parts[r.part1]
            if (r.on && a != null && b != null) {
                val p = a.world(r.at0) + b.world(r.at1) + 0f
                val last = list.lastOrNull()
                if (last == null || distance(last, p) > 0.05f) list += p
                if (list.size > 240) list.removeFirst()
            }
        }
        blasts.forEach { it.age += dt }
        blasts.removeAll { it.age > 0.9f }
    }

    private fun born(e: Emitter, part: Part): Particle {
        val local = FloatArray(3) { e.at[it] }
        if (e.fillsPart) for (k in 0..2) local[k] += (random.nextFloat() - 0.5f) * part.size[k].toFloat()
        // a cone around the direction, then into the world
        val ax = (random.nextFloat() * 2 - 1) * e.spread.first * PI.toFloat() / 180
        val ay = (random.nextFloat() * 2 - 1) * e.spread.second * PI.toFloat() / 180
        val up = cos(ax) * cos(ay)
        val side = sin(ax)
        val other = cos(ax) * sin(ay)
        val d = when (e.direction) {
            0 -> floatArrayOf(up, side, other)
            2 -> floatArrayOf(side, other, up)
            3 -> floatArrayOf(-up, side, other)
            4 -> floatArrayOf(side, -up, other)
            5 -> floatArrayOf(side, other, -up)
            else -> floatArrayOf(side, up, other)
        }
        val turned = FloatArray(3) { r -> e.at[3 + r * 3] * d[0] + e.at[4 + r * 3] * d[1] + e.at[5 + r * 3] * d[2] }
        val v = part.turn(turned)
        val s = between(e.speed)
        val life = e.life.start + random.nextFloat() * (e.life.endInclusive - e.life.start)
        return Particle(part.world(local), FloatArray(3) { v[it] * s }, max(life, 0.02f), random.nextFloat() * 6.28f, between(e.spin) * PI.toFloat() / 180, random.nextFloat() * 2 - 1)
    }

    private fun between(r: Pair<Float, Float>) = r.first + random.nextFloat() * (r.second - r.first)
    private fun distance(a: FloatArray, b: FloatArray) = sqrt((0..2).sumOf { ((a[it] - b[it]) * (a[it] - b[it])).toDouble() }).toFloat() +
        sqrt((3..5).sumOf { ((a[it] - b[it]) * (a[it] - b[it])).toDouble() }).toFloat()

    /** Lets the renderer read everything that moves without it changing underneath. */
    @Synchronized
    fun read(block: (Map<Int, List<Particle>>, Map<Int, Collection<FloatArray>>, List<Blast>) -> Unit) = block(particles, trails, blasts)
}

/** A place in the part's own space, in the world. */
fun Part.world(p: FloatArray): FloatArray {
    val t = turn(p)
    return FloatArray(3) { (pos[it] + t[it]).toFloat() }
}

fun Part.turn(p: FloatArray) = FloatArray(3) { (rot[it * 3] * p[0] + rot[it * 3 + 1] * p[1] + rot[it * 3 + 2] * p[2]).toFloat() }
