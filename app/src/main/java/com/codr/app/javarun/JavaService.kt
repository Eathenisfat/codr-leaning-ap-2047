package com.codr.app.javarun

import android.os.Build
import com.codr.app.run.OutKind
import com.codr.app.run.ProgramService
import dalvik.system.InMemoryDexClassLoader

class JavaService : ProgramService() {
    private val build by lazy { JavaBuild(assets.open("java/library.bin")) }

    override fun prepare() {
        build.dex(build.compile("class Main { public static void main(String[] a) { System.out.println(1 + \"a\"); } }").classes, Build.VERSION.SDK_INT)
    }

    override fun start(code: String, input: String, steps: Boolean) {
        val made = (if (steps) build.compileWithSteps(code) else build.compile(code))
        if (made.warnings.isNotEmpty()) say(OutKind.WARN, made.warnings)
        if (made.classes == null) { say(OutKind.ERROR, made.errors); return done(false) }
        val main = made.main
        if (main == null) {
            say(OutKind.ERROR, "error: there's no main method. Every program starts at public static void main(String[] args).\n")
            return done(false)
        }
        val dex = build.dex(made.classes, Build.VERSION.SDK_INT)
        val parent = JavaService::class.java.classLoader
        val loader = if (Build.VERSION.SDK_INT >= 27) InMemoryDexClassLoader(dex.toTypedArray(), parent) else InMemoryDexClassLoader(dex[0], parent)
        started()
        JavaLaunch.run(loader, main, input, steps, object : JavaLaunch.Screen {
            override fun say(kind: Int, text: String) = this@JavaService.say(OutKind.entries[kind], text)
            override fun step(row: String) = this@JavaService.step(row)
            override fun done(ok: Boolean, leaving: Boolean) = this@JavaService.done(ok, leaving)
        })
    }
}
