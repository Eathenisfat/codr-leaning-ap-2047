package com.codr.app

import com.codr.app.project.LuauTreeWriter
import com.codr.app.project.Node
import com.codr.app.project.PlaceReader
import com.codr.app.project.PropValue
import com.codr.app.run.LuauHost
import com.codr.app.run.LuauNative
import com.codr.app.run.OutKind
import com.codr.app.workspace.Scene
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.Base64

/** Loads projects into the real runtime. Skipped without CODR_NATIVE. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectRunTest {
    private fun run(roots: List<Node>, code: String): String {
        assumeTrue(LuauNative.available)
        val scene = Scene()
        val out = StringBuilder()
        val token = LuauNative.newCancelToken()
        val host = object : LuauHost({ _, t -> if (t.trim() == "finished") LuauNative.cancel(token) else if ("Script stopped" !in t) out.append(t).append('\n') }) {
            override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
            override fun onPartRemove(id: Int) = scene.remove(id)
            override fun partTransform(id: Int) = scene.transform(id)
            override fun worldCommand(cmd: String, args: DoubleArray) = scene.command(cmd, args)
        }
        LuauNative.run(LuauNative.shim(RuntimeEnvironment.getApplication()), code + "\nprint('finished')", LuauNative.MODE_3D, 4.0, token, host, LuauTreeWriter.write(roots))
        scene.close()
        return out.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** One chunk at (1, 0, -1): a layer of half-full grass, the next of water, and air above. */
    private fun grid(big: Boolean): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(1); o.write(5)
        val pos = intArrayOf(1, 0, -1)
        for (k in 0 until 4) for (v in pos) o.write(if (big) v ushr (24 - 8 * k) else v ushr (8 * k))
        fun run(mat: Int, n: Int, full: Int? = null) {
            var left = n
            while (left > 0) {
                val c = minOf(left, 256)
                val count = c > 1
                o.write(mat or (if (full != null) 64 else 0) or (if (count) 128 else 0))
                full?.let { o.write(it) }
                if (count) o.write(c - 1)
                left -= c
            }
        }
        run(2, 1024, 128)
        run(1, 1023)
        o.write(0 or 64 or 128); o.write(0); o.write(0); o.write(51) // air holding a fifth of water
        run(0, 32768 - 2048)
        return o.toByteArray()
    }

    @Test
    fun terrainFromAFile() {
        for (big in listOf(true, false)) {
            val ws = Node("Workspace").apply {
                children += Node("Terrain").apply { props["SmoothGrid"] = PropValue.Bin(Base64.getEncoder().encodeToString(grid(big))) }
            }
            val got = run(listOf(ws), """
                local region = Region3.new(Vector3.new(128, 0, -128), Vector3.new(136, 12, -120))
                local m, f = workspace.Terrain:ReadVoxels(region, 4)
                print(m[1][1][1].Name, math.round(f[1][1][1] * 100), m[1][2][1].Name, f[1][2][1], m[1][3][1].Name)
                local last = workspace.Terrain:ReadVoxels(Region3.new(Vector3.new(252, 4, -4), Vector3.new(256, 8, 0)), 4)
                print(last[1][1][1].Name, workspace.Terrain:CountCells())
            """.trimIndent())
            assertEquals("Grass 50 Water 1 Air\nWater 2048", got.replace(Regex("[ \\t]+"), " "))
        }
    }

    @Test
    fun richPropertiesReachScripts() {
        val part = Node("Part", "Box", id = 5).apply {
            props["Attributes"] = PropValue.Attributes(mapOf("Worth" to PropValue.Num(5.0), "Kind" to PropValue.NamedEnum("Material", 512), "Where" to PropValue.Vec3(1.0, 2.0, 3.0)))
            props["CustomPhysicalProperties"] = PropValue.Seq("phys", listOf(2.0, 0.5, 0.25, 1.0, 1.0))
            children += Node("ParticleEmitter", "Dust", id = 6).apply {
                props["Size"] = PropValue.Seq("ns", listOf(0.0, 1.0, 0.0, 1.0, 3.0, 0.0))
                props["Lifetime"] = PropValue.Seq("nr", listOf(1.0, 2.0))
                props["Color"] = PropValue.Seq("cs", listOf(0.0, 1.0, 0.0, 0.0, 1.0, 0.0, 0.0, 1.0))
                props["Texture"] = PropValue.Str("rbxassetid://12")
            }
        }
        val other = Node("Part", "Lid", id = 7)
        val weld = Node("WeldConstraint", "W", id = 8).apply { props["Part0"] = PropValue.Ref(5); props["Part1"] = PropValue.Ref(7) }
        val got = run(listOf(Node("Workspace", children = arrayListOf(part, other, weld))), """
            local b = workspace.Box
            print(b:GetAttribute("Worth"), b:GetAttribute("Kind").Name, b:GetAttribute("Where"))
            print(b.CustomPhysicalProperties.Density, b.Dust.Size.Keypoints[2].Value, b.Dust.Lifetime.Max, b.Dust.Color.Keypoints[2].Value, b.Dust.Texture)
            print(workspace.W.Part0, workspace.W.Part1)
        """.trimIndent()).replace(Regex("[ \\t]+"), " ")
        assertEquals("5 Wood 1, 2, 3\n2 3 2 0, 0, 1 rbxassetid://12\nBox Lid", got)
    }

    @Test
    fun aWholeOldPlaceLoadsCleanly() {
        val place = PlaceReader { src, size -> com.github.luben.zstd.Zstd.decompress(src, size) }
            .read(javaClass.getResourceAsStream("/places/all-instances-415.rbxl")!!.readBytes())
        assertEquals("ok", run(place.roots, "print('ok')"))
    }
}
