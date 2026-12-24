package com.codr.app.project

import org.json.JSONArray
import org.json.JSONObject

/** A property value in the instance tree. Only types Codr can use are kept. */
sealed interface PropValue {
    data class Str(val v: String) : PropValue
    data class Num(val v: Double) : PropValue
    data class Bool(val v: Boolean) : PropValue
    data class Vec3(val x: Double, val y: Double, val z: Double) : PropValue
    data class Color(val r: Double, val g: Double, val b: Double) : PropValue
    /** Position plus row-major rotation (R00..R22). */
    data class CFrame(val x: Double, val y: Double, val z: Double, val r: DoubleArray) : PropValue {
        override fun equals(other: Any?) = other is CFrame && x == other.x && y == other.y && z == other.z && r.contentEquals(other.r)
        override fun hashCode() = x.hashCode() * 31 + r.contentHashCode()
    }
    /** An enum stored by number, e.g. Material = 256. */
    data class EnumNum(val v: Int) : PropValue
    data class UDim2(val xs: Double, val xo: Double, val ys: Double, val yo: Double) : PropValue
    data class UDim(val s: Double, val o: Double) : PropValue
    data class Vec2(val x: Double, val y: Double) : PropValue
    /** Points at another node in the same tree by its id. */
    data class Ref(val id: Int) : PropValue
    /** NumberSequence "ns" (time, value, envelope), ColorSequence "cs" (time, r, g, b), NumberRange "nr", Rect "rect", PhysicalProperties "phys". */
    data class Seq(val kind: String, val v: List<Double>) : PropValue
    data class Font(val family: String, val weight: Int, val style: Int) : PropValue
    data class NamedEnum(val type: String, val v: Int) : PropValue
    /** Saved bytes, in base64 (terrain). */
    data class Bin(val base64: String) : PropValue
    data class Attributes(val v: Map<String, PropValue>) : PropValue
}

/**
 * One instance in a project, like an item in Roblox Studio's Explorer.
 * Scripts keep their code in `source`.
 */
class Node(
    var className: String,
    var name: String = className,
    val props: MutableMap<String, PropValue> = LinkedHashMap(),
    val children: MutableList<Node> = ArrayList(),
    var source: String? = null,
    /** Unique within a project; used for references such as Model.PrimaryPart. */
    var id: Int = 0,
) {
    val isScript get() = className == "Script" || className == "LocalScript" || className == "ModuleScript"

    fun walk(f: (Node) -> Unit) {
        f(this)
        for (c in children) c.walk(f)
    }

    fun find(name: String) = children.firstOrNull { it.name == name }

    fun deepCopy(): Node = Node(className, name, LinkedHashMap(props), children.mapTo(ArrayList()) { it.deepCopy() }, source, id)

    fun toJson(): JSONObject = JSONObject().apply {
        put("c", className)
        put("n", name)
        put("i", id)
        source?.let { put("s", it) }
        if (props.isNotEmpty()) {
            val p = JSONObject()
            for ((k, v) in props) p.put(k, propToJson(v))
            put("p", p)
        }
        if (children.isNotEmpty()) put("k", JSONArray().apply { children.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Node {
            val n = Node(o.getString("c"), o.optString("n", o.getString("c")), id = o.optInt("i"))
            if (o.has("s")) n.source = o.getString("s")
            o.optJSONObject("p")?.let { p ->
                for (k in p.keys()) propFromJson(p.getJSONArray(k))?.let { n.props[k] = it }
            }
            o.optJSONArray("k")?.let { k -> for (i in 0 until k.length()) n.children.add(fromJson(k.getJSONObject(i))) }
            return n
        }

        /** JSON has no NaN or infinity, and some Roblox properties use them. */
        private fun JSONArray.num(d: Double): JSONArray = if (d.isFinite()) put(d) else put(if (d.isNaN()) "nan" else if (d > 0) "inf" else "-inf")

        private fun propToJson(v: PropValue): JSONArray = when (v) {
            is PropValue.Str -> JSONArray().put("s").put(v.v)
            is PropValue.Num -> JSONArray().put("n").num(v.v)
            is PropValue.Bool -> JSONArray().put("b").put(v.v)
            is PropValue.Vec3 -> JSONArray().put("v3").num(v.x).num(v.y).num(v.z)
            is PropValue.Color -> JSONArray().put("c3").num(v.r).num(v.g).num(v.b)
            is PropValue.CFrame -> JSONArray().put("cf").num(v.x).num(v.y).num(v.z).apply { v.r.forEach { num(it) } }
            is PropValue.EnumNum -> JSONArray().put("e").put(v.v)
            is PropValue.UDim2 -> JSONArray().put("u2").num(v.xs).num(v.xo).num(v.ys).num(v.yo)
            is PropValue.UDim -> JSONArray().put("u").num(v.s).num(v.o)
            is PropValue.Vec2 -> JSONArray().put("v2").num(v.x).num(v.y)
            is PropValue.Ref -> JSONArray().put("r").put(v.id)
            is PropValue.Seq -> JSONArray().put("q").put(v.kind).apply { v.v.forEach { num(it) } }
            is PropValue.Font -> JSONArray().put("f").put(v.family).put(v.weight).put(v.style)
            is PropValue.NamedEnum -> JSONArray().put("ne").put(v.type).put(v.v)
            is PropValue.Bin -> JSONArray().put("bin").put(v.base64)
            is PropValue.Attributes -> JSONArray().put("at").put(JSONObject().apply { for ((k, x) in v.v) put(k, propToJson(x)) })
        }

        private fun propFromJson(a: JSONArray): PropValue? {
            fun d(i: Int): Double = when (val x = a.get(i)) {
                is Number -> x.toDouble()
                "inf" -> Double.POSITIVE_INFINITY
                "-inf" -> Double.NEGATIVE_INFINITY
                else -> Double.NaN
            }
            return when (a.getString(0)) {
                "s" -> PropValue.Str(a.getString(1))
                "n" -> PropValue.Num(d(1))
                "b" -> PropValue.Bool(a.getBoolean(1))
                "v3" -> PropValue.Vec3(d(1), d(2), d(3))
                "c3" -> PropValue.Color(d(1), d(2), d(3))
                "cf" -> PropValue.CFrame(d(1), d(2), d(3), DoubleArray(9) { d(4 + it) })
                "e" -> PropValue.EnumNum(a.getInt(1))
                "u2" -> PropValue.UDim2(d(1), d(2), d(3), d(4))
                "u" -> PropValue.UDim(d(1), d(2))
                "v2" -> PropValue.Vec2(d(1), d(2))
                "r" -> PropValue.Ref(a.getInt(1))
                "q" -> PropValue.Seq(a.getString(1), List(a.length() - 2) { d(it + 2) })
                "f" -> PropValue.Font(a.getString(1), a.getInt(2), a.getInt(3))
                "ne" -> PropValue.NamedEnum(a.getString(1), a.getInt(2))
                "bin" -> PropValue.Bin(a.getString(1))
                "at" -> a.getJSONObject(1).let { o -> PropValue.Attributes(o.keys().asSequence().mapNotNull { k -> propFromJson(o.getJSONArray(k))?.let { k to it } }.toMap()) }
                else -> null
            }
        }
    }
}

/** Gives every node a unique id (needed before references can be resolved). */
fun assignIds(roots: List<Node>) {
    var next = 1
    for (r in roots) r.walk { it.id = next++ }
}

/**
 * Writes the tree as a Luau chunk the runtime loads (shim.luau `__codr_load`):
 *   return function(V, C, CF, E, U2, U, V2, R, X) return { node, node, ... } end
 * Compiling Luau is much faster than parsing JSON in Luau, which matters for big places.
 */
object LuauTreeWriter {
    /** Without [scripts] it's only what things look like. */
    fun write(roots: List<Node>, scripts: Boolean = true): String {
        val sb = StringBuilder(4096)
        sb.append("return function(V, C, CF, E, U2, U, V2, R, X) return {\n")
        for (r in roots) {
            node(sb, r, scripts)
            sb.append(",\n")
        }
        sb.append("} end\n")
        return sb.toString()
    }

    private fun node(sb: StringBuilder, n: Node, scripts: Boolean) {
        sb.append("{c=").append(str(n.className)).append(",n=").append(str(n.name)).append(",i=").append(n.id)
        if (scripts || !n.isScript) n.source?.let { sb.append(",s=").append(str(it)) }
        if (n.props.isNotEmpty()) {
            sb.append(",p={")
            for ((k, v) in n.props) {
                sb.append('[').append(str(k)).append("]=")
                value(sb, v)
                sb.append(',')
            }
            sb.append('}')
        }
        if (n.children.isNotEmpty()) {
            sb.append(",k={")
            for (c in n.children) {
                node(sb, c, scripts)
                sb.append(',')
            }
            sb.append('}')
        }
        sb.append('}')
    }

    private fun num(d: Double): String = when {
        d.isNaN() -> "0/0"
        d == Double.POSITIVE_INFINITY -> "math.huge"
        d == Double.NEGATIVE_INFINITY -> "-math.huge"
        d == Math.rint(d) && kotlin.math.abs(d) < 1e15 -> d.toLong().toString()
        else -> d.toString()
    }

    private fun value(sb: StringBuilder, v: PropValue) {
        when (v) {
            is PropValue.Str -> sb.append(str(v.v))
            is PropValue.Num -> sb.append(num(v.v))
            is PropValue.Bool -> sb.append(v.v)
            is PropValue.Vec3 -> sb.append("V(").append(num(v.x)).append(',').append(num(v.y)).append(',').append(num(v.z)).append(')')
            is PropValue.Color -> sb.append("C(").append(num(v.r)).append(',').append(num(v.g)).append(',').append(num(v.b)).append(')')
            is PropValue.CFrame -> {
                sb.append("CF(").append(num(v.x)).append(',').append(num(v.y)).append(',').append(num(v.z))
                for (x in v.r) sb.append(',').append(num(x))
                sb.append(')')
            }
            is PropValue.EnumNum -> sb.append("E(").append(v.v).append(')')
            is PropValue.UDim2 -> sb.append("U2(").append(num(v.xs)).append(',').append(num(v.xo)).append(',').append(num(v.ys)).append(',').append(num(v.yo)).append(')')
            is PropValue.UDim -> sb.append("U(").append(num(v.s)).append(',').append(num(v.o)).append(')')
            is PropValue.Vec2 -> sb.append("V2(").append(num(v.x)).append(',').append(num(v.y)).append(')')
            is PropValue.Ref -> sb.append("R(").append(v.id).append(')')
            is PropValue.Seq -> { sb.append("X(").append(str(v.kind)); for (x in v.v) sb.append(',').append(num(x)); sb.append(')') }
            is PropValue.Font -> sb.append("X(\"font\",").append(str(v.family)).append(',').append(v.weight).append(',').append(v.style).append(')')
            is PropValue.NamedEnum -> sb.append("X(\"enum\",").append(str(v.type)).append(',').append(v.v).append(')')
            is PropValue.Bin -> sb.append(str(v.base64))
            is PropValue.Attributes -> {
                sb.append('{')
                for ((k, x) in v.v) { sb.append('[').append(str(k)).append("]="); value(sb, x); sb.append(',') }
                sb.append('}')
            }
        }
    }

    /** A Luau string literal that survives any bytes (quotes, newlines, control chars). */
    fun str(s: String): String {
        val sb = StringBuilder(s.length + 2)
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 32) sb.append("\\").append(ch.code.toString().padStart(3, '0')) else sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
