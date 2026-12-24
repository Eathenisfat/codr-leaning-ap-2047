package com.codr.app

import com.codr.app.data.Exercise
import com.codr.app.project.Bake
import com.codr.app.project.LessonScripts
import com.codr.app.project.LuauTreeWriter
import com.codr.app.project.Project
import com.codr.app.run.LuauNative
import com.codr.app.run.OutKind
import com.codr.app.ui.checkExercise
import com.codr.app.ui.checkedCode
import com.codr.app.workspace.LessonWorld
import com.codr.app.workspace.showProject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Every lesson, run the way the app runs it: Check in a lesson, and "See it", "Run in 3D" and "Play it" as a project. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LessonsInAppTest {
    private lateinit var shim: String
    private val clock: ScheduledExecutorService = Executors.newScheduledThreadPool(2)
    private val course by lazy { com.codr.app.data.CourseRepository(RuntimeEnvironment.getApplication()).course("luau") }

    @Before fun ready() {
        assumeTrue(LuauNative.available)
        shim = LuauNative.shim(RuntimeEnvironment.getApplication())
    }

    private class Ran(val ok: Boolean, val lines: List<Pair<OutKind, String>>, val mark: String?)

    private fun run(code: String, how: String?, seconds: Double, project: String = ""): Ran {
        val token = LuauNative.newCancelToken()
        val lines = ArrayList<Pair<OutKind, String>>()
        var mark: String? = null
        val world = LessonWorld { k, t ->
            if (mark == null) { if (t.startsWith('\u0001')) { mark = t.drop(1).trim(); LuauNative.cancel(token) } else if ("Script stopped" !in t) lines += k to t }
        }
        val stop = clock.schedule({ LuauNative.cancel(token) }, (seconds * 1000).toLong(), TimeUnit.MILLISECONDS)
        val mode = when (how) { "play" -> LuauNative.MODE_PLAY; "3d" -> LuauNative.MODE_3D; else -> LuauNative.MODE_TEXT }
        val ok = LuauNative.run(shim, code, mode, 8.0, token, world, project)
        stop.cancel(false)
        world.close()
        return Ran(ok, lines, mark)
    }

    private fun all(jobs: List<Pair<String, () -> String?>>) {
        val pool = Executors.newFixedThreadPool(10)
        val bad = jobs.map { (name, job) -> pool.submit(Callable { job()?.let { "$name: $it" } }) }.mapNotNull { it.get() }
        pool.shutdown()
        File("build/lesson_problems_${jobs.size}.txt").writeText(bad.joinToString("\n"))
        println("${jobs.size} runs, ${bad.size} with problems")
        assertEquals("", bad.joinToString("\n"))
    }

    private fun trouble(r: Ran) = r.lines.filter { it.first == OutKind.ERROR || it.first == OutKind.WARN }.joinToString(" / ") { it.second.trim() }.ifEmpty { null }

    private fun project(code: String) = Project.blank("Example", code, Bake.parts(RuntimeEnvironment.getApplication(), code))

    @Test fun partsAreInTheProject() {
        val ex = course.lessons.first { it.id == "ob-1" }.exercise!!
        val p = project(LessonScripts.inWorld(ex.world, ex.solution))
        val workspace = p.roots.first { it.className == "Workspace" }
        assertEquals(listOf("Baseplate", "Course"), workspace.children.map { it.name }.filter { it == "Baseplate" || it == "Course" })
        assertEquals(10, workspace.children.first { it.name == "Course" }.children.size)
        // one place to start: the course's own
        var spawns = 0
        workspace.walk { if (it.className == "SpawnLocation") spawns++ }
        assertEquals(1, spawns)
        assertEquals(listOf("Paint"), p.scripts().map { it.name })
        assertEquals(listOf("Course"), Bake.names(RuntimeEnvironment.getApplication(), ex.world!!))
    }

    /** Before anything runs, the 3D view shows what's in the Explorer: nothing moves and no script starts. */
    @Test fun partsShowBeforeRunning() {
        val app = RuntimeEnvironment.getApplication()
        for (f in File("src/main/assets/luau/examples").listFiles()!!.sorted()) {
            val p = project(f.readText())
            p.service("Workspace").children += com.codr.app.workspace.newNode("Part").apply { name = "Loose"; props["Anchored"] = com.codr.app.project.PropValue.Bool(false) }
            p.renumber()
            val scene = com.codr.app.workspace.Scene()
            val renderer = com.codr.app.workspace.SceneRenderer(scene, com.codr.app.workspace.Camera(), null, 1f)
            // twice, as after an edit
            showProject(app, LuauTreeWriter.write(p.roots, scripts = false), scene, renderer)
            val nodes = showProject(app, LuauTreeWriter.write(p.roots, scripts = false), scene, renderer)
            repeat(30) { scene.step(1 / 60.0) }
            val wanted = ArrayList<com.codr.app.project.Node>()
            p.service("Workspace").walk { if ("Size" in it.props) wanted += it }
            val shown = scene.snapshot()
            assertEquals(f.name, wanted.map { it.id }.sorted(), shown.mapNotNull { nodes[it.id] }.sorted())
            assertEquals(f.name, wanted.size, shown.size)
            for (part in shown) {
                val at = p.findById(nodes[part.id]!!)!!.props["CFrame"] as com.codr.app.project.PropValue.CFrame
                assertEquals(f.name, at.y, part.pos[1], 0.01)
            }
            scene.close()
        }
    }

    @Test fun checkAcceptsEverySolution() = all(
        course.lessons.filter { it.exercise != null }.map { l ->
            val ex: Exercise = l.exercise!!
            l.id to {
                val world = ex.run != null || ex.check != null
                val r = run(LessonScripts.inWorld(ex.world, checkedCode(ex, ex.solution)), ex.run, 15.0)
                val c = checkExercise(ex, ex.solution, r.lines.filter { it.first == OutKind.OUT }.joinToString("") { it.second }, r.ok || r.mark != null)
                (c.problems + if (world && r.mark != "ok") listOf(r.mark ?: "never finished", trouble(r) ?: "") else emptyList()).joinToString(" / ").ifEmpty { null }
            }
        }
    )

    @Test fun everythingRunsAsAProject() {
        val jobs = ArrayList<Pair<String, () -> String?>>()
        fun add(name: String, script: String, how: String, world: String? = null) {
            val code = LessonScripts.inWorld(world, script)
            jobs += name to { trouble(run("", how, 4.0, LuauTreeWriter.write(project(code).roots))) }
        }
        for (l in course.lessons) {
            for ((i, b) in (l.body + (l.exercise?.prompt ?: emptyList())).withIndex())
                if (b is com.codr.app.data.Block.Code && b.open in listOf("3d", "play")) add("${l.id} example $i", b.code, b.open!!, b.world)
            l.exercise?.run?.let { how -> add("${l.id} solution", l.exercise!!.solution, how, l.exercise!!.world); add("${l.id} starter", l.exercise!!.starter, how, l.exercise!!.world) }
        }
        for (f in File("src/main/assets/luau/examples").listFiles()!!.sorted()) {
            add(f.name, f.readText(), "play")
            add(f.name + " 3d", f.readText(), "3d")
        }
        all(jobs)
    }
}
