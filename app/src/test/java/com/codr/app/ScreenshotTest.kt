package com.codr.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.codr.app.ui.AppState
import com.codr.app.ui.CodrApp
import com.codr.app.ui.Screen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Renders the main screens to PNGs (build/outputs/roborazzi) so the UI can be checked
 * without a phone. Running code isn't possible here (no Android native libraries on the JVM).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTest {
    private fun state(): AppState {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val today = LocalDate.now()
        val days = listOf(0L, 1L, 2L, 4L, 5L).map { today.minusDays(it).toString() }.toSet()
        ctx.getSharedPreferences("progress", Context.MODE_PRIVATE).edit()
            .putString("recent", "luau,python,html")
            .putStringSet("completed", setOf("lu-print", "lu-first-part", "lu-comments", "lu-variables", "py-print"))
            .putStringSet("activeDays", days)
            .putInt("bestStreak", 6)
            .putString("lastLesson", "luau/lu-change")
            .putString("placement_python", "intermediate")
            .putString("cards", today.toEpochDay().let { "luau/lu-print/q0=5,${it + 60};luau/lu-first-part/q0=2,${it + 3};luau/lu-comments/q0=0,$it" })
            .putInt("xp", 140)
            .putString("xpByDay", listOf(0L to 20, 1L to 35, 2L to 15, 4L to 50, 5L to 10).joinToString(";") { (d, v) -> today.minusDays(d).toString() + "=" + v })
            .commit()
        return AppState(ctx)
    }

    private fun shot(name: String, screen: Screen? = null) {
        val s = state()
        if (screen != null) s.go(screen)
        captureRoboImage("build/screens/$name.png") { Static { CodrApp(s) } }
    }

    @Test fun home() = shot("home")
    @Test @Config(qualifiers = "+night") fun homeDark() = shot("home_dark")
    @Test fun course() = shot("course_luau", Screen.Course("luau"))
    @Test fun coursePython() = shot("course_python", Screen.Course("python"))
    @Test @Config(qualifiers = "w400dp-h2400dp-xhdpi") fun lesson() = shot("lesson", Screen.Lesson("luau", "lu-properties"))
    @Test @Config(qualifiers = "w400dp-h2400dp-night-xhdpi") fun lessonDark() = shot("lesson_dark", Screen.Lesson("python", "py-lists"))
    @Test @Config(qualifiers = "w400dp-h1600dp-xhdpi") fun quizLesson() = shot("lesson_java", Screen.Lesson("java", "java-files"))
    @Test fun steps() {
        val code = "def add(a, b):\n    c = a + b\n    return c\n\ntotal = 0\nfor n in [3, 4]:\n    total = add(total, n)\n    print(\"So far\", total)\n"
        fun step(line: Int, where: String, vararg v: Pair<String, String>) = com.codr.app.run.Step(line, where, v.toList())
        val rec = com.codr.app.ui.Recording(
            listOf(step(2, "add", "a" to "0", "b" to "3"), step(8, "", "total" to "3", "n" to "3"), step(7, "", "total" to "3", "n" to "4"),
                step(2, "add", "a" to "3", "b" to "4"), step(3, "add", "a" to "3", "b" to "4", "c" to "7")),
            listOf(com.codr.app.ui.OutLine(com.codr.app.run.OutKind.OUT, "So far 3")), listOf(0, 0, 1, 1, 1),
        )
        captureRoboImage("build/screens/steps.png") { Static { com.codr.app.ui.theme.CodrTheme { androidx.compose.material3.Surface { com.codr.app.ui.StepView(rec, "python", code, startAt = 4) {} } } } }
    }
    @Test fun players() = captureRoboImage("build/screens/players.png") { Static { com.codr.app.ui.theme.CodrTheme { androidx.compose.material3.Surface {
        com.codr.app.workspace.PlayersPanel(com.codr.app.workspace.Others.parse("p\tZoe\np\tMax\nm\tZoe\tBuy\t\"welcome\", {1, 2}\nr\tReplicatedStorage.Buy\tRemoteEvent\nr\tReplicatedStorage.Trade\tRemoteFunction")) {}
    } } } }
    @Test fun hunts() = shot("hunts", Screen.Hunts("python"))
    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi") fun hunt() = shot("hunt", Screen.Hunt("java", "hunt-ja-4"))
    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi") fun review() = shot("review", Screen.Review)
    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi") fun map() = shot("map", Screen.Map("luau"))
    @Test @Config(qualifiers = "w400dp-h1100dp-night-xhdpi") fun mapDark() = shot("map_dark", Screen.Map("luau"))
    @Test fun api() = shot("api", Screen.RobloxApi)
    @Test @Config(qualifiers = "w400dp-h1600dp-xhdpi") fun apiPage() = shot("api_part", Screen.ApiPage("class", "Humanoid", "MoveTo"))
    @Test @Config(qualifiers = "w400dp-h1600dp-night-xhdpi") fun apiExample() = shot("api_example", Screen.ApiPage("class", "ParticleEmitter"))
    @Test @Config(qualifiers = "w400dp-h3200dp-xhdpi") fun gameLesson() = shot("lesson_game", Screen.Lesson("luau", "si-2"))
    @Test fun placement() = shot("placement", Screen.Placement("luau"))
    @Test fun playground() = shot("playground", Screen.Playground("luau"))
    @Test fun playgroundGodot() = shot("playground_godot", Screen.Playground("gdscript"))
    @Test @Config(qualifiers = "w400dp-h3000dp-xhdpi") fun godotLesson() = shot("lesson_godot", Screen.Lesson("gdscript", "gd-body"))
    @Test fun courseNew() = shot("course_js", Screen.Course("javascript"))
    @Test @Config(qualifiers = "w400dp-h1600dp-xhdpi") fun settings() = shot("settings", Screen.Settings)
    @Test fun projects() {
        val s = state()
        s.projects.saveNow(com.codr.app.project.Project.blank("Lava obby", "print('hi')"))
        s.go(Screen.Projects)
        captureRoboImage("build/screens/projects.png") { Static { CodrApp(s) } }
    }

    @Test @Config(qualifiers = "w400dp-h1400dp-xhdpi") fun workspaceExplorer() {
        val s = state()
        val p = com.codr.app.project.Project.blank("Lava obby", "print('hi')")
        p.service("StarterGui").children += com.codr.app.workspace.newNode("ScreenGui").apply {
            children += com.codr.app.workspace.newNode("TextLabel")
        }
        p.renumber()
        s.projects.saveNow(p)
        s.go(Screen.Workspace(p.id))
        captureRoboImage("build/screens/workspace.png") { Static { CodrApp(s) } }
    }
    @Test @Config(qualifiers = "w400dp-h1300dp-xhdpi") fun profile() = shot("profile", Screen.Profile)
    @Test fun lessonDone() = shot("lesson_done", Screen.LessonDone("luau", "lu-if", 20, 100, "lu-logic"))
    @Test @Config(qualifiers = "w400dp-h1600dp-xhdpi") fun coursePath() = shot("course_path", Screen.Course("luau"))
    @Test @Config(qualifiers = "w400dp-h1100dp-night-xhdpi") fun homeDarkTall() = shot("home_dark_tall")
}

@androidx.compose.runtime.Composable
fun Static(content: @androidx.compose.runtime.Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(com.codr.app.ui.LocalStaticUi provides true, content = content)
