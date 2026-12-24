package com.codr.app

import androidx.test.core.app.ApplicationProvider
import com.codr.app.data.RobloxApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RobloxApiTest {
    private val api = RobloxApi(ApplicationProvider.getApplicationContext())

    @Test fun everyPageOpens() {
        val all = ApplicationProvider.getApplicationContext<android.content.Context>().assets.open("api/docs.bin").use { it.readBytes() }
        for (e in api.entries) assertEquals(e.members.size, api.parse(e, all.copyOfRange(e.at, e.at + e.length)).members.count { it.kind != "math" })
        assertEquals("Workspace", api.page(api.entry("class", "Workspace")!!).entry.name)
    }

    @Test fun searchPutsTheObviousFirst() {
        assertEquals("Part", api.search("part", null).first().entry.name)
        assertEquals("Touched", api.search("touched", null).first().member)
        assertEquals("WalkSpeed", api.search("Humanoid.walk", null).first().member)
        assertTrue(api.search("zzzz", null).isEmpty())
        assertEquals("enum", api.find("Enum.Material")!!.kind)
    }
}
