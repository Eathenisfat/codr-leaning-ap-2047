package com.codr.app.run

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException

/**
 * Compiles and runs programs in a process of its own (android:process in the manifest). A program can't always be made
 * to stop from inside, so [ProcessRunner] ends this process instead; the app doesn't notice.
 */
abstract class ProgramService : Service() {
    companion object {
        const val RUN = 1
        const val READY = 2
        const val SAY = 3
        const val STARTED = 4
        const val DONE = 5
        const val STEP = 6
    }

    private val thread = HandlerThread("programs").apply { start() }
    @Volatile private var to: Messenger? = null

    /** Gets the compiler going. Compiling something small makes the learner's first program start sooner. */
    protected abstract fun prepare()

    /** Compiles and runs; returns after calling [done]. With [steps], [step] gets every line it does. */
    protected abstract fun start(code: String, input: String, steps: Boolean)

    override fun onBind(intent: Intent): IBinder = Messenger(Handler(thread.looper) { handle(it); true }).binder

    protected fun say(kind: OutKind, text: String) {
        // a message can't be bigger than about a megabyte
        for (part in text.chunked(100_000)) send(SAY, kind.ordinal, 0, part)
    }

    protected fun step(row: String) = send(STEP, text = row)

    /** It compiled, so the time limit starts. */
    protected fun started() = send(STARTED)

    /** [leaving]: the program is about to end this process itself. */
    protected fun done(ok: Boolean, leaving: Boolean = false) = send(DONE, if (ok) 1 else 0, if (leaving) 1 else 0)

    private fun send(what: Int, a: Int = 0, b: Int = 0, text: String? = null) {
        try {
            to?.send(Message.obtain(null, what, a, b).apply { if (text != null) data = Bundle().apply { putString("text", text) } })
        } catch (e: RemoteException) {
            Process.killProcess(Process.myPid()) // the app is gone
        }
    }

    private fun handle(m: Message) {
        to = m.replyTo ?: return
        if (m.what == READY) {
            runCatching { prepare() }.onFailure { android.util.Log.e("codr", "prepare", it) }
            send(READY, Process.myPid())
            return
        }
        try {
            start(m.data.getString("code").orEmpty(), m.data.getString("input").orEmpty(), m.data.getBoolean("steps"))
        } catch (e: Throwable) {
            android.util.Log.e("codr", "compiler", e)
            say(OutKind.ERROR, "The compiler stopped: $e\n")
            done(false)
        }
    }
}
