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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.material3.NavigationBarItem
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Person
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
    data object Profile : Screen
    data class LessonDone(val language: String, val lessonId: String, val xp: Int, val accuracy: Int, val nextId: String?) : Screen
}

enum class InstallState { NOT_INSTALLED, INSTALLING, INSTALLED, FAILED }

class AppState(context: Context) {
    val appContext: Context = context.applicationContext
    val courses = CourseRepository(appContext)
    val progress = Progress(appContext)
    val runners = Runners(appContext)
    val projects = com.codr.app.project.ProjectStore(appContext)
    val claudeSettings = com.codr.app.ai.ClaudeSettings(appContext)

    /** Projects currently loaded, shared by the workspace screen and Claude's tools. */
    private val openProjects = HashMap<String, com.codr.app.project.Project>()

    /** Bumped when something other than the screen (Claude, MCP) changes a project. */
    var projectEdits by androidx.compose.runtime.mutableIntStateOf(0)

    fun openProject(id: String): com.codr.app.project.Project? =
        openProjects[id] ?: projects.load(id)?.also { openProjects[id] = it }

    fun rememberProject(p: com.codr.app.project.Project) {
        openProjects[p.id] = p
    }
    val claude = com.codr.app.ai.Claude(claudeSettings)
    val workspaceTools by lazy { com.codr.app.ai.WorkspaceTools(this) }
    val assistant by lazy { com.codr.app.ai.WorkspaceAssistant(claude, workspaceTools) }

    /** The MCP server, while it's switched on in Settings. */
    var mcp by androidx.compose.runtime.mutableStateOf<com.codr.app.ai.McpServer?>(null)
    var tunnel by androidx.compose.runtime.mutableStateOf<com.codr.app.ai.PublicTunnel?>(null)
    var tunnelUrl by androidx.compose.runtime.mutableStateOf<String?>(null)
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

    /** The four tabs at the bottom. Switching tabs starts a fresh history. */
    val tabs = listOf(Screen.Home, Screen.Playground(), Screen.Projects, Screen.Profile)

    fun isTab(s: Screen) = s == Screen.Home || s == Screen.Projects || s == Screen.Profile || s == Screen.Playground()

    fun switchTab(screen: Screen) {
        stack.clear()
        stack.add(screen)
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
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.current,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen",
                modifier = Modifier.weight(1f),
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
                        Screen.Profile -> ProfileScreen(state)
                        is Screen.LessonDone -> LessonDoneScreen(state, screen)
                    }
                }
            }
            if (state.stack.size == 1 && state.isTab(state.current)) BottomTabs(state)
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun BottomTabs(state: AppState) {
    val items = listOf(
        Triple(Screen.Home, "Learn", androidx.compose.material.icons.Icons.Outlined.School),
        Triple(Screen.Playground(), "Practice", androidx.compose.material.icons.Icons.Outlined.Code),
        Triple(Screen.Projects, "Build", androidx.compose.material.icons.Icons.Outlined.ViewInAr),
        Triple(Screen.Profile, "Profile", androidx.compose.material.icons.Icons.Outlined.Person),
    )
    androidx.compose.material3.NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        modifier = Modifier.navigationBarsPadding(),
    ) {
        for ((screen, label, icon) in items) {
            NavigationBarItem(
                selected = state.current == screen,
                onClick = { if (state.current != screen) state.switchTab(screen) },
                icon = { androidx.compose.material3.Icon(icon, contentDescription = null) },
                label = { androidx.compose.material3.Text(label, style = MaterialTheme.typography.labelMedium) },
                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        }
    }
}
