package com.codr.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/**
 * Everything the app remembers about the learner, stored on the phone only.
 * Values are exposed as Compose state so screens update by themselves.
 */
class Progress(context: Context) {
    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    var completed by mutableStateOf(prefs.getStringSet("completed", emptySet())!!.toSet())
        private set
    /** Languages in the order they were last opened, newest first. */
    var recent by mutableStateOf(prefs.getString("recent", "")!!.split(',').filter { it.isNotEmpty() })
        private set
    var activeDays by mutableStateOf(prefs.getStringSet("activeDays", emptySet())!!.toSet())
        private set
    var bestStreak by mutableIntStateOf(prefs.getInt("bestStreak", 0))
        private set
    var lastLesson by mutableStateOf(prefs.getString("lastLesson", null))
        private set
    var xp by mutableIntStateOf(prefs.getInt("xp", 0))
        private set
    /** XP earned per day ("2026-12-22" -> 45), for the daily goal and the weekly chart. */
    var xpByDay by mutableStateOf(parseDays(prefs.getString("xpByDay", "") ?: ""))
        private set
    var dailyGoal by mutableIntStateOf(prefs.getInt("dailyGoal", 30))
        private set

    /** Changes whenever placement results change, so screens can re-read them. */
    var placementVersion by mutableIntStateOf(0)
        private set

    /** What's known of the questions and exercises of finished lessons, see [Review]. */
    var cards by mutableStateOf(parseCards(prefs.getString("cards", "") ?: ""))
        private set

    fun remember(answers: Map<String, Boolean>) {
        cards = cards + answers.map { (k, right) -> k to Review.next(cards[k], right) }
        prefs.edit().putString("cards", cards.entries.joinToString(";") { "${it.key}=${it.value.box},${it.value.due}" }).apply()
    }

    /** Lessons only: a bug hunt is also remembered in [completed]. */
    val lessonsDone get() = completed.count { !it.startsWith("hunt-") }

    fun completeHunt(id: String) {
        completed = completed + id
        prefs.edit().putStringSet("completed", completed).apply()
        markActiveToday()
    }

    fun isDone(lessonId: String) = lessonId in completed

    // ---- XP and levels ------------------------------------------------------------------------

    fun addXp(amount: Int) {
        if (amount <= 0) return
        xp += amount
        val today = LocalDate.now().toString()
        val cutoff = LocalDate.now().minusDays(60).toString()
        xpByDay = (xpByDay + (today to (xpByDay[today] ?: 0) + amount)).filterKeys { it >= cutoff }
        prefs.edit()
            .putInt("xp", xp)
            .putString("xpByDay", xpByDay.entries.joinToString(";") { "${it.key}=${it.value}" })
            .apply()
    }

    fun xpOn(day: LocalDate) = xpByDay[day.toString()] ?: 0

    fun xpToday() = xpOn(LocalDate.now())

    fun changeDailyGoal(goal: Int) {
        dailyGoal = goal
        prefs.edit().putInt("dailyGoal", goal).apply()
    }

    /** Level n starts at 25·(n−1)² XP: 0, 25, 100, 225, 400... quick at first, slower later. */
    fun level(): Int = levelFor(xp)

    fun levelProgress(): Pair<Int, Int> {
        val lv = level()
        val start = xpForLevel(lv)
        return (xp - start) to (xpForLevel(lv + 1) - start)
    }

    fun complete(lessonId: String, language: String) {
        completed = completed + lessonId
        prefs.edit().putStringSet("completed", completed).remove("lesson_$lessonId").apply()
        markActiveToday()
        setLastLesson(language, lessonId)
    }

    fun setLastLesson(language: String, lessonId: String) {
        lastLesson = "$language/$lessonId"
        prefs.edit().putString("lastLesson", lastLesson).apply()
        touchLanguage(language)
    }

    /** Quiz answers and whether the exercise was passed, for a lesson that isn't finished yet. */
    fun lessonState(lessonId: String): Pair<Map<Int, Int>, Boolean> {
        val json = prefs.getString("lesson_$lessonId", null) ?: return emptyMap<Int, Int>() to false
        return runCatching {
            val o = org.json.JSONObject(json)
            val a = o.getJSONObject("answers")
            a.keys().asSequence().associate { it.toInt() to a.getInt(it) } to o.optBoolean("passed")
        }.getOrElse { emptyMap<Int, Int>() to false }
    }

    fun saveLessonState(lessonId: String, answers: Map<Int, Int>, passed: Boolean) {
        val o = org.json.JSONObject()
        o.put("answers", org.json.JSONObject().apply { answers.forEach { (k, v) -> put(k.toString(), v) } })
        o.put("passed", passed)
        prefs.edit().putString("lesson_$lessonId", o.toString()).apply()
    }

    fun setLastProject(id: String) {
        prefs.edit().putString("lastProject", id).apply()
    }

    fun lastProject(): String? = prefs.getString("lastProject", null)

    fun touchLanguage(language: String) {
        if (recent.firstOrNull() == language) return
        recent = listOf(language) + (recent - language)
        prefs.edit().putString("recent", recent.joinToString(",")).apply()
    }

    // ---- placement ----------------------------------------------------------------------

    fun placement(language: String): Level? =
        prefs.getString("placement_$language", null)?.let { Level.of(it) }

    fun setPlacement(language: String, level: Level) {
        prefs.edit().putString("placement_$language", level.key).apply()
        placementVersion++
        markActiveToday()
    }

    // ---- streak -------------------------------------------------------------------------

    /** Call when the learner finishes something meaningful today. */
    fun markActiveToday() {
        val today = LocalDate.now().toString()
        if (today in activeDays) return
        // keep the last ~90 days, that's plenty for the calendar
        val cutoff = LocalDate.now().minusDays(90)
        activeDays = (activeDays + today).filter { LocalDate.parse(it) >= cutoff }.toSet()
        val streak = currentStreak()
        if (streak > bestStreak) bestStreak = streak
        prefs.edit()
            .putStringSet("activeDays", activeDays)
            .putInt("bestStreak", bestStreak)
            .apply()
    }

    fun wasActive(day: LocalDate) = day.toString() in activeDays

    /** Days in a row, ending today, or ending yesterday if today isn't done yet. */
    fun currentStreak(today: LocalDate = LocalDate.now()): Int {
        var day = if (wasActive(today)) today else today.minusDays(1)
        var count = 0
        while (wasActive(day)) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun doneToday() = wasActive(LocalDate.now())

    // ---- playground drafts ----------------------------------------------------------------

    fun draft(key: String): String? = prefs.getString("draft_$key", null)

    fun saveDraft(key: String, code: String) {
        prefs.edit().putString("draft_$key", code).apply()
    }

    // ---- backup ---------------------------------------------------------------------------

    fun export(): org.json.JSONObject = prefsToJson(prefs.all)

    fun import(o: org.json.JSONObject) {
        val e = prefs.edit().clear()
        for (k in o.keys()) {
            val pair = o.getJSONArray(k)
            when (pair.getString(0)) {
                "s" -> e.putString(k, pair.getString(1))
                "i" -> e.putInt(k, pair.getInt(1))
                "b" -> e.putBoolean(k, pair.getBoolean(1))
                "set" -> pair.getJSONArray(1).let { a -> e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        e.apply()
        reload()
    }

    /** Reads everything again after the stored values were swapped out underneath. */
    private fun reload() {
        completed = prefs.getStringSet("completed", emptySet())!!.toSet()
        recent = prefs.getString("recent", "")!!.split(',').filter { it.isNotEmpty() }
        activeDays = prefs.getStringSet("activeDays", emptySet())!!.toSet()
        bestStreak = prefs.getInt("bestStreak", 0)
        lastLesson = prefs.getString("lastLesson", null)
        xp = prefs.getInt("xp", 0)
        xpByDay = parseDays(prefs.getString("xpByDay", "") ?: "")
        dailyGoal = prefs.getInt("dailyGoal", 30)
        cards = parseCards(prefs.getString("cards", "") ?: "")
        placementVersion++
    }

    fun resetAll() {
        prefs.edit().clear().apply()
        reload()
    }

    companion object {
        fun xpForLevel(level: Int) = 25 * (level - 1) * (level - 1)
        fun levelFor(xp: Int): Int = (kotlin.math.sqrt(xp / 25.0).toInt() + 1).coerceAtLeast(1)

        private fun parseCards(s: String): Map<String, Card> = s.split(';').mapNotNull {
            val (k, v) = it.split('=').takeIf { p -> p.size == 2 } ?: return@mapNotNull null
            val (box, due) = v.split(',').takeIf { p -> p.size == 2 } ?: return@mapNotNull null
            k to Card(box.toIntOrNull()?.coerceIn(0, Review.TOP) ?: return@mapNotNull null, due.toLongOrNull() ?: return@mapNotNull null)
        }.toMap()

        private fun parseDays(s: String): Map<String, Int> = s.split(';').mapNotNull {
            val (k, v) = it.split('=').takeIf { p -> p.size == 2 } ?: return@mapNotNull null
            v.toIntOrNull()?.let { n -> k to n }
        }.toMap()
    }
}
