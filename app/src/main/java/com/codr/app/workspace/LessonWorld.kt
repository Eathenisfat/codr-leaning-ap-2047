package com.codr.app.workspace

import com.codr.app.run.LuauHost
import com.codr.app.run.OutKind

/**
 * A world nobody sees, for checking a lesson's exercise. It has the same physics as the workspace, but there's no
 * 3D view to move it along, so it moves whenever the scripts pause.
 */
open class LessonWorld(sink: (OutKind, String) -> Unit) : LuauHost(sink) {
    internal val scene = Scene()
    private val saved = HashMap<String, String>()
    private var last = System.nanoTime()

    init {
        // the scripts bring their own ground
        scene.clear()
    }

    override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
    override fun onPartRemove(id: Int) = scene.remove(id)
    override fun partTransform(id: Int) = scene.transform(id)
    override fun pollTouches() = scene.pollTouches()
    override fun worldCommand(cmd: String, args: DoubleArray): DoubleArray? {
        val answer = scene.command(cmd, args)
        if (cmd == "idle") {
            val now = System.nanoTime()
            scene.step(minOf((now - last) / 1e9, 0.1))
            last = now
        }
        return answer
    }

    override fun store(op: String, name: String, key: String, value: String): String {
        val k = "$name\n$key"
        when (op) { "get" -> return saved[k] ?: ""; "set" -> saved[k] = value; "remove" -> saved.remove(k) }
        return ""
    }

    fun close() = scene.close()
}
