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
        assertTrue("terrain stays in the tree", a.keys.any { it.contains("Terrain") })
        // the default baseplate place has a SpawnLocation in Workspace
        assertTrue(a.keys.any { it.contains("SpawnLocation") })
    }

    /** Studio saved the same place twice; every property of every instance has to read the same from both. */
    @Test
    fun everyPropertyMatchesBetweenFormats() {
        val a = index(load("baseplate-751.rbxl").roots)
        val b = index(load("baseplate-751.rbxlx").roots)
        val wrong = ArrayList<String>()
        fun near(x: Any?, y: Any?): Boolean = when {
            x is PropValue.Num && y is PropValue.Num -> x.v == y.v || Math.abs(x.v - y.v) <= 1e-4 * Math.max(1.0, Math.abs(x.v))
            x is PropValue.Seq && y is PropValue.Seq -> x.kind == y.kind && x.v.size == y.v.size && x.v.indices.all { Math.abs(x.v[it] - y.v[it]) < 1e-3 }
            x is PropValue.Color && y is PropValue.Color -> Math.abs(x.r - y.r) + Math.abs(x.g - y.g) + Math.abs(x.b - y.b) < 1e-3
            x is PropValue.Vec3 && y is PropValue.Vec3 -> Math.abs(x.x - y.x) + Math.abs(x.y - y.y) + Math.abs(x.z - y.z) < 1e-2
            x is PropValue.Vec2 && y is PropValue.Vec2 -> Math.abs(x.x - y.x) + Math.abs(x.y - y.y) < 1e-3
            x is PropValue.Ref && y is PropValue.Ref -> true // ids depend on the order in the file
            else -> x == y
        }
        var count = 0
        for ((k, n) in a) for (p in n.props.keys + b[k]!!.props.keys) {
            count++
            if (!near(n.props[p], b[k]!!.props[p])) wrong += "$k.$p ${n.props[p]} / ${b[k]!!.props[p]}"
        }
        println("compared $count properties")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertTrue(count > 100)
    }

    @Test
    fun exportKeepsEverything() {
        val place = load("all-instances-415.rbxl")
        val back = reader().read(com.codr.app.roblox.RbxlxWriter.project(place.roots).toByteArray())
        val a = index(place.roots)
        val b = index(back.roots)
        assertEquals(a.keys, b.keys)
        val lost = ArrayList<String>()
        for ((k, n) in a) for ((p, v) in n.props) {
            val w = b[k]!!.props[p]
            if (w == null || w.javaClass != v.javaClass) lost += "$k.$p $v -> $w"
        }
        assertTrue(lost.size.toString() + "\n" + lost.take(40).joinToString("\n"), lost.isEmpty())
    }

    @Test
    fun attributesRoundTrip() {
        val all = PropValue.Attributes(linkedMapOf(
            "a" to PropValue.Str("hé"), "b" to PropValue.Bool(true), "c" to PropValue.Num(1.25), "d" to PropValue.UDim(0.5, -3.0),
            "e" to PropValue.UDim2(0.5, 1.0, 0.25, -2.0), "f" to PropValue.Color(1.0, 0.5, 0.0), "g" to PropValue.Vec2(1.0, 2.0), "h" to PropValue.Vec3(1.0, 2.0, 3.0),
            "i" to PropValue.CFrame(1.0, 2.0, 3.0, doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)), "j" to PropValue.NamedEnum("Material", 512),
            "k" to PropValue.Seq("ns", listOf(0.0, 1.0, 0.0, 1.0, 0.0, 0.5)), "l" to PropValue.Seq("cs", listOf(0.0, 1.0, 0.0, 0.0, 1.0, 0.0, 1.0, 0.0)),
            "m" to PropValue.Seq("nr", listOf(1.0, 2.0)), "n" to PropValue.Seq("rect", listOf(1.0, 2.0, 3.0, 4.0)), "o" to PropValue.Font("rbxasset://fonts/families/Arial.json", 700, 1),
        ))
        assertEquals(all, com.codr.app.project.AttributeBlob.read(com.codr.app.project.AttributeBlob.write(all)))
        val node = Node("Part").apply { props["Attributes"] = all }
        assertEquals(all, Node.fromJson(node.toJson()).props["Attributes"])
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
