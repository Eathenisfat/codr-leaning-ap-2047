package com.codr.app

import com.codr.app.project.LessonScripts
import com.codr.app.ui.EditedCode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LessonScriptsTest {
    /** Splitting a lesson into tabs and putting it back together changes nothing, and there's always a script to work on. */
    @Test fun everyLessonSurvivesTheTabs() {
        var several = 0
        val course = JSONObject(File("src/main/assets/courses/luau.json").readText())
        val lessons = course.getJSONArray("lessons")
        for (i in 0 until lessons.length()) {
            val ex = lessons.getJSONObject(i).optJSONObject("exercise") ?: continue
            val starter = ex.getString("starter")
            val solution = ex.getString("solution")
            assertEquals(starter, EditedCode(starter).text)
            assertEquals(solution, EditedCode(solution).text)
            val name = lessons.getJSONObject(i).getString("id")
            assertTrue("$name: nothing to do", LessonScripts.changed(starter, solution).isNotEmpty())
            if (LessonScripts.several(starter)) several++
        }
        assertTrue("only $several lessons with several scripts", several > 30)
    }
}
