package com.codr.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.codr.app.data.Block
import com.codr.app.data.CourseRepository
import com.codr.app.project.Bake
import com.codr.app.project.LessonScripts
import com.codr.app.project.LuauTreeWriter
import com.codr.app.project.Project
import com.codr.app.run.LuauNative
import com.codr.app.workspace.Camera
import com.codr.app.workspace.LessonWorld
import com.codr.app.workspace.SceneRenderer
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.concurrent.thread

/** Pictures of every 3D example and solution, to look through by eye: build/screens/lessons_*.png. Only with CODR_SHOTS set. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], shadows = [RealGles::class])
class LessonShots {
    private class Shot(val name: String, val code: String, val play: Boolean) {
        val camera = Camera()
        val world = object : LessonWorld({ k, t -> if (System.getenv("CODR_SHOTS") != "1") print("[$name $k] $t") }) {
            override fun onGui(cmd: String, data: String) {
                if (scene.stage.command(cmd, data)) return
                if (cmd == "camera") camera.command(data)
            }
        }
    }

    @Test fun lessons() {
        assumeTrue(LuauNative.available && DesktopGl.available && System.getenv("CODR_SHOTS") != null)
        val app = RuntimeEnvironment.getApplication()
        val shots = ArrayList<Shot>()
        for (l in CourseRepository(app).course("luau").lessons) {
            for ((i, b) in l.body.withIndex()) if (b is Block.Code && b.open in listOf("3d", "play")) shots += Shot("${l.id} $i", LessonScripts.inWorld(b.world, b.code), b.open == "play")
            l.exercise?.run?.let { shots += Shot("${l.id} answer", LessonScripts.inWorld(l.exercise!!.world, l.exercise!!.solution), it == "play") }
        }
        for (f in File("src/main/assets/luau/examples").listFiles()!!.sorted()) shots += Shot("example ${f.nameWithoutExtension}", f.readText(), f.name > "07")
        // CODR_SHOTS can also be the start of a lesson's name
        System.getenv("CODR_SHOTS")!!.let { want -> if (want != "1") shots.retainAll { it.name.startsWith(want) } }
        // CODR_FILE is one script of your own instead
        System.getenv("CODR_FILE")?.let { shots.clear(); shots += Shot("file", File(it).readText(), false) }
        val w = 360; val h = 300; val across = 5; val down = 5
        DesktopGl.open(w, h)
        val shim = LuauNative.shim(app)
        val label = Paint().apply { color = Color.WHITE; textSize = 18f; setShadowLayer(3f, 0f, 0f, Color.BLACK) }
        for ((page, some) in shots.chunked(across * down).withIndex()) {
            val sheet = Bitmap.createBitmap(w * across, h * down, Bitmap.Config.ARGB_8888)
            val running = some.chunked(9).flatMap { few ->
                few.map { s ->
                    if (s.play) { s.camera.follow = true; s.camera.distance = 26f; s.camera.pitch = 0.4f; s.camera.yaw = 0.35f }
                    val project = LuauTreeWriter.write(Project.blank("Example", s.code, Bake.parts(app, s.code)).roots)
                    val token = LuauNative.newCancelToken()
                    Triple(s, token, thread { LuauNative.run(shim, "", if (s.play) LuauNative.MODE_PLAY else LuauNative.MODE_3D, 8.0, token, s.world, project) })
                }.also { Thread.sleep(1500) }.onEach { (s, token, _) ->
                    val r = SceneRenderer(s.world.scene, s.camera, null, 1f)
                    r.onSurfaceCreated(null, null)
                    r.onSurfaceChanged(null, w, h)
                    repeat(3) { r.draw(0.2f) }
                    val i = some.indexOf(s)
                    val x = (i % across * w).toFloat(); val y = (i / across * h).toFloat()
                    Canvas(sheet).apply { drawBitmap(DesktopGl.picture(w, h), x, y, null); drawText(s.name, x + 8, y + 22, label) }
                    LuauNative.cancel(token)
                }
            }
            for ((s, _, t) in running) { t.join(3000); s.world.close() }
            File("build/screens").mkdirs()
            File("build/screens/${if (System.getenv("CODR_SHOTS") == "1") "lessons" else "some"}_${page + 1}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        println("${shots.size} pictures")
    }
}
