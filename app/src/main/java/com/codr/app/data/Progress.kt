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
    var installed by mutableStateOf(prefs.getStringSet("installed", emptySet())!!.toSet())
        private set
    var activeDays by mutableStateOf(prefs.getStringSet("activeDays", emptySet())!!.toSet())
        private set
    var bestStreak by mutableIntStateOf(prefs.getInt("bestStreak", 0))
        private set
    var lastLesson by mutableStateOf(prefs.getString("lastLesson", null))
        private set
    /** Changes whenever placement results change, so screens can re-read them. */
    var placementVersion by mutableIntStateOf(0)
        private set

    fun isDone(lessonId: String) = lessonId in completed

    fun complete(lessonId: String, language: String) {
        completed = completed + lessonId
        prefs.edit().putStringSet("completed", completed).apply()
        markActiveToday()
        setLastLesson(language, lessonId)
    }

    fun setLastLesson(language: String, lessonId: String) {
        lastLesson = "$language/$lessonId"
        prefs.edit().putString("lastLesson", lastLesson).apply()
    }

    fun isInstalled(language: String) = language in installed

    fun setInstalled(language: String, value: Boolean) {
        installed = if (value) installed + language else installed - language
        prefs.edit().putStringSet("installed", installed).apply()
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

    fun resetAll() {
        prefs.edit().clear().apply()
        completed = emptySet()
        installed = emptySet()
        activeDays = emptySet()
        bestStreak = 0
        lastLesson = null
        placementVersion++
    }
}
