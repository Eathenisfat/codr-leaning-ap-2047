package com.codr.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class Level(val key: String, val label: String) {
    BEGINNER("beginner", "Beginner"),
    INTERMEDIATE("intermediate", "Intermediate"),
    ADVANCED("advanced", "Advanced");

    companion object {
        fun of(key: String) = entries.first { it.key == key }
    }
}

sealed interface Block {
    data class Paragraph(val text: String) : Block
    data class Heading(val text: String) : Block
    /** open: how its button runs it, "3d" or "play"; null for the playground, "" for no button. */
    data class Code(val lang: String, val code: String, val open: String? = null, val world: String? = null,
        /** What "Try it" opens when [code] is only part of a program; null when they're the same. */
        val full: String? = null, val canTry: Boolean = true) : Block
    data class Tip(val text: String) : Block
    data class Bullets(val ordered: Boolean, val items: List<String>) : Block
}

data class Question(
    val text: String,
    val code: String?,
    val options: List<String>,
    val answer: Int,
    val explain: String?,
    val level: Level?,
)

data class Requirement(val regex: Regex, val message: String)

data class Exercise(
    val prompt: List<Block>,
    val starter: String,
    val solution: String,
    val output: String?,
    val contains: String?,
    val require: List<Requirement>,
    val hint: String?,
    /** Why the solution works, shown by the Explain button. */
    val why: String? = null,
    /** "3d" or "play" when it needs a world. */
    val run: String? = null,
    /** Luau that inspects the result, on one line; [after] seconds in, for code that never ends. */
    val check: String? = null,
    val after: Double? = null,
    /** Luau that puts parts in the Workspace first. */
    val world: String? = null,
    /** What the program reads. */
    val input: String? = null,
    /** For a game: what the check presses and looks for, see cpp/raylib/platforms/rcore_codr.c. */
    val play: String? = null,
)

data class Lesson(
    val id: String,
    val level: Level,
    val title: String,
    val body: List<Block>,
    val exercise: Exercise?,
    val quiz: List<Question>,
    val unit: Int = -1,
) {
    /** What there is to review of it: its questions, or else its exercise if that's a short one. */
    val reviewItems: List<String> by lazy {
        when {
            quiz.isNotEmpty() -> quiz.indices.map { "$id/q$it" }
            exercise != null && exercise.solution.lines().size <= 40 -> listOf("$id/x")
            else -> emptyList()
        }
    }
}

class CourseUnit(val title: String, val about: String, val lessons: List<Lesson>)

data class CourseInfo(
    val language: String,
    val name: String,
    val blurb: String,
    val runnable: Boolean,
    val lessonCount: Int,
    val huntCount: Int = 0,
)

data class Course(
    val info: CourseInfo,
    val lessons: List<Lesson>,
    val placement: List<Question>,
    private val unitNames: List<Pair<String, String>> = emptyList(),
    /** Programs with a mistake in them to find. */
    val hunts: List<Lesson> = emptyList(),
) {
    /** Named units, or one for each level. */
    val units: List<CourseUnit> by lazy {
        if (unitNames.isEmpty()) Level.entries.map { CourseUnit(it.label, "", lessonsAt(it)) }.filter { it.lessons.isNotEmpty() }
        else unitNames.mapIndexed { i, (t, a) -> CourseUnit(t, a, lessons.filter { it.unit == i }) }
    }

    fun lessonsAt(level: Level) = lessons.filter { it.level == level }
}

/** Loads the course JSON files that tools/build_content.py writes into assets. */
class CourseRepository(private val context: Context) {
    private val cache = HashMap<String, Course>()

    val index: List<CourseInfo> by lazy {
        val arr = JSONArray(read("courses/index.json"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CourseInfo(
                language = o.getString("language"),
                name = o.getString("name"),
                blurb = o.optString("blurb"),
                runnable = o.getBoolean("runnable"),
                lessonCount = o.getInt("lessons"),
                huntCount = o.optInt("hunts"),
            )
        }
    }

    /** What a new game with raylib starts with, for the languages that have it. */
    val games: Map<String, String> by lazy {
        val o = JSONObject(read("courses/games.json"))
        o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun info(language: String) = index.first { it.language == language }

    @Synchronized
    fun course(language: String): Course = cache.getOrPut(language) {
        val o = JSONObject(read("courses/$language.json"))
        Course(
            info = info(language),
            lessons = o.getJSONArray("lessons").map { parseLesson(it) },
            placement = o.getJSONArray("placement").map { parseQuestion(it) },
            unitNames = o.optJSONArray("units")?.map { it.getString("title") to it.optString("about") } ?: emptyList(),
            hunts = o.optJSONArray("hunts")?.map { parseLesson(it) } ?: emptyList(),
        )
    }

    private fun read(path: String) =
        context.assets.open(path).bufferedReader().use { it.readText() }

    private fun parseLesson(o: JSONObject) = Lesson(
        id = o.getString("id"),
        level = Level.of(o.getString("level")),
        title = o.getString("title"),
        body = parseBlocks(o.getJSONArray("body")),
        exercise = o.optJSONObject("exercise")?.let { parseExercise(it) },
        quiz = o.optJSONArray("quiz")?.map { parseQuestion(it) } ?: emptyList(),
        unit = o.optInt("unit", -1),
    )

    private fun parseExercise(o: JSONObject) = Exercise(
        prompt = parseBlocks(o.getJSONArray("prompt")),
        starter = o.optString("starter"),
        solution = o.getString("solution"),
        output = o.optStringOrNull("output"),
        contains = o.optStringOrNull("contains"),
        require = o.optJSONArray("require")?.map {
            Requirement(Regex(it.getString("re"), RegexOption.DOT_MATCHES_ALL), it.getString("msg"))
        } ?: emptyList(),
        hint = o.optStringOrNull("hint"),
        why = o.optStringOrNull("why"),
        run = o.optStringOrNull("run"),
        check = o.optStringOrNull("check"),
        after = if (o.has("after")) o.getDouble("after") else null,
        world = o.optStringOrNull("world"),
        input = o.optStringOrNull("input"),
        play = o.optStringOrNull("play"),
    )

    private fun parseQuestion(o: JSONObject): Question {
        val opts = o.getJSONArray("options")
        return Question(
            text = o.getString("q"),
            code = o.optStringOrNull("code"),
            options = (0 until opts.length()).map { opts.getString(it) },
            answer = o.getInt("answer"),
            explain = o.optStringOrNull("explain"),
            level = o.optStringOrNull("level")?.let { Level.of(it) },
        )
    }

    companion object {
        fun parseBlocks(arr: JSONArray): List<Block> = arr.map { b ->
            when (b.getString("t")) {
                "p" -> Block.Paragraph(b.getString("text"))
                "h" -> Block.Heading(b.getString("text"))
                "code" -> b.optString("lang").split(" ").let { l -> Block.Code(l[0], b.getString("text"), l.getOrNull(1)?.takeIf { it == "3d" || it == "play" }, b.optStringOrNull("world"), b.optStringOrNull("full"), l.getOrNull(1) != "part") }
                "tip" -> Block.Tip(b.getString("text"))
                "list" -> {
                    val items = b.getJSONArray("items")
                    Block.Bullets(b.optBoolean("ordered"), (0 until items.length()).map { items.getString(it) })
                }
                else -> Block.Paragraph(b.optString("text"))
            }
        }
    }
}

private fun <T> JSONArray.map(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

private fun JSONObject.optStringOrNull(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
