package com.codr.app.project

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** A 3D Workspace project: an instance tree like a Roblox place, plus its saved game data. */
class Project(
    val id: String,
    var name: String,
    val roots: MutableList<Node>,
    var updated: Long = System.currentTimeMillis(),
    /** Where it came from, shown in the list, e.g. "Opened from Obby.rbxl". */
    var origin: String = "",
) {
    fun service(className: String): Node =
        roots.firstOrNull { it.className == className } ?: Node(className, className).also { roots.add(it); renumber() }

    fun nextId(): Int {
        var max = 0
        for (r in roots) r.walk { if (it.id > max) max = it.id }
        return max + 1
    }

    fun renumber() {
        var next = nextId()
        for (r in roots) r.walk { if (it.id == 0) it.id = next++ }
    }

    fun findById(id: Int): Node? {
        var found: Node? = null
        for (r in roots) r.walk { if (it.id == id) found = it }
        return found
    }

    fun parentOf(node: Node): Node? {
        var found: Node? = null
        for (r in roots) r.walk { p -> if (p.children.any { it === node }) found = p }
        return found
    }

    fun scripts(): List<Node> {
        val out = ArrayList<Node>()
        for (r in roots) r.walk { if (it.isScript) out.add(it) }
        return out
    }

    fun toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("updated", updated)
        put("origin", origin)
        put("roots", JSONArray().apply { roots.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Project {
            val arr = o.getJSONArray("roots")
            return Project(
                o.getString("id"), o.getString("name"),
                (0 until arr.length()).mapTo(ArrayList()) { Node.fromJson(arr.getJSONObject(it)) },
                o.optLong("updated"), o.optString("origin"),
            )
        }

        private fun v3(x: Double, y: Double, z: Double) = PropValue.Vec3(x, y, z)
        private fun at(x: Double, y: Double, z: Double) =
            PropValue.CFrame(x, y, z, doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))

        /** A fresh project, set up the way Roblox Studio's Baseplate template is. */
        fun blank(name: String, mainScript: String, parts: List<Node> = emptyList()): Project {
            val workspace = Node("Workspace").apply {
                children += Node("Part", "Baseplate").apply {
                    props["Size"] = v3(512.0, 16.0, 512.0)
                    props["CFrame"] = at(0.0, -8.0, 0.0)
                    props["Anchored"] = PropValue.Bool(true)
                    props["Locked"] = PropValue.Bool(true)
                    props["Color"] = PropValue.Color(91 / 255.0, 93 / 255.0, 105 / 255.0)
                }
                // a game made of several scripts decides for itself where players start
                var starts = LessonScripts.split(mainScript).size > 1
                for (p in parts) p.walk { if (it.className == "SpawnLocation") starts = true }
                if (!starts) children += Node("SpawnLocation").apply {
                    props["Size"] = v3(12.0, 1.0, 12.0)
                    props["CFrame"] = at(0.0, 0.5, 30.0)
                    props["Anchored"] = PropValue.Bool(true)
                }
            }
            val roots = mutableListOf(
                workspace,
                Node("ReplicatedStorage"),
                Node("ServerScriptService"),
                Node("ServerStorage"),
                Node("StarterGui"),
                Node("StarterPlayer").apply {
                    children += Node("StarterPlayerScripts")
                    children += Node("StarterCharacterScripts")
                },
                Node("Lighting"),
            )
            LessonScripts.place(mainScript, roots)
            assignIds(roots)
            Bake.add(parts, roots)
            return Project(UUID.randomUUID().toString(), name, roots)
        }
    }
}

data class ProjectSummary(val id: String, val name: String, val updated: Long, val origin: String, val parts: Int, val scripts: Int)

/**
 * Saves projects as JSON files on the phone. Edits are saved automatically a moment after
 * they happen, so nothing is lost if the app closes.
 */
class ProjectStore(context: Context) {
    private val dir = File(context.filesDir, "projects").apply { mkdirs() }
    private val scope = CoroutineScope(Dispatchers.IO)
    private val pending = HashMap<String, Job>()

    private fun file(id: String) = File(dir, "$id.json")
    private fun dataFile(id: String) = File(dir, "$id.data.json")

    fun list(): List<ProjectSummary> = dir.listFiles { f -> f.name.endsWith(".json") && !f.name.endsWith(".data.json") }
        .orEmpty()
        .mapNotNull { f ->
            runCatching {
                val p = Project.fromJson(JSONObject(f.readText()))
                var parts = 0
                var scripts = 0
                for (r in p.roots) r.walk { n ->
                    if (n.props.containsKey("Size") && n.props.containsKey("CFrame")) parts++
                    if (n.isScript) scripts++
                }
                ProjectSummary(p.id, p.name, p.updated, p.origin, parts, scripts)
            }.getOrNull()
        }
        .sortedByDescending { it.updated }

    fun load(id: String): Project? = runCatching { Project.fromJson(JSONObject(file(id).readText())) }.getOrNull()

    /** Call on the thread that edits the project (the main thread). */
    fun saveNow(p: Project) {
        p.updated = System.currentTimeMillis()
        write(p.id, p.toJson().toString())
    }

    @Synchronized
    private fun write(id: String, json: String) {
        val tmp = File(dir, "$id.tmp")
        tmp.writeText(json)
        // write then rename, so a crash mid-save never leaves a broken project
        tmp.renameTo(file(id))
    }

    /** Saves shortly after the last change; call on every edit (from the main thread). */
    fun autosave(p: Project) {
        synchronized(pending) {
            pending[p.id]?.cancel()
            pending[p.id] = scope.launch {
                delay(700)
                // read the tree on the main thread, where it's edited; write the file here
                val json = withContext(Dispatchers.Main) {
                    p.updated = System.currentTimeMillis()
                    p.toJson().toString()
                }
                write(p.id, json)
            }
        }
    }

    /** Writes any pending autosave right away, e.g. when leaving the screen. */
    fun flush(p: Project) {
        synchronized(pending) { pending.remove(p.id)?.cancel() }
        saveNow(p)
    }

    fun delete(id: String) {
        file(id).delete()
        dataFile(id).delete()
    }

    fun rename(id: String, name: String) {
        load(id)?.let { it.name = name; saveNow(it) }
    }

    fun duplicate(id: String): Project? {
        val p = load(id) ?: return null
        val copy = Project(UUID.randomUUID().toString(), p.name + " copy", p.roots.mapTo(ArrayList()) { it.deepCopy() }, origin = p.origin)
        saveNow(copy)
        return copy
    }

    fun import(name: String, place: LoadedPlace): Project {
        val p = Project(UUID.randomUUID().toString(), name, place.roots.toMutableList(), origin = "Opened from $name")
        // make sure the usual services exist so scripts can be added anywhere
        for (s in listOf("Workspace", "ReplicatedStorage", "ServerScriptService", "StarterGui")) p.service(s)
        if (p.roots.none { it.className == "StarterPlayer" }) {
            p.roots += Node("StarterPlayer").apply {
                children += Node("StarterPlayerScripts")
                children += Node("StarterCharacterScripts")
            }
            p.renumber()
        }
        saveNow(p)
        return p
    }

    // ---- backup --------------------------------------------------------------------------------

    @Synchronized
    fun exportAll(): JSONObject = JSONObject().apply {
        put("places", JSONArray().also { a -> for (s in list()) a.put(JSONObject(file(s.id).readText())) })
        put("data", JSONObject().also { d ->
            for (s in list()) if (dataFile(s.id).exists()) d.put(s.id, JSONObject(dataFile(s.id).readText()))
        })
    }

    @Synchronized
    fun importAll(o: JSONObject): Int {
        val places = o.getJSONArray("places")
        // parse all of them first: one broken project should stop the restore before it writes
        val loaded = (0 until places.length()).map { Project.fromJson(places.getJSONObject(it)) }
        for (p in loaded) {
            // ids become file names, so they must be the UUIDs we made
            UUID.fromString(p.id)
        }
        val data = o.optJSONObject("data")
        for (p in loaded) {
            write(p.id, p.toJson().toString())
            data?.optJSONObject(p.id)?.let { dataFile(p.id).writeText(it.toString()) }
            dataCache.remove(p.id)
        }
        return loaded.size
    }

    // ---- DataStoreService data, kept per project ---------------------------------------------

    private val dataCache = HashMap<String, JSONObject>()

    @Synchronized
    private fun data(id: String): JSONObject = dataCache.getOrPut(id) {
        runCatching { JSONObject(dataFile(id).readText()) }.getOrElse { JSONObject() }
    }

    @Synchronized
    fun dataGet(id: String, store: String, key: String): String = data(id).optJSONObject(store)?.optString(key, "") ?: ""

    @Synchronized
    fun dataSet(id: String, store: String, key: String, json: String?) {
        val d = data(id)
        val s = d.optJSONObject(store) ?: JSONObject().also { d.put(store, it) }
        if (json == null) s.remove(key) else s.put(key, json)
        dataFile(id).writeText(d.toString())
    }

    @Synchronized
    fun clearData(id: String) {
        dataCache.remove(id)
        dataFile(id).delete()
    }
}
