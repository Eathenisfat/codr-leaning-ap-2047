package com.codr.app.run

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

enum class OutKind { OUT, WARN, ERROR, INFO }

/** Something that can run learner code and stream back what it prints. */
interface CodeRunner {
    /** Prepares the language (first run can take a few seconds). Safe to call repeatedly. */
    suspend fun warmUp() {}

    /**
     * Runs [code] and returns true if it finished without an error.
     * [onOutput] may be called from a background thread.
     */
    suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean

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

class LuauRunner(private val context: Context) : CodeRunner {
    @Volatile private var token = 0L

    override suspend fun warmUp() = withContext(Dispatchers.IO) {
        LuauNative.shim(context)
        Unit
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean =
        runWithHost(code, LuauHost(onOutput), LuauNative.MODE_TEXT)

    suspend fun runWithHost(code: String, host: LuauHost, mode: Int, project: String = ""): Boolean = withContext(Dispatchers.Default) {
        val shim = LuauNative.shim(context)
        val t = LuauNative.newCancelToken()
        token = t
        try {
            LuauNative.run(shim, code, mode, if (mode == LuauNative.MODE_TEXT) 5.0 else 8.0, t, host, project)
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

class PythonRunner(private val context: Context) : CodeRunner {
    private var module: PyObject? = null

    /** Called from Python. Must stay public with this exact signature. */
    class Sink(private val f: (OutKind, String) -> Unit) {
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
        withContext(Dispatchers.Default) {
            module().callAttr("run", code, Sink(onOutput), input, 10.0).toBoolean()
        }

    override fun stop() {
        module?.callAttr("cancel")
    }
}

// ---------------------------------------------------------------------------------------------
// JavaScript: runs in a Web Worker inside an invisible WebView, so it uses the phone's
// up-to-date JavaScript engine. A worker can be killed, which handles infinite loops.
// ---------------------------------------------------------------------------------------------

class JsRunner(private val context: Context) : CodeRunner {
    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var ready: CompletableDeferred<Unit>? = null
    @Volatile private var current: Job? = null

    private class Job(val sink: (OutKind, String) -> Unit) {
        val done = CompletableDeferred<Boolean>()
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
                wv.addJavascriptInterface(Bridge(), "CodrHost")
                val html = context.assets.open("js/host.html").bufferedReader().use { it.readText() }
                wv.loadDataWithBaseURL("https://codr.invalid/", html, "text/html", "utf-8", null)
                webView = wv
            }
        }
        r.await()
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean {
        warmUp()
        val job = Job(onOutput)
        current = job
        withContext(Dispatchers.Main) {
            webView!!.evaluateJavascript("runCode(${JSONObject.quote(code)}, 10000)", null)
        }
        // the page enforces the 10 s limit itself; this is a safety net
        val ok = withTimeoutOrNull(15_000) { job.done.await() }
        current = null
        return ok ?: false
    }

    override fun stop() {
        main.post { webView?.evaluateJavascript("stopCode()", null) }
    }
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
            else -> return null
        }
    }

    val luau: LuauRunner get() = forLanguage("luau") as LuauRunner
}
