package com.codr.app

import com.codr.app.roblox.RbxlxWriter
import com.codr.app.workspace.Part
import com.codr.app.workspace.Shape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

class RbxlxTest {
    private fun parse(xml: String) =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream()).documentElement

    private fun items(root: Element) = (0 until root.getElementsByTagName("Item").length)
        .map { root.getElementsByTagName("Item").item(it) as Element }

    @Test
    fun scriptExportKeepsSourceExactly() {
        val source = "print(\"a < b & c\")\nlocal t = {[1]=2}\nprint(t[t[1]]) -- ]]> tricky\n"
        val root = parse(RbxlxWriter.withScript(source))
        assertEquals("roblox", root.tagName)
        val classes = items(root).map { it.getAttribute("class") }
        assertEquals(listOf("Workspace", "Part", "SpawnLocation", "ServerScriptService", "Script"), classes)
        val src = root.getElementsByTagName("ProtectedString").item(0).textContent
        assertEquals(source, src)
        val refs = items(root).map { it.getAttribute("referent") }
        assertEquals(refs.size, refs.toSet().size)
    }

    @Test
    fun snapshotWritesParts() {
        val ball = Part(5).apply {
            shape = Shape.BALL
            pos[1] = 10.0
            size.fill(3.0)
            color[0] = 1f; color[1] = 0f; color[2] = 0f
        }
        val root = parse(RbxlxWriter.snapshot(listOf(ball)))
        val parts = items(root).filter { it.getAttribute("class") == "Part" }
        assertEquals(2, parts.size) // the ball and an added baseplate
        val xml = RbxlxWriter.snapshot(listOf(ball))
        assertTrue(xml.contains("<token name=\"shape\">0</token>"))
        assertTrue(xml.contains("<Color3uint8 name=\"Color3uint8\">4294901760</Color3uint8>")) // 0xFFFF0000
    }
}

class ProjectExportTest {
    @Test
    fun projectRoundTripsThroughRobloxXml() {
        val p = com.codr.app.project.Project.blank("Test", "print('hi') -- ]]> & <tag>")
        val gui = com.codr.app.project.Node("ScreenGui", "HUD").apply {
            children += com.codr.app.project.Node("TextLabel", "Score").apply {
                props["Text"] = com.codr.app.project.PropValue.Str("Score: 0")
                props["Size"] = com.codr.app.project.PropValue.UDim2(0.0, 200.0, 0.0, 50.0)
                props["BackgroundColor3"] = com.codr.app.project.PropValue.Color(1.0, 0.5, 0.0)
            }
        }
        p.service("StarterGui").children += gui
        p.renumber()
        val xml = RbxlxWriter.project(p.roots)
        val back = com.codr.app.project.PlaceReader { _, _ -> null }.read(xml.toByteArray())
        val names = ArrayList<String>()
        for (r in back.roots) r.walk { names.add(it.className + ":" + it.name) }
        assertTrue(names.containsAll(listOf("Script:Main", "Part:Baseplate", "SpawnLocation:SpawnLocation", "TextLabel:Score")))
        var main: com.codr.app.project.Node? = null
        var label: com.codr.app.project.Node? = null
        var plate: com.codr.app.project.Node? = null
        for (r in back.roots) r.walk {
            if (it.name == "Main") main = it
            if (it.name == "Score") label = it
            if (it.name == "Baseplate") plate = it
        }
        assertEquals("print('hi') -- ]]> & <tag>", main!!.source)
        assertEquals(com.codr.app.project.PropValue.Str("Score: 0"), label!!.props["Text"])
        assertEquals(com.codr.app.project.PropValue.UDim2(0.0, 200.0, 0.0, 50.0), label!!.props["Size"])
        assertEquals(com.codr.app.project.PropValue.Vec3(512.0, 16.0, 512.0), plate!!.props["Size"])
    }
}
