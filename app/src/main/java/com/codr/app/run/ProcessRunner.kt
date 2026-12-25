package com.codr.app.run

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Runs programs in a [ProgramService]: a process of their own, which is ended when a program has to be. */
class ProcessRunner(private val context: Context, private val service: Class<out ProgramService>, private val name: String) : StepRunner {
    private class Job(val sink: (OutKind, String) -> Unit, val step: ((Step) -> Unit)?) {
        val started = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Boolean>()
        var printed = 0
        /** What to say when the program is stopped. */
        fun end(kind: OutKind, why: String) {
            if (done.isCompleted) return
            sink(kind, why)
            done.complete(false)
        }
    }

    private inner class Link : ServiceConnection {
        val ready = CompletableDeferred<Unit>()
        var program: Messenger? = null
        var pid = 0
        val inbox = Messenger(Handler(Looper.getMainLooper()) { hear(this, it); true })

        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) return
            program = Messenger(binder)
            ask(ProgramService.READY)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            if (link !== this) return
            drop()
            current?.end(OutKind.ERROR, "The program ended suddenly. It may have run out of memory, or a function keeps calling itself.\n")
        }

        fun ask(what: Int, data: Bundle? = null) = runCatching {
            program!!.send(Message.obtain(null, what).also { it.replyTo = inbox; if (data != null) it.data = data })
        }.isSuccess
    }

    // these are only touched on the main thread
    private var link: Link? = null
    private var current: Job? = null

    private fun hear(from: Link, m: Message) {
        if (from !== link) return
        if (m.what == ProgramService.READY) { from.pid = m.arg1; from.ready.complete(Unit); return }
        val job = current ?: return
        when (m.what) {
            ProgramService.STARTED -> job.started.complete(Unit)
            ProgramService.DONE -> {
                job.done.complete(m.arg1 == 1)
                if (m.arg2 == 1) drop()
            }
            ProgramService.STEP -> job.step?.invoke(Step.parse(m.data.getString("text").orEmpty()))
            ProgramService.SAY -> {
                val text = m.data.getString("text").orEmpty()
                job.printed += text.length
                job.sink(OutKind.entries[m.arg1], text)
                if (job.printed > 200_000) {
                    job.end(OutKind.ERROR, "\nStopped: that's a lot of output. Is there a loop that never ends?\n")
                    drop()
                }
            }
        }
    }

    /** Ends the process, whatever it's doing. */
    private fun drop() {
        val l = link ?: return
        link = null
        runCatching { context.unbindService(l) }
        if (l.pid != 0) Process.killProcess(l.pid)
    }

    private suspend fun connect(): Link? = withContext(Dispatchers.Main) {
        val l = link ?: Link().also {
            link = it
            context.bindService(Intent(context, service), it, Context.BIND_AUTO_CREATE)
        }
        if (withTimeoutOrNull(Patience.of(120_000)) { l.ready.await() } == null) { drop(); null } else l
    }

    override suspend fun warmUp() {
        connect()
    }

    override suspend fun run(code: String, input: String, onOutput: (OutKind, String) -> Unit): Boolean = start(code, input, onOutput, null)

    override suspend fun steps(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: (Step) -> Unit): Boolean = start(code, input, onOutput, onStep)

    private suspend fun start(code: String, input: String, onOutput: (OutKind, String) -> Unit, onStep: ((Step) -> Unit)?): Boolean = withContext(Dispatchers.Main) {
        val job = Job(onOutput, onStep)
        current = job
        try {
            if (link?.ready?.isCompleted != true) onOutput(OutKind.INFO, "Starting the $name compiler. The first time takes a little while.\n")
            val l = connect()
            if (l == null) job.end(OutKind.ERROR, "The $name compiler didn't start.\n")
            else if (!job.done.isCompleted) l.ask(ProgramService.RUN, Bundle().apply { putString("code", code); putString("input", input); putBoolean("steps", onStep != null) })
            withTimeoutOrNull(Patience.of(60_000)) {
                kotlinx.coroutines.selects.select { job.started.onAwait {}; job.done.onAwait {} }
            }
            val ok = withTimeoutOrNull(Patience.of(10_000)) { job.done.await() }
            if (ok == null) {
                onOutput(OutKind.ERROR, "\nTime limit reached (10s). Is there a loop that never ends?\n")
                drop()
            }
            ok ?: false
        } finally {
            if (current === job) current = null
            // cancelled, for example by leaving the lesson
            if (link?.ready?.isCompleted == true && !job.done.isCompleted) drop()
        }
    }

    override fun stop() {
        Handler(Looper.getMainLooper()).post {
            val job = current ?: return@post
            if (job.started.isCompleted) drop()
            job.end(OutKind.INFO, "Stopped\n")
        }
    }
}
