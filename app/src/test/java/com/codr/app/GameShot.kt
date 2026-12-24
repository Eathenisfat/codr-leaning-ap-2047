package com.codr.app

import com.codr.app.run.LuauHost
import com.codr.app.run.LuauNative
import com.codr.app.run.OutKind
import com.codr.app.workspace.Camera
import com.codr.app.workspace.GuiPage
import com.codr.app.workspace.GuiPainter
import com.codr.app.workspace.Scene
import com.codr.app.workspace.SceneRenderer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/** Runs real games in the real runtime and draws them with the real renderer. Skipped without CODR_NATIVE and CODR_GLES. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], shadows = [RealGles::class])
class GameShot {
    private val w = 720
    private val h = 1000

    private fun play(name: String, code: String, seconds: Double, play: Boolean = true, look: (Camera) -> Unit = {}) {
        assumeTrue(LuauNative.available && DesktopGl.available)
        DesktopGl.open(w, h)
        val scene = Scene()
        val camera = Camera()
        val events = ConcurrentLinkedQueue<String>()
        val errors = ConcurrentLinkedQueue<String>()
        var page = GuiPage.EMPTY
        val host = object : LuauHost({ k, t -> print("[$k] $t"); if (k == OutKind.ERROR && "Script stopped" !in t) errors += t }) {
            override fun onPartUpdate(id: Int, fields: DoubleArray) = scene.update(id, fields)
            override fun onPartRemove(id: Int) = scene.remove(id)
            override fun partTransform(id: Int) = scene.transform(id)
            override fun pollTouches() = scene.pollTouches()
            override fun worldCommand(cmd: String, args: DoubleArray) = scene.command(cmd, args)
            override fun pollEvents() = generateSequence { events.poll() }.toList().toTypedArray()
            override fun onGui(cmd: String, data: String) {
                if (scene.stage.command(cmd, data)) return
                if (cmd == "camera") camera.command(data)
                if (cmd == "gui") page = GuiPage.parse(data)
            }
        }
        scene.clear()
        if (play) { camera.follow = true; camera.distance = 26f; camera.pitch = 0.35f }
        look(camera)
        val renderer = SceneRenderer(scene, camera, null, 1.8f)
        renderer.onSurfaceCreated(null, null)
        renderer.onSurfaceChanged(null, w, h)
        val shim = LuauNative.shim(RuntimeEnvironment.getApplication())
        val token = LuauNative.newCancelToken()
        val script = thread { LuauNative.run(shim, code, if (play) LuauNative.MODE_PLAY else LuauNative.MODE_3D, 8.0, token, host, "") }
        var t = 0.0
        while (t < seconds) {
            val f = camera.frame()
            events += "view ${w / 1.8f} ${h / 1.8f} " + f.joinToString(" ")
            renderer.panels = page.panels
            val from = System.nanoTime()
            scene.step(1 / 60.0)
            renderer.draw(1 / 60f)
            Thread.sleep(((16_000_000 - (System.nanoTime() - from)) / 1_000_000).coerceAtLeast(1))
            t += maxOf(1 / 60.0, (System.nanoTime() - from) / 1e9)
        }
        LuauNative.cancel(token)
        script.join(3000)
        assertEquals("OpenGL error", 0, DesktopGl.error())
        val img = DesktopGl.picture(w, h)
        // the game's own screen on top
        android.graphics.Canvas(img).apply { scale(1.8f, 1.8f); GuiPainter(null).draw(this, page.screen) }
        File("build/screens").mkdirs()
        File("build/screens/game_$name.png").outputStream().use { img.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(emptyList<String>(), errors.toList())
        scene.close()
    }

    private fun game(name: String) = File("src/test/resources/games/$name.luau").readText()

    @Test fun effects() = play("effects", game("effects"), 3.0, look = { it.distance = 44f; it.yaw = 0.3f })
    @Test fun night() = play("night", game("effects") + "\ngame.Lighting.ClockTime = 0\n", 3.0, look = { it.distance = 44f; it.yaw = 0.3f })
    @Test fun screen() = play("screen", game("screen"), 2.0)
    @Test fun land() = play("land", game("land"), 2.5, look = { it.distance = 90f; it.pitch = 0.5f })
}
