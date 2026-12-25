package com.codr.app.run

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File

/** Whether this program uses raylib, in any of the languages. */
fun isGame(code: String) = GAME.containsMatchIn(code)
private val GAME = Regex("""^\s*(#\s*include\s*[<"](raylib|rlgl)\.h|(from|import)\s+(pyray|raylib)\b|import\s+(static\s+)?com\.raylib\.|using\s+(static\s+)?Raylib_cs\b)|\bInitWindow\s*\(""", RegexOption.MULTILINE)

/** Whoever runs the program of a [Game]. It draws on [page] when there is one, or else on the surface it gets. */
interface GameOwner {
    val page: WebView? get() = null
    fun surface(surface: Surface?) {}
    /** When another process draws, and hears the fingers too: Godot. */
    val remote: Boolean get() = false
    fun show(view: android.view.SurfaceView) {}
    /** 0-2: a finger goes down, moves, goes up. 3-4: a key does. 5: a letter is typed. 6: close the window. */
    fun event(type: Int, id: Int, x: Float = 0f, y: Float = 0f)
    fun stop()
}

/** The window of a running program: raylib, or Godot. */
class Game(val width: Int, val height: Int, val title: String, val owner: GameOwner, val checking: Boolean,
    /** Nothing to look at: it only needs a corner of the screen to run. */
    val quiet: Boolean = false) {
    /** The keys the program has asked about, by raylib's numbers: they get buttons. */
    val keys = mutableStateListOf<Int>()
    var typing by mutableStateOf(false)

    companion object {
        /** Only one program runs at a time, so there's only one screen. */
        var now by mutableStateOf<Game?>(null)
            private set
        private val main = Handler(Looper.getMainLooper())

        /** Takes in what a program says about its window; gives the game it's about. */
        fun hear(line: String, game: Game?, owner: GameOwner, checking: Boolean): Game? {
            val f = line.split(' ', limit = 4)
            when (f[0]) {
                "open" -> {
                    val w = f[1].toInt().takeIf { it > 0 } ?: 800
                    val h = f[2].toInt().takeIf { it > 0 } ?: 450
                    return Game(w, h, f.getOrElse(3) { "" }, owner, checking).also { main.post { now = it } }
                }
                "key" -> main.post { game?.keys?.let { if (f[1].toInt() !in it) it += f[1].toInt() } }
                "typing" -> main.post { game?.typing = true }
                "close" -> main.post { if (now === game) now = null }
            }
            return game
        }

        fun open(game: Game) { main.post { now = game } }

        fun over(game: Game) { main.post { if (now === game) now = null } }
    }
}

/** The game screen's half inside the process of the program: cpp/raylib/codr_native.c. */
object GameLink {
    private var listener: (String) -> Unit = {}

    /** [folder]: where the program finds files to load. */
    fun start(play: String, folder: File, heard: (String) -> Unit) {
        System.loadLibrary("raylib")
        listener = heard
        listen()
        play(play, folder.path)
    }

    @JvmStatic external fun surface(surface: Surface?)
    @JvmStatic external fun event(type: Int, id: Int, x: Float, y: Float)
    @JvmStatic private external fun play(script: String, folder: String)
    @JvmStatic private external fun listen()

    /** Called from C, on the thread that draws. */
    @JvmStatic
    fun told(line: ByteArray) = listener(String(line))
}

/** Python programs that have a game screen. All others run inside the app: [PythonRunner]. */
class PythonService : ProgramService() {
    private val runner by lazy {
        if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
        Python.getInstance().getModule("codr_runner")
    }

    override fun prepare() {
        runner
    }

    override fun start(code: String, input: String, steps: Boolean) {
        started()
        done(runner.callAttr("run", code, PythonRunner.Sink(::say), input, null).toBoolean())
    }
}

/** The pictures and sounds that games can load by name: assets/game. */
object GameFiles {
    /** Puts them in the folder programs start in; gives that folder. */
    fun unpack(context: android.content.Context): File {
        val dir = File(context.cacheDir, "game")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
        val mark = File(dir, ".version")
        if (!mark.exists() || mark.readText() != version) {
            dir.deleteRecursively()
            dir.mkdirs()
            for (n in context.assets.open("game/files.txt").bufferedReader().readLines().filter { it.isNotBlank() })
                context.assets.open("game/$n").use { from -> File(dir, n).outputStream().use { from.copyTo(it) } }
            mark.writeText(version)
        }
        return dir
    }
}
