package com.codr.app

import com.codr.app.project.LuauTreeWriter
import com.codr.app.project.Node
import com.codr.app.project.PlaceReader
import com.codr.app.project.PropValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reads sample files from rbx-test-files (MIT, The Rojo Developers), saved by real Roblox Studio
 * versions, and checks the binary and XML versions of each file give the same tree.
 */
class PlaceReaderTest {
    private fun reader() = PlaceReader { src, size -> com.github.luben.zstd.Zstd.decompress(src, size) }

    private fun load(name: String) = reader().read(javaClass.getResourceAsStream("/places/$name")!!.readBytes())

    private fun index(roots: List<Node>): Map<String, Node> {
        val out = LinkedHashMap<String, Node>()
        fun go(n: Node, path: String) {
            var p = "$path/${n.className}:${n.name}"
            var i = 2
            while (p in out) p = "$path/${n.className}:${n.name}#${i++}"
            out[p] = n
            n.children.forEach { go(it, p) }
        }
        roots.forEach { go(it, "") }
        return out
    }

    @Test
    fun binaryAndXmlBaseplatesMatch() {
        val bin = load("baseplate-751.rbxl")
        val xml = load("baseplate-751.rbxlx")
        val a = index(bin.roots)
        val b = index(xml.roots)
        assertEquals(b.keys, a.keys)
        val plate = a.entries.first { it.key.endsWith("Part:Baseplate") }.value
        val plateXml = b.entries.first { it.key.endsWith("Part:Baseplate") }.value
        assertEquals(plateXml.props["Size"], plate.props["Size"])
        assertEquals(plateXml.props["CFrame"], plate.props["CFrame"])
        assertEquals(plateXml.props["Color"], plate.props["Color"])
        assertEquals(PropValue.Bool(true), plate.props["Anchored"])
        assertTrue("terrain is reported", bin.hadTerrain)
        // the default baseplate place has a SpawnLocation in Workspace
        assertTrue(a.keys.any { it.contains("SpawnLocation") })
    }

    @Test
    fun specialRotationIdsMatchXml() {
        val a = index(load("cframe-special-cases.rbxm").roots)
        val b = index(load("cframe-special-cases.rbxmx").roots)
        assertEquals(b.keys, a.keys)
        var checked = 0
        for ((k, n) in a) {
            val cf = (n.props["CFrame"] ?: n.props["Value"]) as? PropValue.CFrame ?: continue
            val want = (b[k]!!.props["CFrame"] ?: b[k]!!.props["Value"]) as PropValue.CFrame
            for (i in 0..8) assertEquals("$k R$i", want.r[i], cf.r[i], 1e-5)
            assertEquals(want.x, cf.x, 1e-4)
            checked++
        }
        assertTrue("checked $checked parts", checked >= 20)
    }

    @Test
    fun scriptsKeepTheirSource() {
        val a = index(load("default-inserted-modulescript.rbxm").roots)
        val b = index(load("default-inserted-modulescript.rbxmx").roots)
        val mod = a.values.first { it.className == "ModuleScript" }
        assertNotNull(mod.source)
        assertTrue(mod.source!!.contains("return module"))
        assertEquals(b.values.first { it.className == "ModuleScript" }.source, mod.source)
    }

    @Test
    fun olderLz4FileLoads() {
        val place = load("all-instances-415.rbxl")
        val all = index(place.roots)
        assertTrue("got ${all.size}, skipped ${place.skippedClasses}", all.size > 50)
        // the tree survives a JSON round trip and can be written as Luau
        for (r in place.roots) {
            val back = Node.fromJson(r.toJson())
            assertEquals(index(listOf(r)).keys, index(listOf(back)).keys)
        }
        val lua = LuauTreeWriter.write(place.roots)
        assertTrue(lua.startsWith("return function("))
    }

    @Test
    fun luauStringsEscapeEverything() {
        assertEquals("\"a\\\"b\\\\c\\nd\\001\"", LuauTreeWriter.str("a\"b\\c\nd\u0001"))
    }

    /** Writes converted places for tools/luau_host to run (see README). */
    @Test
    fun writeLuauForHarness() {
        val out = java.io.File("build/place-luau").apply { mkdirs() }
        for (name in listOf("baseplate-751.rbxl", "all-instances-415.rbxl")) {
            java.io.File(out, "$name.luau").writeText(LuauTreeWriter.write(load(name).roots))
        }
    }
}
