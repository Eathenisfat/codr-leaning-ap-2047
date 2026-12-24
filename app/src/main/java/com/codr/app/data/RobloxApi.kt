package com.codr.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One line of the reference: a class, data type, enum, library or set of globals. */
class ApiEntry(
    val name: String,
    val kind: String,
    val summary: String,
    val members: List<String>,
    /** Does something in Codr's workspace; other classes only exist. */
    val works: Boolean,
    val creatable: Boolean,
    val service: Boolean,
    val deprecated: Boolean,
    internal val at: Int,
    internal val length: Int,
)

class ApiParam(val name: String, val type: String, val default: String, val summary: String)

class ApiMember(
    val kind: String, val name: String, val summary: String, val body: List<Block>, val params: List<ApiParam>,
    val returns: List<Pair<String, String>>, val type: String, val deprecated: String?, val readOnly: Boolean, val value: String?,
)

class ApiPage(val entry: ApiEntry, val body: List<Block>, val members: List<ApiMember>, val inherits: List<String>, val deprecated: String?, val example: String?, val examplePlays: Boolean)

class ApiHit(val entry: ApiEntry, val member: String? = null)

/** Roblox's reference, made by tools/build_api.py from Roblox's own documentation. */
class RobloxApi(private val context: Context) {
    val entries: List<ApiEntry> by lazy {
        val a = JSONArray(context.assets.open("api/index.json").bufferedReader().use { it.readText() })
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val m = o.getJSONArray("m")
            ApiEntry(
                o.getString("n"), o.getString("k"), o.getString("s"), List(m.length()) { m.getString(it) }, o.optBoolean("works") || o.getString("k") != "class",
                o.optBoolean("new"), o.optBoolean("service"), o.optBoolean("x"), o.getInt("at"), o.getInt("len"),
            )
        }
    }
    private val byName by lazy { entries.groupBy { it.name } }

    /** The page a name belongs to. Types come as "Vector3?", "{ Player }" or "Enum.Material". */
    fun find(type: String): ApiEntry? {
        val name = Regex("[A-Za-z][A-Za-z0-9]*").findAll(type.removePrefix("Enum.")).map { it.value }.firstOrNull { it in byName } ?: return null
        return byName.getValue(name).let { l -> if (type.startsWith("Enum.")) l.firstOrNull { it.kind == "enum" } ?: l[0] else l[0] }
    }

    fun entry(kind: String, name: String) = byName[name]?.firstOrNull { it.kind == kind }

    fun search(query: String, kind: String?): List<ApiHit> {
        val words = query.trim().lowercase()
        val pool = entries.filter { kind == null || it.kind == kind }
        if (words.isEmpty()) return pool.filter { !it.deprecated }.sortedBy { it.name.lowercase() }.map { ApiHit(it) }
        // "Humanoid.Walk" and "Humanoid:MoveTo" look inside one page
        val (owner, inside) = words.split('.', ':', limit = 2).let { it[0] to it.getOrNull(1) }
        if (inside != null) {
            return pool.filter { it.name.lowercase() == owner }.flatMap { e -> e.members.filter { it.lowercase().startsWith(inside) }.map { ApiHit(e, it) } }
        }
        val out = ArrayList<Pair<Int, ApiHit>>()
        for (e in pool) {
            val n = e.name.lowercase()
            val score = when {
                n == words -> 0
                n.startsWith(words) -> 2
                words in n -> 4
                else -> -1
            }
            val less = if (e.deprecated) 3 else if (e.works) 0 else 1
            if (score >= 0) out += (score * 4 + less) to ApiHit(e)
            for (m in e.members) {
                val l = m.lowercase()
                if (l == words) out += (4 + less) to ApiHit(e, m)
                else if (words.length > 2 && l.startsWith(words)) out += (20 + less) to ApiHit(e, m)
            }
        }
        return out.sortedWith(compareBy({ it.first }, { it.second.entry.name.length }, { it.second.entry.name })).map { it.second }.take(120)
    }

    fun page(e: ApiEntry): ApiPage {
        val bytes = context.assets.open("api/docs.bin").use { s ->
            var left = e.at.toLong()
            while (left > 0) left -= s.skip(left).also { check(it > 0) { "docs.bin is too short" } }
            ByteArray(e.length).also { b ->
                var got = 0
                while (got < b.size) got += s.read(b, got, b.size - got).also { check(it > 0) { "docs.bin is too short" } }
            }
        }
        return parse(e, bytes)
    }

    internal fun parse(e: ApiEntry, bytes: ByteArray): ApiPage {
        val o = JSONObject(String(bytes))
        val inherits = o.optJSONArray("i")
        val ex = o.optJSONObject("ex")
        return ApiPage(
            e, blocks(o.optJSONArray("b")), list(o.optJSONArray("m")).map { member(it) },
            if (inherits == null) emptyList() else List(inherits.length()) { inherits.getString(it) },
            o.optString("x").ifEmpty { null }, ex?.getString("code"), ex?.optBoolean("play") ?: false,
        )
    }

    private fun member(m: JSONObject) = ApiMember(
        m.getString("k"), m.getString("n"), m.optString("s"), blocks(m.optJSONArray("b")),
        list(m.optJSONArray("p")).map { ApiParam(it.getString("n"), it.optString("t"), it.optString("d"), it.optString("s")) },
        list(m.optJSONArray("r")).map { it.optString("t") to it.optString("s") },
        m.optString("t"), m.optString("x").ifEmpty { null }, m.optBoolean("ro"), if (m.has("v")) m.get("v").toString() else null,
    )

    private fun blocks(a: JSONArray?) = if (a == null) emptyList() else CourseRepository.parseBlocks(a)
    private fun list(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getJSONObject(it) }
}
