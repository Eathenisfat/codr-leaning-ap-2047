package com.codr.app.run

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

enum class OutKind { OUT, WARN, ERROR, INFO }

/** One moment of a program: about to do [line] (0 when it's finished), inside [where], with these variables. */
class Step(val line: Int, val where: String, val vars: List<Pair<String, String>>) {
    companion object {
        fun parse(row: String): Step {
            val f = row.split('\t')
            return Step(f[0].toIntOrNull() ?: 0, f.getOrElse(1) { "" }, f.drop(2).chunked(2).filter { it.size == 2 }.map { it[0] to it[1] })
        }
    }
}

/** A runner that can also tell about every line it does. */
interface StepRunner : CodeRunner {
    suspend fun steps(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: (Step) -> Unit): Boolean
}

/** Something that can run learner code and stream back what it prints. */
interface CodeRunner {
    /** Prepares the language (first run can take a few seconds). Safe to call repeatedly. */
    suspend fun warmUp() {}

    /**
     * Runs [code] and returns true if it finished without an error.
     * [onOutput] may be called from a background thread.
     */
    suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean

    /** The same for a game that's checked: [play] is what gets pressed and looked for, see cpp/raylib/platforms/rcore_codr.c. */
    suspend fun check(code: String, input: String, play: String, onOutput: (OutKind, String) -> Unit): Boolean = run(code, input, onOutput)

    /** Asks a running script to stop. */
    fun stop()
}

// ---------------------------------------------------------------------------------------------
// Luau
// ---------------------------------------------------------------------------------------------

object LuauNative {
    /** False only in unit tests on a computer, where there is no native library. */
    val available: Boolean = try {
        System.loadLibrary("codrluau")
        true
    } catch (e: UnsatisfiedLinkError) {
        false
    }

    @JvmStatic external fun newCancelToken(): Long
    @JvmStatic external fun cancel(token: Long)
    @JvmStatic external fun freeCancelToken(token: Long)
    @JvmStatic external fun run(shim: String, code: String, mode: Int, budget: Double, token: Long, host: LuauHost, project: String): Boolean

    const val MODE_TEXT = 0
    const val MODE_3D = 1
    const val MODE_PLAY = 2
    /** Added to MODE_TEXT: the host's onGui gets step for every line. */
    const val STEPS = 16

    @Volatile private var shimSource: String? = null

    fun shim(context: Context): String =
        shimSource ?: listOf("api", "shim", "world", "stage", "screen", "players")
            .joinToString("") { name -> context.assets.open("luau/$name.luau").bufferedReader().use { it.readText() } }
            .also { shimSource = it }
}

/** Receives calls from the native Luau runner. Method names must match jni_bridge.cpp. */
open class LuauHost(private val sink: (OutKind, String) -> Unit) {
    fun onOutput(kind: Int, text: String) = sink(OutKind.entries[kind], text + "\n")
    open fun onPartUpdate(id: Int, fields: DoubleArray) {}
    open fun onPartRemove(id: Int) {}
    open fun partTransform(id: Int): DoubleArray? = null
    open fun pollTouches(): IntArray = IntArray(0)
    open fun worldCommand(cmd: String, args: DoubleArray): DoubleArray? = null
    /** Taps and button presses from the app, e.g. "click 12" or "gui 4". */
    open fun pollEvents(): Array<String> = emptyArray()
    /** Something to show: "gui", "leaderstats" or "prompts" with tab-separated data. */
    open fun onGui(cmd: String, data: String) {}
    /** DataStoreService: op is get/set/remove; returns stored JSON or "". */
    open fun store(op: String, name: String, key: String, value: String): String = ""
}

class LuauRunner(private val context: Context) : StepRunner {
    @Volatile private var token = 0L

    override suspend fun warmUp() = withContext(Dispatchers.IO) {
        LuauNative.shim(context)
        Unit
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean =
        runWithHost(code, LuauHost(onOutput), LuauNative.MODE_TEXT)

    override suspend fun steps(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: (Step) -> Unit): Boolean =
        runWithHost(code, object : LuauHost(onOutput) {
            override fun onGui(cmd: String, data: String) {
                if (cmd == "step") onStep(Step.parse(data))
            }
        }, LuauNative.STEPS)

    suspend fun runWithHost(code: String, host: LuauHost, mode: Int, project: String = ""): Boolean = withContext(Dispatchers.Default) {
        val shim = LuauNative.shim(context)
        val t = LuauNative.newCancelToken()
        token = t
        try {
            LuauNative.run(shim, code, mode, if (mode and 15 == LuauNative.MODE_TEXT) 5.0 else 8.0, t, host, project)
        } finally {
            token = 0L
            LuauNative.freeCancelToken(t)
        }
    }

    override fun stop() {
        val t = token
        if (t != 0L) LuauNative.cancel(t)
    }
}

// ---------------------------------------------------------------------------------------------
// Python (Chaquopy)
// ---------------------------------------------------------------------------------------------

class PythonRunner(private val context: Context) : StepRunner {
    /** Programs with a game screen run in another process: a mistake in how raylib is used can end it. */
    private val games by lazy { ProcessRunner(context.applicationContext, PythonService::class.java, "Python") }
    @Volatile private var playing = false

    override suspend fun check(code: String, input: String, play: String, onOutput: (OutKind, String) -> Unit): Boolean {
        playing = true
        try { return games.check(code, input, play, onOutput) } finally { playing = false }
    }

    private var module: PyObject? = null

    /** Called from Python. Must stay public with this exact signature. */
    class Sink(private val f: (OutKind, String) -> Unit, private val step: (Step) -> Unit = {}) {
        fun onStep(row: String) = step(Step.parse(row))
        fun onOutput(kind: Int, text: String) = f(OutKind.entries[kind], text)
    }

    override suspend fun warmUp() = withContext(Dispatchers.IO) {
        module()
        Unit
    }

    @Synchronized
    private fun module(): PyObject {
        module?.let { return it }
        if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
        return Python.getInstance().getModule("codr_runner").also { module = it }
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean =
        if (isGame(code)) check(code, input, "", onOutput) else withContext(Dispatchers.Default) {
            module().callAttr("run", code, Sink(onOutput), input, 10.0).toBoolean()
        }

    override suspend fun steps(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: (Step) -> Unit): Boolean =
        withContext(Dispatchers.Default) {
            module().callAttr("run", code, Sink(onOutput, onStep), input, 10.0, true).toBoolean()
        }

    override fun stop() {
        if (playing) return games.stop()
        module?.callAttr("cancel")
    }
}

// ---------------------------------------------------------------------------------------------
// JavaScript: runs in a Web Worker inside an invisible WebView, so it uses the phone's
// up-to-date JavaScript engine. A worker can be killed, which handles infinite loops.
// ---------------------------------------------------------------------------------------------

class JsRunner(private val context: Context) : StepRunner, GameOwner {
    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var ready: CompletableDeferred<Unit>? = null
    @Volatile private var current: Job? = null

    override val page: WebView? get() = webView
    override fun event(type: Int, id: Int, x: Float, y: Float) { webView?.evaluateJavascript("GamePage.event($type,$id,$x,$y)", null) }

    private class Job(val sink: (OutKind, String) -> Unit, val step: ((Step) -> Unit)?, val play: String) {
        val done = CompletableDeferred<Boolean>()
        @Volatile var game: Game? = null
        var failed = false
    }

    inner class Bridge {
        @JavascriptInterface
        fun ready() {
            ready?.complete(Unit)
        }

        @JavascriptInterface
        fun out(kind: Int, text: String) {
            val job = current ?: return
            if (kind == OutKind.ERROR.ordinal) job.failed = true
            job.sink(OutKind.entries[kind], text + "\n")
        }

        @JavascriptInterface
        fun step(row: String) {
            current?.step?.invoke(Step.parse(row))
        }

        @JavascriptInterface
        fun game(line: String) {
            val job = current ?: return
            job.game = Game.hear(line, job.game, this@JsRunner, job.play.isNotEmpty())
        }

        @JavascriptInterface
        fun done() {
            val job = current ?: return
            job.done.complete(!job.failed)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override suspend fun warmUp() {
        val r = withContext(Dispatchers.Main) {
            ready ?: CompletableDeferred<Unit>().also { deferred ->
                ready = deferred
                val wv = WebView(context.applicationContext)
                wv.settings.javaScriptEnabled = true
                wv.settings.mediaPlaybackRequiresUserGesture = false
                wv.addJavascriptInterface(Bridge(), "CodrHost")
                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = fromAssets(context, request)

                    // Android can end the page to get memory back. Without this the whole app would go with it.
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        view.destroy()
                        webView = null
                        val starting = ready
                        ready = null
                        starting?.completeExceptionally(IllegalStateException("closed"))
                        current?.let {
                            it.sink(OutKind.ERROR, "Android closed the JavaScript engine, probably because memory ran out. Press Run to start it again.\n")
                            it.done.complete(false)
                        }
                        return true
                    }
                }
                fun asset(name: String) = context.assets.open("js/$name").bufferedReader().use { it.readText() }
                val html = asset("host.html").replace("//ACORN", asset("acorn.js")).replace("//STEPS", asset("steps.js")).replace("//GAMEPAGE", asset("gamepage.js"))
                wv.loadDataWithBaseURL("https://codr.invalid/", html, "text/html", "utf-8", null)
                webView = wv
            }
        }
        r.await()
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean = start(code, onOutput, null)

    override suspend fun check(code: String, input: String, play: String, onOutput: (OutKind, String) -> Unit): Boolean = start(code, onOutput, null, play)

    override suspend fun steps(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: (Step) -> Unit): Boolean = start(code, onOutput, onStep)

    private suspend fun start(code: String, onOutput: (OutKind, String) -> Unit, onStep: ((Step) -> Unit)?, play: String = ""): Boolean {
        val job = Job(onOutput, onStep, play)
        try {
            warmUp()
        } catch (e: IllegalStateException) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            onOutput(OutKind.ERROR, "Android closed the JavaScript engine, probably because memory ran out. Try again.\n")
            return false
        }
        current = job
        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript("runCode(${JSONObject.quote(code)}, ${if (play.isEmpty()) 10_000 else 20_000}, ${onStep != null}, ${JSONObject.quote(play)})", null)
        }
        // the page enforces the 10 s limit itself; this is a safety net
        val ok = try {
            withTimeoutOrNull(if (play.isEmpty()) 15_000 else 25_000) { job.done.await() } ?: if (job.game != null && play.isEmpty()) job.done.await() else null
        } finally {
            job.game?.let { Game.over(it); if (!job.done.isCompleted) stop() }
        }
        current = null
        return ok ?: false
    }

    override fun stop() {
        main.post { webView?.evaluateJavascript("stopCode()", null) }
    }
}

// ---------------------------------------------------------------------------------------------
// Compilers that are WebAssembly programs. assets/<folder>/host.html looks after them in an invisible
// WebView; files whose name ends in .bin are gzipped and are asked for without it.
// ---------------------------------------------------------------------------------------------

/** Files for the pages above. */
private fun fromAssets(context: Context, request: WebResourceRequest): WebResourceResponse {
    val path = request.url.path.orEmpty().trimStart('/')
    val type = when (path.substringAfterLast('.')) {
        "html" -> "text/html"
        "js", "mjs" -> "text/javascript"
        "json" -> "application/json"
        "wasm" -> "application/wasm"
        else -> "application/octet-stream"
    }
    val file = runCatching { context.assets.open(path) }
        .recoverCatching { GZIPInputStream(context.assets.open("$path.bin"), 1 shl 16) }
        .getOrNull() ?: return WebResourceResponse(type, null, 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    return WebResourceResponse(type, if (type.startsWith("text")) "utf-8" else null, file)
}

class CompilerRunner(private val context: Context, private val folder: String, private val name: String) : StepRunner, GameOwner {
    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    /** Completes with null once the compiler can be used, or with what went wrong. */
    @Volatile private var ready: CompletableDeferred<String?>? = null
    @Volatile private var current: Job? = null

    override val page: WebView? get() = webView
    override fun event(type: Int, id: Int, x: Float, y: Float) { webView?.evaluateJavascript("GamePage.event($type,$id,$x,$y)", null) }

    private class Job(val sink: (OutKind, String) -> Unit, val step: ((Step) -> Unit)?, val play: String) {
        val done = CompletableDeferred<Boolean>()
        @Volatile var game: Game? = null
    }

    inner class Bridge {
        @JavascriptInterface
        fun ready() {
            ready?.complete(null)
        }

        @JavascriptInterface
        fun broken(why: String) {
            ready?.complete(why)
        }

        @JavascriptInterface
        fun out(kind: Int, text: String) {
            current?.sink?.invoke(OutKind.entries[kind], text)
        }

        @JavascriptInterface
        fun step(row: String) {
            current?.step?.invoke(Step.parse(row))
        }

        @JavascriptInterface
        fun game(line: String) {
            val job = current ?: return
            job.game = Game.hear(line, job.game, this@CompilerRunner, job.play.isNotEmpty())
        }

        @JavascriptInterface
        fun done(ok: Boolean) {
            current?.done?.complete(ok)
        }
    }

    private inner class Page : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = fromAssets(context, request)

        // Android can end the page to get memory back. Without this the whole app would go with it.
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            view.destroy()
            webView = null
            val starting = ready
            ready = null
            starting?.complete("The $name compiler was closed by Android, probably because memory ran out. Try again.")
            current?.let {
                it.sink(OutKind.ERROR, "The $name compiler was closed by Android, probably because memory ran out. Press Run to start it again.\n")
                it.done.complete(false)
            }
            return true
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun start(): String? {
        val r = withContext(Dispatchers.Main) {
            ready ?: CompletableDeferred<String?>().also { deferred ->
                ready = deferred
                val wv = WebView(context.applicationContext)
                wv.settings.javaScriptEnabled = true
                wv.settings.mediaPlaybackRequiresUserGesture = false
                wv.addJavascriptInterface(Bridge(), "CodrHost")
                wv.webViewClient = Page()
                wv.loadUrl("https://codr.invalid/$folder/host.html")
                webView = wv
            }
        }
        val problem = withTimeoutOrNull(Patience.of(120_000)) { r.await() ?: "" } ?: "The $name compiler didn't start in two minutes."
        if (problem.isEmpty()) return null
        withContext(Dispatchers.Main) {
            // so that the next Run tries again
            if (ready === r) { webView?.destroy(); webView = null; ready = null }
        }
        return problem
    }

    override suspend fun warmUp() {
        start()
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean = start(code, input, onOutput, null)

    override suspend fun check(code: String, input: String, play: String, onOutput: (OutKind, String) -> Unit): Boolean = start(code, input, onOutput, null, play)

    override suspend fun steps(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: (Step) -> Unit): Boolean = start(code, input, onOutput, onStep)

    private suspend fun start(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: ((Step) -> Unit)?, play: String = ""): Boolean {
        val job = Job(onOutput, onStep, play)
        current = job
        try {
            if (ready?.isCompleted != true) onOutput(OutKind.INFO, "Starting the $name compiler. The first time takes a little while.\n")
            start()?.let {
                onOutput(OutKind.ERROR, it + "\n")
                return false
            }
            if (job.done.isCompleted) return false
            withContext(Dispatchers.Main) {
                webView?.evaluateJavascript("runCode(${JSONObject.quote(code)}, ${JSONObject.quote(input)}, ${Patience.of(if (play.isEmpty()) 10_000 else 20_000)}, ${Patience.of(60_000)}, ${onStep != null}, ${JSONObject.quote(play)})", null)
                    ?: job.done.complete(false)
            }
            // the page has limits of its own; this is a safety net
            return withTimeoutOrNull(Patience.of(90_000)) { job.done.await() } ?: (job.game != null && play.isEmpty() && job.done.await())
        } finally {
            job.game?.let { Game.over(it); if (!job.done.isCompleted) stop() }
            if (current === job) current = null
        }
    }

    override fun stop() {
        if (ready?.isCompleted != true) current?.done?.complete(false)
        main.post { webView?.evaluateJavascript("stopCode()", null) }
    }
}

/** How long things may take. Tests on a slow emulator stretch it. */
object Patience {
    @Volatile var times = 1
    fun of(ms: Long) = ms * times
}

/** One runner per language, created on first use. */
class Runners(private val context: Context) {
    private val map = HashMap<String, CodeRunner>()

    @Synchronized
    fun forLanguage(language: String): CodeRunner? = map.getOrPut(language) {
        when (language) {
            "luau" -> LuauRunner(context)
            "python" -> PythonRunner(context)
            "javascript" -> JsRunner(context)
            "cpp" -> CompilerRunner(context, "cpp", "C++")
            "java" -> ProcessRunner(context.applicationContext, com.codr.app.javarun.JavaService::class.java, "Java")
            "csharp" -> ProcessRunner(context.applicationContext, com.codr.app.csharp.CSharpService::class.java, "C#")
            "gdscript" -> GodotRunner(context.applicationContext)
            else -> return null
        }
    }

    val luau: LuauRunner get() = forLanguage("luau") as LuauRunner
}
