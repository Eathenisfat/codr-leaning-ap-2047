package com.codr.app.ai

import com.codr.app.project.LuauTreeWriter
import com.codr.app.project.Node
import com.codr.app.project.Project
import com.codr.app.project.PropValue
import com.codr.app.run.LuauHost
import com.codr.app.run.LuauNative
import com.codr.app.run.LuauRunner
import com.codr.app.ui.AppState
import com.codr.app.workspace.Scene
import com.codr.app.workspace.newNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A tool Claude can call: name, description, JSON schema for its input, and what it does. */
class WorkspaceTool(
    val name: String,
    val description: String,
    val schema: JSONObject,
    val run: (JSONObject) -> String,
)

class ToolError(message: String) : Exception(message)

/** Tools Claude can use, for the assistant and the MCP server. */
interface ToolSet {
    val tools: List<WorkspaceTool>
    /** Runs a tool; returns its text and whether it failed. Call from a background thread. */
    fun call(name: String, args: JSONObject): Pair<String, Boolean>
}

/**
 * What Claude can do with a 3D Workspace project. Used by the in-app assistant and by the
 * MCP server, so both behave the same. Paths are names joined with "/", like
 * "Workspace/Lava/KillScript".
 */
class WorkspaceTools(private val state: AppState) : ToolSet {
    @Volatile var currentProjectId: String? = state.progress.lastProject()

    private fun <T> onMain(block: () -> T): T = runBlocking(Dispatchers.Main) { block() }

    private fun project(): Project {
        val id = currentProjectId ?: state.projects.list().firstOrNull()?.id
            ?: throw ToolError("There are no projects yet. Create one with create_project.")
        currentProjectId = id
        return onMain { state.openProject(id) } ?: throw ToolError("Couldn't open project $id")
    }

    private fun changed(p: Project) = onMain {
        state.projects.autosave(p)
        state.projectEdits++
    }

    private fun find(p: Project, path: String): Node {
        val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty()) throw ToolError("Empty path")
        var node = p.roots.firstOrNull { it.name == parts[0] || it.className == parts[0] }
            ?: throw ToolError("No top-level service called ${parts[0]}. Top level: ${p.roots.joinToString { it.name }}")
        for (part in parts.drop(1)) {
            node = node.find(part) ?: throw ToolError("${node.name} has no child called $part. Children: ${node.children.joinToString { it.name }.ifEmpty { "(none)" }}")
        }
        return node
    }

    private fun outline(p: Project): String {
        val sb = StringBuilder()
        sb.append("Project \"${p.name}\" (id ${p.id})\n")
        fun walk(n: Node, path: String, depth: Int) {
            val here = if (path.isEmpty()) n.name else "$path/${n.name}"
            sb.append("  ".repeat(depth)).append(here).append(" [").append(n.className).append("]")
            n.source?.let { sb.append(" ").append(it.lines().size).append(" lines") }
            (n.props["CFrame"] as? PropValue.CFrame)?.let { sb.append(" at ").append(fmt(it.x)).append(",").append(fmt(it.y)).append(",").append(fmt(it.z)) }
            (n.props["Size"] as? PropValue.Vec3)?.let { sb.append(" size ").append(fmt(it.x)).append(",").append(fmt(it.y)).append(",").append(fmt(it.z)) }
            sb.append('\n')
            if (sb.length < 60_000) for (c in n.children) walk(c, here, depth + 1)
        }
        for (r in p.roots) walk(r, "", 0)
        if (sb.length >= 60_000) sb.append("... (tree cut short; ask for a smaller part)\n")
        return sb.toString()
    }

    private fun fmt(d: Double) = if (d == Math.rint(d)) d.toLong().toString() else "%.2f".format(d)

    /** Turns simple JSON values into property values: numbers, booleans, strings, [x,y,z], "#RRGGBB". */
    private fun toProp(name: String, v: Any?): PropValue? = when {
        v is Boolean -> PropValue.Bool(v)
        v is Number -> PropValue.Num(v.toDouble())
        v is String && v.startsWith("#") && v.length == 7 && name.contains("Color", ignoreCase = true) -> {
            val rgb = v.substring(1).toInt(16)
            PropValue.Color(((rgb shr 16) and 255) / 255.0, ((rgb shr 8) and 255) / 255.0, (rgb and 255) / 255.0)
        }
        v is String -> PropValue.Str(v)
        v is JSONArray && v.length() == 3 && name.contains("Color", ignoreCase = true) ->
            PropValue.Color(v.getDouble(0) / 255.0, v.getDouble(1) / 255.0, v.getDouble(2) / 255.0)
        v is JSONArray && v.length() == 3 && (name == "Position" || name == "CFrame") ->
            PropValue.CFrame(v.getDouble(0), v.getDouble(1), v.getDouble(2), doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))
        v is JSONArray && v.length() == 3 -> PropValue.Vec3(v.getDouble(0), v.getDouble(1), v.getDouble(2))
        v is JSONArray && v.length() == 4 -> PropValue.UDim2(v.getDouble(0), v.getDouble(1), v.getDouble(2), v.getDouble(3))
        v is JSONArray && v.length() == 2 -> PropValue.Vec2(v.getDouble(0), v.getDouble(1))
        else -> null
    }

    private fun applyProps(node: Node, props: JSONObject?) {
        if (props == null) return
        for (k in props.keys()) {
            val value = toProp(k, props.get(k)) ?: throw ToolError("Don't know how to set $k to ${props.get(k)}")
            if (k == "Position") {
                val old = node.props["CFrame"] as? PropValue.CFrame
                val c = value as PropValue.CFrame
                node.props["CFrame"] = PropValue.CFrame(c.x, c.y, c.z, old?.r ?: c.r)
            } else node.props[k] = value
        }
    }

    private fun obj(vararg props: Pair<String, JSONObject>, required: List<String> = emptyList()) = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        put("required", JSONArray(required))
        put("additionalProperties", false)
    }
    private fun str(desc: String) = JSONObject().put("type", "string").put("description", desc)
    private fun num(desc: String) = JSONObject().put("type", "number").put("description", desc)
    private fun anyObj(desc: String) = JSONObject().put("type", "object").put("description", desc)

    private val propsHelp = "Properties as a JSON object. Numbers and true/false as-is; Size and other Vector3s as [x,y,z]; " +
        "Position as [x,y,z]; colours as \"#RRGGBB\"; GUI Size/Position as UDim2 [xScale, xOffset, yScale, yOffset]; Text as a string."

    override val tools: List<WorkspaceTool> = listOf(
        WorkspaceTool("list_projects", "List the learner's 3D Workspace projects (id, name, parts, scripts) and which one is selected.", obj()) {
            val sel = currentProjectId
            state.projects.list().joinToString("\n") { "${if (it.id == sel) "* " else "  "}${it.id}  ${it.name}  (${it.parts} parts, ${it.scripts} scripts)" }
                .ifEmpty { "No projects yet." }
        },
        WorkspaceTool("select_project", "Choose which project the other tools work on, by id or exact name.", obj("project" to str("Project id or name"), required = listOf("project"))) { a ->
            val q = a.getString("project")
            val p = state.projects.list().firstOrNull { it.id == q || it.name.equals(q, ignoreCase = true) } ?: throw ToolError("No project called $q")
            currentProjectId = p.id
            "Selected \"${p.name}\"."
        },
        WorkspaceTool("create_project", "Create a new project from the Baseplate template with one Script (ServerScriptService/Main) and select it.",
            obj("name" to str("Project name"), "main_script" to str("Luau source for ServerScriptService/Main"), required = listOf("name"))) { a ->
            val p = Project.blank(a.getString("name"), a.optString("main_script", "print(\"Hello world!\")\n"))
            onMain { state.projects.saveNow(p); state.rememberProject(p); state.projectEdits++ }
            currentProjectId = p.id
            "Created and selected \"${p.name}\" (id ${p.id})."
        },
        WorkspaceTool("get_tree", "Show the selected project's instance tree with paths, classes, positions and sizes.", obj()) {
            val p = project()
            onMain { outline(p) }
        },
        WorkspaceTool("read_script", "Read the source of a Script, LocalScript or ModuleScript.", obj("path" to str("Path such as ServerScriptService/Main"), required = listOf("path"))) { a ->
            val p = project()
            onMain {
                val n = find(p, a.getString("path"))
                n.source ?: throw ToolError("${n.name} is a ${n.className}, not a script")
            }
        },
        WorkspaceTool("write_script", "Replace a script's source. If the path doesn't exist, the script is created (class_name defaults to Script).",
            obj("path" to str("Path such as ServerScriptService/Main"), "source" to str("The complete Luau source"),
                "class_name" to str("Script, LocalScript or ModuleScript, used when creating"), required = listOf("path", "source"))) { a ->
            val p = project()
            val path = a.getString("path")
            onMain {
                val existing = runCatching { find(p, path) }.getOrNull()
                if (existing != null) {
                    if (!existing.isScript) throw ToolError("${existing.name} isn't a script")
                    existing.source = a.getString("source")
                } else {
                    val parent = find(p, path.substringBeforeLast('/'))
                    val cls = a.optString("class_name", "Script").ifBlank { "Script" }
                    parent.children += Node(cls, path.substringAfterLast('/'), source = a.getString("source"))
                    p.renumber()
                }
            }
            changed(p)
            "Saved $path."
        },
        WorkspaceTool("create_instance", "Add a new instance (Part, Model, Folder, IntValue, RemoteEvent, ScreenGui, TextLabel, ProximityPrompt...) inside a parent.",
            obj("parent_path" to str("Where to put it, e.g. Workspace"), "class_name" to str("Roblox class name"), "name" to str("Its Name"),
                "properties" to anyObj(propsHelp), required = listOf("parent_path", "class_name", "name"))) { a ->
            val p = project()
            onMain {
                val parent = find(p, a.getString("parent_path"))
                val node = newNode(a.getString("class_name")).apply { name = a.getString("name") }
                applyProps(node, a.optJSONObject("properties"))
                parent.children += node
                p.renumber()
            }
            changed(p)
            "Created ${a.getString("parent_path")}/${a.getString("name")}."
        },
        WorkspaceTool("set_properties", "Change properties of an existing instance (not scripts' source).",
            obj("path" to str("Instance path"), "properties" to anyObj(propsHelp), required = listOf("path", "properties"))) { a ->
            val p = project()
            onMain { applyProps(find(p, a.getString("path")), a.getJSONObject("properties")) }
            changed(p)
            "Updated ${a.getString("path")}."
        },
        WorkspaceTool("delete_instance", "Delete an instance and everything inside it.", obj("path" to str("Instance path"), required = listOf("path"))) { a ->
            val p = project()
            val path = a.getString("path")
            onMain {
                val n = find(p, path)
                val parent = p.parentOf(n) ?: throw ToolError("Services can't be deleted")
                parent.children.remove(n)
            }
            changed(p)
            "Deleted $path."
        },
        WorkspaceTool("run_project", "Run the selected project's scripts for a few seconds (like pressing Run, without the 3D view) and return everything printed, including errors.",
            obj("seconds" to num("How long to run, 1 to 20 (default 5)"))) { a ->
            val p = project()
            val seconds = a.optDouble("seconds", 5.0).coerceIn(1.0, 20.0)
            runHeadless(p, seconds)
        },
    )

    private val headless by lazy { LuauRunner(state.appContext) }

    private fun runHeadless(p: Project, seconds: Double): String = runBlocking {
        val tree = withContext(Dispatchers.Main) { LuauTreeWriter.write(p.roots) }
        val out = StringBuilder()
        val scene = Scene()
        val host = object : LuauHost({ k, t -> synchronized(out) { if (out.length < 20_000) out.append(if (k.ordinal == 2) "[error] " else if (k.ordinal == 1) "[warn] " else "").append(t) } }) {
            override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
            override fun onPartRemove(id: Int) = scene.remove(id)
            override fun partTransform(id: Int): DoubleArray? = scene.transform(id)
            override fun pollTouches(): IntArray = scene.pollTouches()
            override fun worldCommand(cmd: String, args: DoubleArray): DoubleArray? = scene.command(cmd, args)
            override fun store(op: String, name: String, key: String, value: String): String = when (op) {
                "get" -> state.projects.dataGet(p.id, name, key)
                "set" -> { state.projects.dataSet(p.id, name, key, value); "" }
                else -> { state.projects.dataSet(p.id, name, key, null); "" }
            }
        }
        val stopper = launch(Dispatchers.Default) {
            // step the physics so falling parts and Touched behave, then stop the run
            val end = System.currentTimeMillis() + (seconds * 1000).toLong()
            while (System.currentTimeMillis() < end) {
                scene.step(1.0 / 30)
                delay(33)
            }
            headless.stop()
        }
        try {
            headless.runWithHost("", host, LuauNative.MODE_3D, tree)
        } finally {
            stopper.cancel()
        }
        val parts = scene.snapshot().size
        scene.close()
        synchronized(out) {
            out.toString().replace("[error] Script stopped\n", "").ifBlank { "(nothing was printed)" } +
                "\n-- ran for up to ${seconds.toInt()}s; $parts parts were in the world at the end"
        }
    }

    /** Runs a tool by name with JSON arguments; errors come back as text for Claude to read. */
    override fun call(name: String, args: JSONObject): Pair<String, Boolean> {
        val tool = tools.firstOrNull { it.name == name } ?: return "Unknown tool $name" to true
        return try {
            tool.run(args) to false
        } catch (e: ToolError) {
            (e.message ?: "Error") to true
        } catch (e: Exception) {
            "Error: ${e.message ?: e.javaClass.simpleName}" to true
        }
    }
}
