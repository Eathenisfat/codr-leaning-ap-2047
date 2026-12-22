package com.codr.app.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.codr.app.data.CourseRepository
import com.codr.app.data.Progress
import com.codr.app.run.OutKind
import com.codr.app.run.Runners
import com.codr.app.ui.theme.CodrTheme
import com.codr.app.workspace.WorkspaceScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class Course(val language: String) : Screen
    data class Lesson(val language: String, val lessonId: String) : Screen
    data class Placement(val language: String) : Screen
    data class Playground(val language: String? = null, val code: String? = null) : Screen
    data class Workspace(val projectId: String? = null, val code: String? = null) : Screen
    data object Projects : Screen
    data object Settings : Screen
}

enum class InstallState { NOT_INSTALLED, INSTALLING, INSTALLED, FAILED }

class AppState(context: Context) {
    val appContext: Context = context.applicationContext
    val courses = CourseRepository(appContext)
    val progress = Progress(appContext)
    val runners = Runners(appContext)
    val projects = com.codr.app.project.ProjectStore(appContext)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()

    fun go(screen: Screen) {
        stack.add(screen)
    }

    /** Replaces the current screen, e.g. moving to the next lesson. */
    fun replace(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    // ---- installing languages --------------------------------------------------------------

    private val installing = mutableStateMapOf<String, InstallState>()
    val installErrors = mutableStateMapOf<String, String>()

    fun installState(language: String): InstallState =
        installing[language] ?: if (progress.isInstalled(language)) InstallState.INSTALLED else InstallState.NOT_INSTALLED

    /**
     * The runtimes ship inside the app, so "installing" unpacks and starts the language once
     * and runs a tiny test program to make sure it works on this phone.
     */
    fun install(language: String) {
        if (installing[language] == InstallState.INSTALLING) return
        installing[language] = InstallState.INSTALLING
        installErrors.remove(language)
        scope.launch {
            try {
                val runner = runners.forLanguage(language)
                if (runner != null) {
                    runner.warmUp()
                    val test = when (language) {
                        "luau" -> "print(\"ok\")"
                        "python" -> "print('ok')"
                        else -> "console.log('ok')"
                    }
                    val out = StringBuilder()
                    val ok = runner.run(test, "") { kind, text -> if (kind == OutKind.OUT) out.append(text) }
                    check(ok && out.trim().toString() == "ok") { "The test program didn't run correctly." }
                }
                progress.setInstalled(language, true)
                installing.remove(language)
            } catch (e: Throwable) {
                installErrors[language] = e.message ?: e.toString()
                installing[language] = InstallState.FAILED
            }
        }
    }

    fun uninstall(language: String) {
        progress.setInstalled(language, false)
        installing.remove(language)
    }
}

@Composable
fun CodrApp(state: AppState) {
    CodrTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BackHandler(enabled = state.stack.size > 1) { state.back() }
            val holder = rememberSaveableStateHolder()
            AnimatedContent(
                targetState = state.current,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen",
            ) { screen ->
                holder.SaveableStateProvider(screen.toString()) {
                    when (screen) {
                        Screen.Home -> HomeScreen(state)
                        is Screen.Course -> CourseScreen(state, screen.language)
                        is Screen.Lesson -> LessonScreen(state, screen.language, screen.lessonId)
                        is Screen.Placement -> PlacementScreen(state, screen.language)
                        is Screen.Playground -> PlaygroundScreen(state, screen.language, screen.code)
                        is Screen.Workspace -> WorkspaceScreen(state, screen.projectId, screen.code)
                        Screen.Projects -> com.codr.app.workspace.ProjectsScreen(state)
                        Screen.Settings -> SettingsScreen(state)
                    }
                }
            }
        }
    }
}
