package com.codr.app

import com.codr.app.javarun.Older
import org.junit.Assert.assertEquals
import org.junit.Test

/** Older has to do the same as the Java it stands in for. */
class OlderTest {
    @Test fun textBlocks() {
        val s = java.lang.String::class.java
        for (t in listOf("", "a", "  a\n    b\n  ", "  a  \n\n   b\n", "\ta\n\tb", "   \n  x\n ", "a\r\n b", "    a\n  ", "  a\n   \n  b"))
            assertEquals(s.getMethod("stripIndent").invoke(t), Older.stripIndent(t))
        for (t in listOf("", "a\\nb", "\\t\\s\\\"\\'\\\\", "\\101\\0\\377\\477", "x\\\ny", "x\\\r\ny"))
            assertEquals(s.getMethod("translateEscapes").invoke(t), Older.translateEscapes(t))
    }

    @Test fun versions() {
        assertEquals(1, Older.parse("25").compareTo(Older.parse("21")))
        assertEquals("25", Older.parse("25").toString())
    }
}
