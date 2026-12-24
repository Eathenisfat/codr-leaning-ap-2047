package com.codr.app

import android.opengl.GLES20
import org.lwjgl.egl.EGL
import org.lwjgl.egl.EGL10
import org.lwjgl.egl.EGL14
import org.lwjgl.opengles.GLES
import org.lwjgl.system.Configuration
import org.lwjgl.system.MemoryStack
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import org.lwjgl.opengles.GLES20 as G

/** An OpenGL ES 2 picture to draw on, using the libraries in the folder CODR_GLES names. */
object DesktopGl {
    val available get() = System.getProperty("codr.gles") != null
    private var display = 0L
    private var context = 0L
    private var config = 0L

    fun open(w: Int, h: Int) {
        if (display == 0L) {
            val dir = System.getProperty("codr.gles")
            Configuration.DISABLE_CHECKS.set(true) // "no native display" is a valid answer here
            Configuration.EGL_LIBRARY_NAME.set("$dir/libEGL.so.1")
            Configuration.EGL_EXPLICIT_INIT.set(true)
            Configuration.OPENGLES_LIBRARY_NAME.set("$dir/libGLESv2.so.2")
            Configuration.OPENGLES_EXPLICIT_INIT.set(true)
            EGL.create()
            MemoryStack.stackPush().use { st ->
                display = org.lwjgl.egl.EGL15.eglGetPlatformDisplay(0x31DD, 0L, null as org.lwjgl.PointerBuffer?) // Mesa with no window system
                check(display != 0L) { "no display ${EGL10.eglGetError()}" }
                check(EGL10.eglInitialize(display, st.mallocInt(1), st.mallocInt(1))) { "init ${Integer.toHexString(EGL10.eglGetError())}" }
                EGL.createDisplayCapabilities(display)
                val found = st.mallocPointer(1)
                EGL10.eglChooseConfig(display, st.ints(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 24,
                    EGL10.EGL_STENCIL_SIZE, 8, EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT, 0x3040, 4, EGL10.EGL_NONE,
                ), found, st.mallocInt(1))
                config = found[0]
                context = EGL10.eglCreateContext(display, config, 0L, st.ints(0x3098, 2, EGL10.EGL_NONE))
                check(context != 0L) { "no context" }
            }
        }
        val surface = MemoryStack.stackPush().use { st -> EGL10.eglCreatePbufferSurface(display, config, st.ints(EGL10.EGL_WIDTH, w, EGL10.EGL_HEIGHT, h, EGL10.EGL_NONE)) }
        EGL14.eglBindAPI(0x30A0)
        check(EGL10.eglMakeCurrent(display, surface, surface, context)) { "make current ${Integer.toHexString(EGL10.eglGetError())}" }
        runCatching { GLES.create() }
        GLES.createCapabilities()
    }

    fun picture(w: Int, h: Int): android.graphics.Bitmap {
        val b = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        G.glReadPixels(0, 0, w, h, G.GL_RGBA, G.GL_UNSIGNED_BYTE, b)
        val px = IntArray(w * h) { k ->
            val i = ((h - 1 - k / w) * w + k % w) * 4
            (255 shl 24) or ((b[i].toInt() and 255) shl 16) or ((b[i + 1].toInt() and 255) shl 8) or (b[i + 2].toInt() and 255)
        }
        return android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888).copy(android.graphics.Bitmap.Config.ARGB_8888, true)
    }

    fun error() = G.glGetError()
}

/** Sends the app's OpenGL calls to the computer's OpenGL ES. */
@Implements(GLES20::class)
class RealGles {
    @Suppress("unused", "TooManyFunctions")
    companion object {
        private fun bytes(b: Buffer?): ByteBuffer? = b as ByteBuffer?
        private fun IntArray.at(i: Int) = copyOfRange(i, size)
        @JvmStatic @Implementation fun glActiveTexture(a: Int) = G.glActiveTexture(a)
        @JvmStatic @Implementation fun glAttachShader(a: Int, b: Int) = G.glAttachShader(a, b)
        @JvmStatic @Implementation fun glBindAttribLocation(a: Int, b: Int, c: String) = G.glBindAttribLocation(a, b, c)
        @JvmStatic @Implementation fun glBindBuffer(a: Int, b: Int) = G.glBindBuffer(a, b)
        @JvmStatic @Implementation fun glBindFramebuffer(a: Int, b: Int) = G.glBindFramebuffer(a, b)
        @JvmStatic @Implementation fun glBindRenderbuffer(a: Int, b: Int) = G.glBindRenderbuffer(a, b)
        @JvmStatic @Implementation fun glBindTexture(a: Int, b: Int) = G.glBindTexture(a, b)
        @JvmStatic @Implementation fun glBlendFunc(a: Int, b: Int) = G.glBlendFunc(a, b)
        @JvmStatic @Implementation fun glBufferData(a: Int, n: Int, b: Buffer?, u: Int) = G.glBufferData(a, b as FloatBuffer, u)
        @JvmStatic @Implementation fun glClear(a: Int) = G.glClear(a)
        @JvmStatic @Implementation fun glClearColor(a: Float, b: Float, c: Float, d: Float) = G.glClearColor(a, b, c, d)
        @JvmStatic @Implementation fun glCompileShader(a: Int) = G.glCompileShader(a)
        @JvmStatic @Implementation fun glCreateProgram() = G.glCreateProgram()
        @JvmStatic @Implementation fun glCreateShader(a: Int) = G.glCreateShader(a)
        @JvmStatic @Implementation fun glDeleteBuffers(n: Int, a: IntArray, o: Int) = G.glDeleteBuffers(a.at(o))
        @JvmStatic @Implementation fun glDeleteTextures(n: Int, a: IntArray, o: Int) = G.glDeleteTextures(a.at(o))
        @JvmStatic @Implementation fun glDepthFunc(a: Int) = G.glDepthFunc(a)
        @JvmStatic @Implementation fun glDepthMask(a: Boolean) = G.glDepthMask(a)
        @JvmStatic @Implementation fun glDisable(a: Int) = G.glDisable(a)
        @JvmStatic @Implementation fun glDisableVertexAttribArray(a: Int) = G.glDisableVertexAttribArray(a)
        @JvmStatic @Implementation fun glDrawArrays(a: Int, b: Int, c: Int) = G.glDrawArrays(a, b, c)
        @JvmStatic @Implementation fun glEnable(a: Int) = G.glEnable(a)
        @JvmStatic @Implementation fun glEnableVertexAttribArray(a: Int) = G.glEnableVertexAttribArray(a)
        @JvmStatic @Implementation fun glFramebufferRenderbuffer(a: Int, b: Int, c: Int, d: Int) = G.glFramebufferRenderbuffer(a, b, c, d)
        @JvmStatic @Implementation fun glFramebufferTexture2D(a: Int, b: Int, c: Int, d: Int, e: Int) = G.glFramebufferTexture2D(a, b, c, d, e)
        @JvmStatic @Implementation fun glGenBuffers(n: Int, a: IntArray, o: Int) { a[o] = G.glGenBuffers() }
        @JvmStatic @Implementation fun glGenFramebuffers(n: Int, a: IntArray, o: Int) { a[o] = G.glGenFramebuffers() }
        @JvmStatic @Implementation fun glGenRenderbuffers(n: Int, a: IntArray, o: Int) { a[o] = G.glGenRenderbuffers() }
        @JvmStatic @Implementation fun glGenTextures(n: Int, a: IntArray, o: Int) { a[o] = G.glGenTextures() }
        @JvmStatic @Implementation fun glGenerateMipmap(a: Int) = G.glGenerateMipmap(a)
        @JvmStatic @Implementation fun glGetProgramInfoLog(a: Int): String = G.glGetProgramInfoLog(a)
        @JvmStatic @Implementation fun glGetProgramiv(a: Int, b: Int, c: IntArray, o: Int) { c[o] = G.glGetProgrami(a, b) }
        @JvmStatic @Implementation fun glGetShaderInfoLog(a: Int): String = G.glGetShaderInfoLog(a)
        @JvmStatic @Implementation fun glGetShaderiv(a: Int, b: Int, c: IntArray, o: Int) { c[o] = G.glGetShaderi(a, b) }
        @JvmStatic @Implementation fun glGetUniformLocation(a: Int, b: String) = G.glGetUniformLocation(a, b)
        @JvmStatic @Implementation fun glLinkProgram(a: Int) = G.glLinkProgram(a)
        @JvmStatic @Implementation fun glRenderbufferStorage(a: Int, b: Int, c: Int, d: Int) = G.glRenderbufferStorage(a, b, c, d)
        @JvmStatic @Implementation fun glShaderSource(a: Int, s: String) = G.glShaderSource(a, s)
        @JvmStatic @Implementation fun glStencilFunc(a: Int, b: Int, c: Int) = G.glStencilFunc(a, b, c)
        @JvmStatic @Implementation fun glStencilOp(a: Int, b: Int, c: Int) = G.glStencilOp(a, b, c)
        @JvmStatic @Implementation fun glTexImage2D(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int, h: Int, i: Buffer?) = G.glTexImage2D(a, b, c, d, e, f, g, h, bytes(i))
        @JvmStatic @Implementation fun glTexParameteri(a: Int, b: Int, c: Int) = G.glTexParameteri(a, b, c)
        @JvmStatic @Implementation fun glUniform1f(a: Int, b: Float) = G.glUniform1f(a, b)
        @JvmStatic @Implementation fun glUniform1i(a: Int, b: Int) = G.glUniform1i(a, b)
        @JvmStatic @Implementation fun glUniform2f(a: Int, b: Float, c: Float) = G.glUniform2f(a, b, c)
        @JvmStatic @Implementation fun glUniform3f(a: Int, b: Float, c: Float, d: Float) = G.glUniform3f(a, b, c, d)
        @JvmStatic @Implementation fun glUniform4fv(a: Int, n: Int, b: FloatArray, o: Int) = G.glUniform4fv(a, b)
        @JvmStatic @Implementation fun glUniformMatrix4fv(a: Int, n: Int, t: Boolean, b: FloatArray, o: Int) = G.glUniformMatrix4fv(a, t, b)
        @JvmStatic @Implementation fun glUseProgram(a: Int) = G.glUseProgram(a)
        @JvmStatic @Implementation fun glVertexAttrib4f(a: Int, b: Float, c: Float, d: Float, e: Float) = G.glVertexAttrib4f(a, b, c, d, e)
        @JvmStatic @Implementation fun glVertexAttribPointer(a: Int, b: Int, c: Int, d: Boolean, e: Int, f: Buffer) = G.glVertexAttribPointer(a, b, c, d, e, f as FloatBuffer)
        @JvmStatic @Implementation fun glVertexAttribPointer(a: Int, b: Int, c: Int, d: Boolean, e: Int, f: Int) = G.glVertexAttribPointer(a, b, c, d, e, f.toLong())
        @JvmStatic @Implementation fun glViewport(a: Int, b: Int, c: Int, d: Int) = G.glViewport(a, b, c, d)
    }
}
