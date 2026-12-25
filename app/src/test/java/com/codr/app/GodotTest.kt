package com.codr.app

import com.codr.app.data.CourseRepository
import com.codr.app.project.LessonScripts
import com.codr.app.run.GodotRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GodotTest {
    private val lessons by lazy { CourseRepository(RuntimeEnvironment.getApplication()).course("gdscript").lessons }

    @Test
    fun filesBecomeTabsAndGoBackTogether() {
        for (l in lessons) for (code in listOfNotNull(l.exercise?.starter, l.exercise?.solution)) {
            val pieces = LessonScripts.pieces(code)
            assertEquals(l.id, code, pieces.joinToString("\n") { (h, b) -> (h?.let { it + "\n" } ?: "") + b })
            if (code.startsWith("#== ")) {
                assertTrue(l.id, pieces.map { LessonScripts.title(it.first!!) }.contains("main.tscn"))
                pieces.forEach { LessonScripts.describe(it.first!!) }
            }
        }
    }

    @Test
    fun knowsWhetherThereIsSomethingToSee() {
        assertFalse(GodotRunner.drawsGodot("extends Node\n\nfunc _ready():\n    print(1)\n"))
        assertTrue(GodotRunner.drawsGodot("extends Node2D\n\nfunc _draw():\n    pass\n"))
        assertTrue(GodotRunner.drawsGodot("#== a.gd\nextends Node\n#== main.tscn\nMain: Node2D\n  Sprite2D  texture=hero.png\n"))
    }

    @Test
    fun everyLessonCanBeAnswered() {
        for (l in lessons) assertTrue(l.id, l.quiz.isNotEmpty())
        for (l in lessons) l.exercise?.let { assertTrue(l.id, !it.why.isNullOrBlank() && !it.hint.isNullOrBlank()) }
    }
}
