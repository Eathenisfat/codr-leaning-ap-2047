package com.codr.app.project

import kotlin.math.abs

/**
 * How place files spell each property: the names in the file, its type and its default.
 * Made from rbx-dom's database by tools/build_api.py.
 */
object SavedProps {
    class Prop(val name: String, val type: String, val saved: List<String>)

    private class Cls(val parent: String) {
        val props = ArrayList<Prop>()
        val defaults = HashMap<String, String>()
        /** Saved name to property, parents included. */
        val bySaved: Map<String, Prop> by lazy {
            HashMap(classes[parent]?.bySaved ?: emptyMap()).also { m -> for (p in props) for (s in p.saved) m[s] = p }
        }
        val byName: Map<String, Prop> by lazy {
            HashMap(classes[parent]?.byName ?: emptyMap()).also { m -> for (p in props) m[p.name] = p }
        }
    }

    private val classes: Map<String, Cls> by lazy {
        val out = HashMap<String, Cls>()
        var c: Cls? = null
        SavedProps::class.java.getResourceAsStream("/roblox_properties.txt")!!.bufferedReader().forEachLine { line ->
            val f = line.split('\t')
            when (f[0]) {
                "C" -> c = Cls(f[2]).also { out[f[1]] = it }
                "P" -> c!!.props += Prop(f[1], f[2], f[3].split(','))
                "D" -> c!!.defaults[f[1]] = f[2]
            }
        }
        out
    }

    fun fromFile(cls: String, saved: String): Prop? = (classes[cls] ?: classes["Instance"]!!).bySaved[saved]
    fun byName(cls: String, name: String): Prop? = (classes[cls] ?: classes["Instance"]!!).byName[name]

    fun isDefault(cls: String, name: String, v: PropValue): Boolean {
        val d = classes[cls]?.defaults?.get(name) ?: return false
        fun same(vararg x: Double): Boolean {
            val want = d.drop(1).split(',')
            return want.size == x.size && want.indices.all { abs(want[it].toDouble() - x[it]) < 1e-4 }
        }
        return when (v) {
            is PropValue.Bool -> d == if (v.v) "b1" else "b0"
            is PropValue.Str -> d == "s" + v.v
            is PropValue.Num -> d[0] == 'n' && same(v.v)
            is PropValue.EnumNum -> d[0] == 'n' && same(v.v.toDouble())
            is PropValue.Vec3 -> d[0] == 'v' && same(v.x, v.y, v.z)
            is PropValue.Vec2 -> d[0] == 'v' && same(v.x, v.y)
            is PropValue.Color -> d[0] == 'v' && same(v.r, v.g, v.b)
            is PropValue.UDim -> d[0] == 'v' && same(v.s, v.o)
            is PropValue.UDim2 -> d[0] == 'v' && same(v.xs, v.xo, v.ys, v.yo)
            else -> false
        }
    }
}

/** Instances' attributes, which files keep as one blob. Layout: rbx-dom's docs/attributes.md. */
object AttributeBlob {
    fun read(b: ByteArray): PropValue.Attributes? {
        if (b.size < 4) return null
        val r = Reader(b)
        val out = LinkedHashMap<String, PropValue>()
        repeat(r.u32()) {
            val name = r.string()
            fun f() = r.f32le().toDouble()
            out[name] = when (val type = r.u8()) {
                0x02 -> PropValue.Str(r.string())
                0x03 -> PropValue.Bool(r.u8() != 0)
                0x05 -> PropValue.Num(f())
                0x06 -> PropValue.Num(r.f64())
                0x09 -> PropValue.UDim(f(), r.u32().toDouble())
                0x0A -> PropValue.UDim2(f(), r.u32().toDouble(), f(), r.u32().toDouble())
                0x0E -> PlaceReader.brickColor(r.u32()) ?: PropValue.Color(0.64, 0.64, 0.65)
                0x0F -> PropValue.Color(f(), f(), f())
                0x10 -> PropValue.Vec2(f(), f())
                0x11 -> PropValue.Vec3(f(), f(), f())
                0x14 -> {
                    val x = f(); val y = f(); val z = f()
                    val id = r.u8()
                    PropValue.CFrame(x, y, z, if (id == 0) DoubleArray(9) { f() } else PlaceReader.rotationForId(id))
                }
                0x15 -> { val t = r.string(); PropValue.NamedEnum(t, r.u32()) }
                0x17 -> PropValue.Seq("ns", List(r.u32()) { val e = f(); val t = f(); listOf(t, f(), e) }.flatten())
                0x19 -> PropValue.Seq("cs", List(r.u32()) { f(); listOf(f(), f(), f(), f()) }.flatten())
                0x1B -> PropValue.Seq("nr", listOf(f(), f()))
                0x1C -> PropValue.Seq("rect", listOf(f(), f(), f(), f()))
                0x21 -> { val w = r.u16(); val s = r.u8(); PropValue.Font(r.string(), w, s).also { r.string() } }
                else -> throw PlaceFormatException("attribute type $type")
            }
        }
        return if (out.isEmpty()) null else PropValue.Attributes(out)
    }

    fun write(a: PropValue.Attributes): ByteArray {
        val o = java.io.ByteArrayOutputStream()
        fun u8(v: Int) = o.write(v)
        fun u32(v: Int) = repeat(4) { o.write(v ushr (8 * it)) }
        fun f(v: Double) = u32(java.lang.Float.floatToIntBits(v.toFloat()))
        fun str(s: String) { val b = s.toByteArray(); u32(b.size); o.write(b) }
        u32(a.v.size)
        for ((name, v) in a.v) {
            str(name)
            when (v) {
                is PropValue.Str -> { u8(2); str(v.v) }
                is PropValue.Bool -> { u8(3); u8(if (v.v) 1 else 0) }
                is PropValue.Num -> { u8(6); java.lang.Double.doubleToLongBits(v.v).let { l -> repeat(8) { o.write((l ushr (8 * it)).toInt()) } } }
                is PropValue.UDim -> { u8(9); f(v.s); u32(v.o.toInt()) }
                is PropValue.UDim2 -> { u8(0x0A); f(v.xs); u32(v.xo.toInt()); f(v.ys); u32(v.yo.toInt()) }
                is PropValue.Color -> { u8(0x0F); f(v.r); f(v.g); f(v.b) }
                is PropValue.Vec2 -> { u8(0x10); f(v.x); f(v.y) }
                is PropValue.Vec3 -> { u8(0x11); f(v.x); f(v.y); f(v.z) }
                is PropValue.CFrame -> { u8(0x14); f(v.x); f(v.y); f(v.z); u8(0); v.r.forEach { f(it) } }
                is PropValue.NamedEnum -> { u8(0x15); str(v.type); u32(v.v) }
                is PropValue.Font -> { u8(0x21); u8(v.weight and 255); u8(v.weight shr 8); u8(v.style); str(v.family); str("") }
                is PropValue.Seq -> when (v.kind) {
                    "ns" -> { u8(0x17); u32(v.v.size / 3); v.v.chunked(3).forEach { (t, x, e) -> f(e); f(t); f(x) } }
                    "cs" -> { u8(0x19); u32(v.v.size / 4); v.v.chunked(4).forEach { k -> f(0.0); k.forEach { f(it) } } }
                    "nr" -> { u8(0x1B); v.v.forEach { f(it) } }
                    else -> { u8(0x1C); v.v.forEach { f(it) } }
                }
                else -> { u8(2); str("") }
            }
        }
        return o.toByteArray()
    }
}
