package com.codr.app.project

import android.content.Context
import com.codr.app.run.LuauHost
import com.codr.app.run.LuauNative
import com.codr.app.run.OutKind
import org.json.JSONArray

/** Turns the Luau that sets up a lesson's world into real parts for a project, so they show in the Explorer. */
object Bake {
    /** Services holding what [code]'s World section makes. */
    fun parts(context: Context, code: String): List<Node> {
        val world = LessonScripts.world(code) ?: return emptyList()
        if (!LuauNative.available) return emptyList()
        val out = StringBuilder()
        val token = LuauNative.newCancelToken()
        try {
            val host = LuauHost { kind, text -> if (kind == OutKind.OUT) out.append(text) }
            LuauNative.run(LuauNative.shim(context), "--== World\n$world\n--== Bake\n", LuauNative.MODE_TEXT, 5.0, token, host, "")
        } finally {
            LuauNative.freeCancelToken(token)
        }
        val list = JSONArray(out.toString().trim())
        return (0 until list.length()).map { Node.fromJson(list.getJSONObject(it)) }
    }

    /** What a lesson's [world] puts in the Workspace, for telling people what's there. */
    fun names(context: Context, world: String): List<String> =
        parts(context, LessonScripts.inWorld(world, "")).filter { it.className == "Workspace" }.flatMap { it.children }.map { it.name }.distinct()

    /** Puts them in a project's tree, with ids nothing else there has. */
    fun add(services: List<Node>, roots: MutableList<Node>) {
        var last = 0
        for (r in roots) r.walk { last = maxOf(last, it.id) }
        for (s in services) {
            for (n in s.children) n.walk { x ->
                x.id += last
                for ((k, v) in x.props) if (v is PropValue.Ref) x.props[k] = PropValue.Ref(v.id + last)
            }
            val at = roots.firstOrNull { it.className == s.className } ?: Node(s.className).also { it.id = 0; roots += it }
            at.children += s.children
        }
        var next = 0
        for (r in roots) r.walk { next = maxOf(next, it.id) }
        for (r in roots) r.walk { if (it.id == 0) it.id = ++next }
    }
}
