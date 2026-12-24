package com.codr.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.codr.app.data.Card
import com.codr.app.data.CourseRepository
import com.codr.app.data.Progress
import com.codr.app.data.Review
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35])
class ReviewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun comesBackLaterEachTime() {
        var card: Card? = null
        val waits = List(7) { Review.next(card, true, 100).also { card = it }.due - 100 }
        assertEquals(listOf(3L, 7L, 16L, 35L, 90L, 90L, 90L), waits)
        assertEquals(Card(0, 101), Review.next(card, false, 100))
    }

    @Test fun onlyFinishedLessonsAreDue() {
        val course = CourseRepository(context).course("luau")
        val done = course.lessons.filter { it.reviewItems.isNotEmpty() }.take(3)
        val ids = done.map { it.id }.toSet()
        assertEquals(emptyList<String>(), Review.due(listOf(course), emptySet(), emptyMap(), 100).map { it.key })
        val keys = Review.due(listOf(course), ids, emptyMap(), 100).map { it.key }
        assertEquals(done.flatMap { l -> l.reviewItems.map { "luau/$it" } }, keys)
        // the one that's known drops out, the one that's late comes first
        val cards = mapOf(keys[0] to Card(3, 110), keys.last() to Card(1, 90))
        val due = Review.due(listOf(course), ids, cards, 100).map { it.key }
        assertEquals(keys.last(), due.first())
        assertTrue(keys[0] !in due)
    }

    @Test fun everyReviewItemExists() {
        val repo = CourseRepository(context)
        for (info in repo.index) {
            val course = repo.course(info.language)
            assertEquals(info.huntCount, course.hunts.size)
            assertTrue(course.hunts.all { it.exercise?.why != null })
            for (item in Review.due(listOf(course), course.lessons.map { it.id }.toSet(), emptyMap()))
                assertTrue(item.key, item.question != null || item.lesson.exercise != null)
        }
    }

    @Test fun cardsSurviveARestart() {
        val key = "luau/lu-print/q0"
        Progress(context).remember(mapOf(key to true, "cpp/x/x" to false))
        val again = Progress(context)
        assertEquals(1, again.cards[key]?.box)
        assertEquals(0, again.cards["cpp/x/x"]?.box)
        again.remember(mapOf(key to true))
        assertEquals(2, Progress(context).cards[key]?.box)
    }
}
