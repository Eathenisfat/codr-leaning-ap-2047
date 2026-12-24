package com.codr.app.workspace

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.view.TextureView
import kotlin.concurrent.thread

/**
 * Shows the 3D world. A GLSurfaceView has a window of its own under the app's, and on some phones that window
 * lags behind when the view changes size (pressing Play, opening the keyboard), leaving part of it black.
 * A TextureView is drawn with everything else, so the two can't disagree.
 */
class WorldView(context: Context, private val renderer: SceneRenderer) : TextureView(context), TextureView.SurfaceTextureListener {
    private class Drawing(val texture: SurfaceTexture, @Volatile var width: Int, @Volatile var height: Int) {
        @Volatile var stopped = false
    }

    private var drawing: Drawing? = null

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        drawing?.stopped = true
        val d = Drawing(texture, width, height)
        drawing = d
        thread(name = "3D view") { draw(d) }
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        drawing?.let { it.width = width; it.height = height }
    }

    /** The drawing thread lets go of the texture itself, once it's done with it. */
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        stop()
        return false
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}

    fun stop() {
        drawing?.stopped = true
        drawing = null
    }

    private fun draw(d: Drawing) {
        try {
            // Android can take the graphics context away; then everything starts again
            while (!d.stopped) synchronized(renderer) { Egl(d.texture).use { it.run(d) } }
        } finally {
            d.texture.release()
        }
    }

    private inner class Egl(private val texture: SurfaceTexture) : AutoCloseable {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        private val config: EGLConfig?

        init {
            val version = IntArray(2)
            EGL14.eglInitialize(display, version, 0, version, 1)
            config = pick(24) ?: pick(16)
            if (config != null) context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        }

        private fun pick(depth: Int): EGLConfig? {
            val found = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            val want = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, depth, EGL14.EGL_NONE,
            )
            return if (EGL14.eglChooseConfig(display, want, 0, found, 0, 1, count, 0) && count[0] > 0) found[0] else null
        }

        private fun connect(): Boolean {
            if (surface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(display, surface)
            }
            surface = EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0) ?: EGL14.EGL_NO_SURFACE
            return surface != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, surface, surface, context)
        }

        fun run(d: Drawing) {
            if (config == null || context == EGL14.EGL_NO_CONTEXT) { d.stopped = true; return }
            var width = 0
            var height = 0
            var fresh = true
            while (!d.stopped) {
                if (d.width != width || d.height != height) {
                    width = d.width
                    height = d.height
                    if (!connect()) { Thread.sleep(50); return }
                    if (fresh) renderer.onSurfaceCreated(null, null)
                    fresh = false
                    renderer.onSurfaceChanged(null, width, height)
                }
                if (renderer.hold) { Thread.sleep(4); continue }
                renderer.onDrawFrame(null)
                if (!EGL14.eglSwapBuffers(display, surface) && !d.stopped) { Thread.sleep(50); return }
            }
        }

        override fun close() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
        }
    }
}
