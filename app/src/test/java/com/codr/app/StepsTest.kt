package com.codr.app

import androidx.test.core.app.ApplicationProvider
import com.codr.app.run.LuauNative
import com.codr.app.run.LuauRunner
import com.codr.app.ui.record
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35])
class StepsTest {
    private fun rec(code: String) = runBlocking { record(LuauRunner(ApplicationProvider.getApplicationContext()), code, "") }

    @Test fun luau() {
        assumeTrue(LuauNative.available)
        val r = rec("local n = 1\nprint(n)\nn += 1\nprint(n)\n")
        assertEquals(listOf(1, 2, 3, 4), r.steps.map { it.line }.take(4))
        assertEquals("1", r.steps[1].vars.toMap()["n"])
        assertEquals("2", r.steps[3].vars.toMap()["n"])
        assertEquals(emptyList<String>(), r.outputAt(1).map { it.text })
        assertEquals(listOf("1"), r.outputAt(2).map { it.text })
        assertEquals(listOf("1", "2"), r.output.map { it.text })
    }

    @Test fun endlessLoopStops() {
        assumeTrue(LuauNative.available)
        val r = rec("local n = 0\nwhile true do\n\tn += 1\nend\n")
        assertEquals(2000, r.steps.size)
        assertTrue(r.output.last().text, "2000" in r.output.last().text)
    }
}
