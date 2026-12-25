package com.codr.app.run

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.SystemClock
import android.view.SurfaceControlViewHost
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.godotengine.godot.service.GodotService
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

/** Godot in a process of its own, so that it can be ended at any moment and starts fresh every time. */
class CodrGodotService : GodotService()

/**
 * Runs GDScript in the real Godot. The engine draws into [GameView] from its own process. What it runs is assets/project.godot,
 * whose boot.gd (tools/godot/project) loads the learner's files from job.json and writes what happens to out.txt.
 */
class GodotRunner(private val context: Context) : CodeRunner, GameOwner {
    private val folder = File(context.filesDir, "godot").apply { mkdirs() }
    private val main = Handler(Looper.getMainLooper())
    private var link: Link? = null
    /** Whether the screen turns sideways for this one. */
    private var turns = false
    private var done: CompletableDeferred<Boolean>? = null
    override val remote get() = true

    private inner class Link(val view: SurfaceView) : ServiceConnection {
        var engine: Messenger? = null
        val inbox = Messenger(Handler(Looper.getMainLooper()) { m -> if (link === this && Build.VERSION.SDK_INT >= 30) hear(m); true })

        fun ask(what: Int, fill: Bundle.() -> Unit = {}) {
            runCatching { engine?.send(Message.obtain(null, what).also { it.data = Bundle().apply(fill); it.replyTo = inbox }) }
        }

        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            engine = Messenger(binder ?: return)
            ask(GodotService.MSG_INIT_ENGINE) { putStringArray(GodotService.KEY_COMMAND_LINE_PARAMETERS, arrayOf("--", folder.path)) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            engine = null
            // before the program has started, this was the last one going away: Android starts the service again by itself.
            // Afterwards the engine has crashed, or it has quit and out.txt says so
            if (File(folder, "out.txt").exists()) main.postDelayed({ if (link === this) done?.complete(false) }, 500)
        }

        @RequiresApi(30)
        private fun hear(m: Message) {
            if (m.what != GodotService.MSG_ENGINE_STATUS_UPDATE) return
            when (m.data.getString(GodotService.KEY_ENGINE_STATUS)) {
                GodotService.EngineStatus.INITIALIZED.name -> ask(GodotService.MSG_WRAP_ENGINE_WITH_SCVH) {
                    putBinder(GodotService.KEY_HOST_TOKEN, view.hostToken)
                    putInt(GodotService.KEY_DISPLAY_ID, view.display?.displayId ?: 0)
                    putInt(GodotService.KEY_WIDTH, view.width)
                    putInt(GodotService.KEY_HEIGHT, view.height)
                }
                GodotService.EngineStatus.SCVH_CREATED.name -> {
                    m.data.classLoader = SurfaceControlViewHost.SurfacePackage::class.java.classLoader
                    @Suppress("DEPRECATION")
                    m.data.getParcelable<SurfaceControlViewHost.SurfacePackage>(GodotService.KEY_SURFACE_PACKAGE)?.let(view::setChildSurfacePackage)
                    ask(GodotService.MSG_START_ENGINE)
                }
            }
        }
    }

    private var waiting: Runnable? = null
    private var since = 0L

    /**
     * The screen is there, or has another size. The engine keeps the size it starts with, so it starts once the phone has
     * turned sideways and nothing moves any more.
     */
    override fun show(view: SurfaceView) {
        if (link != null || done == null) return
        waiting?.let(main::removeCallbacks) ?: run { since = SystemClock.uptimeMillis() }
        val r = Runnable {
            val upright = view.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            if (link != null || done == null) waiting = null
            else if (turns && upright && SystemClock.uptimeMillis() - since < 2_000) show(view)
            else { waiting = null; bind(view) }
        }
        waiting = r
        main.postDelayed(r, 250)
    }

    private fun bind(view: SurfaceView) {
        val l = Link(view)
        link = l
        context.bindService(Intent(context, CodrGodotService::class.java), l, Context.BIND_AUTO_CREATE)
    }

    override fun event(type: Int, id: Int, x: Float, y: Float) {}

    override fun stop() { done?.complete(false) }

    private fun end() {
        val l = link ?: return
        link = null
        runCatching { context.unbindService(l) }
        // asking the engine to leave takes seconds, and the next program mustn't get this one
        val all = context.getSystemService(ActivityManager::class.java).runningAppProcesses.orEmpty()
        for (p in all) if (p.processName == context.packageName + ":godot") Process.killProcess(p.pid)
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit) = start(code, null, onOutput)

    override suspend fun check(code: String, input: String, play: String, onOutput: (OutKind, String) -> Unit) = start(code, play, onOutput)

    private suspend fun start(code: String, check: String?, say: (OutKind, String) -> Unit): Boolean = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT < 30) {
            say(OutKind.ERROR, "Godot inside Codr needs Android 11 or newer.\n")
            return@withContext false
        }
        val window = drawsGodot(code)
        val out = File(folder, "out.txt")
        out.delete()
        File(folder, "job.json").writeText(JSONObject().put("code", code).put("check", check ?: "").put("window", window).put("seconds", if (WAITS.containsMatchIn(code)) 8 else 0.1).toString())
        turns = window && check == null
        val over = CompletableDeferred<Boolean>()
        done = over
        val game = Game(1152, 648, "Godot", this@GodotRunner, checking = check != null, quiet = !window)
        Game.open(game)
        var from = 0L
        var fine = true
        var ended = false
        var size = 0
        fun read() {
            if (ended || !out.exists()) return
            val fresh = RandomAccessFile(out, "r").use { f -> f.seek(from); ByteArray((f.length() - from).toInt()).also(f::readFully) }
            // only whole lines
            val upTo = fresh.lastIndexOf('\n'.code.toByte()) + 1
            from += upTo
            size += upTo
            for (line in String(fresh, 0, upTo).split('\n').dropLast(1)) {
                val text = line.substringAfter(' ', "")
                when (line.substringBefore(' ')) {
                    "o" -> say(OutKind.OUT, text + "\n")
                    "w" -> say(OutKind.WARN, text + "\n")
                    "e" -> { fine = false; say(OutKind.ERROR, text + "\n") }
                    "ok" -> say(OutKind.OUT, "\u0001ok\n")
                    "no" -> say(OutKind.OUT, "\u0001$text\n")
                    "end" -> { ended = true; over.complete(true) }
                }
            }
            if (size > 200_000 && !over.isCompleted) {
                say(OutKind.ERROR, "\nStopped: that's a lot of output. Is there a loop that never ends?\n")
                over.complete(false)
            }
        }
        try {
            val limit = if (window && check == null) Long.MAX_VALUE else Patience.of(if (check != null) 40_000 else 20_000)
            // the clock only runs once the engine has started
            withTimeoutOrNull(Patience.of(45_000)) { while (!out.exists() && !over.isCompleted) delay(60) }
            val started = out.exists() || over.isCompleted
            val ok = withTimeoutOrNull(if (started) limit else 1) {
                while (!over.isCompleted) { read(); if (!over.isCompleted) delay(60) }
                over.await()
            }
            read()
            if (!started) say(OutKind.ERROR, "\nGodot didn't start.\n")
            else if (ok == null) say(OutKind.ERROR, "\nTime limit reached. Is there a loop that never ends?\n")
            else if (!ok && !ended && link != null && !window) say(OutKind.INFO, "Stopped\n")
            fine && (ok == true || window && check == null)
        } finally {
            done = null
            waiting?.let(main::removeCallbacks)
            waiting = null
            Game.over(game)
            end()
        }
    }

    companion object {
        private val WAITS = Regex("""\bawait\b|\b_process\b|\b_physics_process\b|\btimeout\b""")
        private val VISIBLE = Regex("""\b_draw\b|\w*(Sprite|Label|Button|Rect\b|Mesh|Particles|Slider|Panel|Audio|Container|Edit\b|Bar\b|Light\dD|TileMap|Line2D|Polygon2D)\w*""")

        /** Whether there's something to look at (or listen to), or only text. */
        fun drawsGodot(code: String) = VISIBLE.containsMatchIn(code.lines().joinToString("\n") { it.substringBefore("# ") })
    }
}
