package com.codr.app.project

/**
 * Lesson code can hold several scripts, each under a line such as
 * `--== LocalScript in StarterGui called Shop`. The runtime (codr_luau.cpp) splits them the same way.
 */
object LessonScripts {
    private val head = Regex("^--== (\\w+)(?: in (\\w+))?(?: called (\\w+))?\\s*$")
    private val clientOnly = Regex("LocalPlayer|UserInputService|ContextActionService|PlayerGui|RenderStepped")

    class Section(val kind: String, val place: String, val name: String, val source: String)

    fun several(code: String) = code.startsWith("--== ") || "\n--== " in code

    /** [code] with parts already in the Workspace, made by the Luau in [world]. */
    fun inWorld(world: String?, code: String) =
        if (world == null) code else "--== World\n$world\n" + if (several(code)) code else "--== Main\n$code"

    /** The Luau that makes the parts, or null. */
    fun world(code: String) = pieces(code).firstOrNull { it.first == "--== World" }?.second

    fun split(code: String): List<Section> {
        if (!several(code)) {
            // a single script goes where Roblox would need it to be
            val client = clientOnly.containsMatchIn(code)
            return listOf(Section(if (client) "LocalScript" else "Script", if (client) "StarterPlayerScripts" else "ServerScriptService", "Main", code))
        }
        val out = ArrayList<Section>()
        var match: MatchResult? = null
        val body = StringBuilder()
        fun finish() {
            val m = match ?: return
            val (kind, place, name) = m.destructured
            if (kind == "World") return
            if (kind == "Main") { out += split(body.toString()); return }
            out += Section(kind, place.ifEmpty {
                when (kind) { "Script" -> "ServerScriptService"; "ModuleScript" -> "ReplicatedStorage"; else -> "StarterPlayerScripts" }
            }, name.ifEmpty { if (kind == "Exploiter") "Guest" else kind }, body.toString().trim('\n') + "\n")
        }
        for (line in code.lines()) {
            val m = head.find(line)
            if (m != null) { finish(); match = m; body.clear() } else body.append(line).append('\n')
        }
        finish()
        return out
    }

    /** Each script's `--==` line (null when there's only one, without a line) and its code. Joining them gives [code] back. */
    fun pieces(code: String): List<Pair<String?, String>> {
        if (!code.startsWith("--== ") && !code.startsWith("#== ")) return listOf(null to code)
        val starts = Regex(if (code[0] == '#') "^#== .*$" else "^--== .*$", RegexOption.MULTILINE).findAll(code).map { it.range.first }.toList()
        return starts.mapIndexed { i, from ->
            val piece = if (i + 1 < starts.size) code.substring(from, starts[i + 1] - 1) else code.substring(from)
            piece.substringBefore('\n') to piece.substringAfter('\n', "")
        }
    }

    /** The scripts in [solution] that aren't the same in [starter]: the ones with something to do. */
    fun changed(starter: String, solution: String): List<Int> {
        val old = pieces(starter).toMap()
        return pieces(solution).mapIndexedNotNull { i, (head, body) -> i.takeIf { old[head]?.trimEnd() != body.trimEnd() } }
    }

    /** Godot's files are only named: `#== player.gd`. */
    fun title(headLine: String) = if (headLine[0] == '#') headLine.drop(4).trim() else split("$headLine\n").firstOrNull()?.name ?: "Script"

    fun describe(headLine: String) = if (headLine[0] == '#') (if (headLine.trim().endsWith(".tscn")) "The nodes of this scene, as in Godot's Scene panel" else "") else split("$headLine\n").firstOrNull()?.let {
        if (it.kind == "Exploiter") "A cheating player's script" else "${it.kind} in ${it.place}"
    } ?: ""

    /** Puts the scripts in a project's tree. */
    fun place(code: String, roots: MutableList<Node>) {
        for (s in split(code)) {
            val node = Node(if (s.kind == "Exploiter") "LocalScript" else s.kind, s.name, source = s.source)
            if (s.kind == "Exploiter") node.props["Attributes"] = PropValue.Attributes(mapOf("Exploiter" to PropValue.Str(s.name)))
            val service = if (s.place == "workspace") "Workspace" else s.place
            val parent = roots.firstOrNull { it.className == service }
                ?: roots.flatMap { it.children }.firstOrNull { it.className == service }
                ?: Node(service).also { roots += it }
            parent.children += node
        }
    }
}
