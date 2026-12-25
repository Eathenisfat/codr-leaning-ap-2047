package com.codr.app.csharp

import com.codr.app.run.OutKind
import com.codr.app.run.ProgramService
import java.io.File
import java.util.zip.ZipInputStream

/** C# with Microsoft's own compiler and .NET, both started inside this process by dotnet/host.cpp. */
class CSharpService : ProgramService() {
    private var ready = false

    private external fun startNet(files: String, libs: String, home: String): Int
    private external fun runNet(code: ByteArray, input: ByteArray): Int

    override fun prepare() {
        if (ready) return
        // .NET opens its .dll files itself, so they have to be real files
        val version = assets.open("dotnet/version").bufferedReader().use { it.readText().trim() }
        val dir = File(noBackupFilesDir, "dotnet")
        val here = File(dir, "version")
        if (!here.exists() || here.readText() != version) {
            dir.deleteRecursively()
            dir.mkdirs()
            ZipInputStream(assets.open("dotnet/${android.os.Build.SUPPORTED_ABIS[0]}.bin").buffered(1 shl 16)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    File(dir, File(e.name).name).outputStream().use { zip.copyTo(it) }
                }
            }
            here.writeText(version)
        }
        val home = File(cacheDir, "csharp").apply { mkdirs() }
        // .NET's encryption is Android's own, reached through a few Java classes; loading it from here lets it find them
        System.loadLibrary("System.Security.Cryptography.Native.Android")
        System.loadLibrary("codrnet")
        val files = dir.listFiles { f -> f.name.endsWith(".dll") }!!.joinToString(":") { it.path }
        val e = startNet(files, applicationInfo.nativeLibraryDir, home.path)
        check(e == 0) { ".NET didn't start (${Integer.toHexString(e)})" }
        ready = true
        quiet = true
        runNet("System.Console.WriteLine($\"{1}\");\u0000".toByteArray(), byteArrayOf(0))
        quiet = false
    }

    override fun start(code: String, input: String, steps: Boolean) {
        prepare()
        if (runNet(((if (steps) "\u0001" else "") + code).toByteArray(), input.toByteArray()) != 0) error(".NET didn't answer")
    }

    @Volatile private var quiet = false

    /** Called from host.cpp, on any thread. */
    @Suppress("unused")
    private fun say(kind: Int, bytes: ByteArray) {
        if (quiet) return
        val text = String(bytes)
        when (kind) {
            STARTED -> started()
            STEP -> step(text)
            DONE -> done(text.startsWith("1"), leaving = text.endsWith("x"))
            else -> say(OutKind.entries[kind], text)
        }
    }
}
