package com.codr.app.data

import java.time.LocalDate

/** How well one question or exercise is known: [box] goes up with every right answer, and it comes back on day [due]. */
data class Card(val box: Int, val due: Long)

/**
 * Brings back what was learned, a little later each time it's remembered.
 * A card's key is "language/lesson/q0" for a question or "language/lesson/x" for the exercise.
 */
object Review {
    private val DAYS = intArrayOf(1, 3, 7, 16, 35, 90)
    const val TOP = 5
    const val SESSION = 10

    fun next(old: Card?, right: Boolean, today: Long = LocalDate.now().toEpochDay()): Card {
        val box = when {
            !right -> 0
            old == null -> 1
            else -> minOf(old.box + 1, TOP)
        }
        return Card(box, today + DAYS[box])
    }

    class Item(val language: String, val lesson: Lesson, val part: String) {
        val key get() = "$language/${lesson.id}/$part"
        val question get() = if (part == "x") null else lesson.quiz.getOrNull(part.drop(1).toInt())
    }

    /** Everything that's due, longest overdue first. Lessons from before there was a review count as due, after the rest. */
    fun due(courses: Collection<Course>, completed: Set<String>, cards: Map<String, Card>, today: Long = LocalDate.now().toEpochDay()): List<Item> =
        courses.flatMap { c ->
            c.lessons.filter { it.id in completed }.flatMap { l -> l.reviewItems.map { Item(c.info.language, l, it.substringAfterLast('/')) } }
        }.map { it to (cards[it.key]?.due ?: today) }.filter { it.second <= today }.sortedBy { it.second }.map { it.first }

    /** One sitting: at most ten, of which two to write yourself, because those take longer. */
    fun session(due: List<Item>): List<Item> {
        val write = due.filter { it.part == "x" }.take(2).toSet()
        return due.filter { it.part != "x" || it in write }.take(SESSION)
    }

    /** 0 for a lesson that isn't done, up to 1 for one that has been remembered for months. */
    fun strength(language: String, lesson: Lesson, completed: Set<String>, cards: Map<String, Card>, today: Long = LocalDate.now().toEpochDay()): Float {
        if (lesson.id !in completed) return 0f
        if (lesson.reviewItems.isEmpty()) return 1f
        return lesson.reviewItems.map { k ->
            val card = cards["$language/$k"] ?: return@map 0.35f
            val know = 0.4f + 0.12f * card.box
            if (card.due < today) know * 0.75f else know
        }.average().toFloat()
    }
}
