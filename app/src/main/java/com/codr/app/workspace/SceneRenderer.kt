package com.codr.app.workspace

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Orbit camera. Read and written from the UI thread and the GL thread. */
class Camera {
    @Volatile var yaw = 0.7f
    @Volatile var pitch = 0.45f
    @Volatile var distance = 60f
    @Volatile var targetX = 0f
    @Volatile var targetY = 4f
    @Volatile var targetZ = 0f

    fun orbit(dx: Float, dy: Float) {
        yaw -= dx * 0.008f
        pitch = (pitch + dy * 0.008f).coerceIn(-0.2f, 1.5f)
    }

    fun zoom(factor: Float) {
        distance = (distance / factor).coerceIn(5f, 400f)
    }

    /** Moves the target in the camera's ground plane. */
    fun pan(dx: Float, dy: Float) {
        val s = distance * 0.0025f
        val rx = cos(yaw)
        val rz = -sin(yaw)
        val fx = sin(yaw)
        val fz = cos(yaw)
        targetX += (-dx * rx + dy * fx) * s
        targetZ += (-dx * rz + dy * fz) * s
    }

    /** Set while playing: the camera keeps the character in the middle. */
    @Volatile var follow = false

    fun reset() {
        yaw = 0.7f; pitch = 0.45f; distance = 60f
        targetX = 0f; targetY = 4f; targetZ = 0f
    }

    /**
     * The ray from the camera through a point on screen (pixels), for tapping parts.
     * Matches the renderer's 55 degree vertical field of view.
     */
    fun ray(x: Float, y: Float, width: Int, height: Int, origin: DoubleArray, dir: DoubleArray) {
        val e = FloatArray(3)
        eye(e)
        val fx = (targetX - e[0]).toDouble(); val fy = (targetY - e[1]).toDouble(); val fz = (targetZ - e[2]).toDouble()
        val fl = kotlin.math.sqrt(fx * fx + fy * fy + fz * fz)
        val f = doubleArrayOf(fx / fl, fy / fl, fz / fl)
        // right = forward x up(0,1,0); up2 = right x forward
        var r = doubleArrayOf(-f[2], 0.0, f[0])
        val rl = kotlin.math.sqrt(r[0] * r[0] + r[2] * r[2]).coerceAtLeast(1e-6)
        r = doubleArrayOf(r[0] / rl, 0.0, r[2] / rl)
        val u = doubleArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        val tanHalf = kotlin.math.tan(Math.toRadians(55.0 / 2))
        val aspect = width.toDouble() / height
        val nx = (2.0 * x / width - 1.0) * tanHalf * aspect
        val ny = (1.0 - 2.0 * y / height) * tanHalf
        for (i in 0..2) {
            origin[i] = e[i].toDouble()
            dir[i] = f[i] + r[i] * nx + u[i] * ny
        }
        val dl = kotlin.math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        for (i in 0..2) dir[i] /= dl
    }

    fun eye(out: FloatArray) {
        out[0] = targetX + distance * cos(pitch) * sin(yaw)
        out[1] = targetY + distance * sin(pitch)
        out[2] = targetZ + distance * cos(pitch) * cos(yaw)
    }
}

private class Mesh(val positions: FloatBuffer, val normals: FloatBuffer, val count: Int)

private fun buffer(data: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(data); position(0)
    }

private class MeshBuilder {
    val p = ArrayList<Float>()
    val n = ArrayList<Float>()

    fun tri(a: FloatArray, b: FloatArray, c: FloatArray, normal: FloatArray? = null) {
        val nn = normal ?: run {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            val x = uy * vz - uz * vy; val y = uz * vx - ux * vz; val z = ux * vy - uy * vx
            val l = kotlin.math.sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
            floatArrayOf(x / l, y / l, z / l)
        }
        for (v in listOf(a, b, c)) {
            p.add(v[0]); p.add(v[1]); p.add(v[2])
            n.add(nn[0]); n.add(nn[1]); n.add(nn[2])
        }
    }

    fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray) {
        tri(a, b, c); tri(a, c, d)
    }

    fun build() = Mesh(buffer(p.toFloatArray()), buffer(n.toFloatArray()), p.size / 3)
}

private fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)

private fun cube(): Mesh = MeshBuilder().apply {
    val h = 0.5f
    quad(v(-h, -h, h), v(h, -h, h), v(h, h, h), v(-h, h, h))      // front +z
    quad(v(h, -h, -h), v(-h, -h, -h), v(-h, h, -h), v(h, h, -h))  // back
    quad(v(h, -h, h), v(h, -h, -h), v(h, h, -h), v(h, h, h))      // right
    quad(v(-h, -h, -h), v(-h, -h, h), v(-h, h, h), v(-h, h, -h))  // left
    quad(v(-h, h, h), v(h, h, h), v(h, h, -h), v(-h, h, -h))      // top
    quad(v(-h, -h, -h), v(h, -h, -h), v(h, -h, h), v(-h, -h, h))  // bottom
}.build()

// Roblox wedge: tall at the back (+Z), sloping down to the front (-Z).
private fun wedge(): Mesh = MeshBuilder().apply {
    val h = 0.5f
    tri(v(h, -h, h), v(h, -h, -h), v(h, h, h))                  // right
    tri(v(-h, -h, -h), v(-h, -h, h), v(-h, h, h))               // left
    quad(v(h, -h, h), v(h, h, h), v(-h, h, h), v(-h, -h, h))    // back
    quad(v(-h, -h, -h), v(h, -h, -h), v(h, -h, h), v(-h, -h, h)) // bottom
    quad(v(-h, -h, -h), v(-h, h, h), v(h, h, h), v(h, -h, -h))  // slope
}.build()

private fun sphere(stacks: Int = 16, slices: Int = 24): Mesh = MeshBuilder().apply {
    fun pt(i: Int, j: Int): FloatArray {
        val th = PI * i / stacks
        val ph = 2 * PI * j / slices
        return v((0.5 * sin(th) * cos(ph)).toFloat(), (0.5 * cos(th)).toFloat(), (0.5 * sin(th) * sin(ph)).toFloat())
    }
    for (i in 0 until stacks) for (j in 0 until slices) {
        val a = pt(i, j); val b = pt(i + 1, j); val c = pt(i + 1, j + 1); val d = pt(i, j + 1)
        // smooth normals: on a unit sphere the normal is the position * 2
        fun nn(x: FloatArray) = v(x[0] * 2, x[1] * 2, x[2] * 2)
        if (i != 0) {
            tri(a, d, c)
            replaceNormals(listOf(nn(a), nn(d), nn(c)))
        }
        if (i != stacks - 1) {
            tri(a, c, b)
            replaceNormals(listOf(nn(a), nn(c), nn(b)))
        }
    }
}.build()

private fun MeshBuilder.replaceNormals(ns: List<FloatArray>) {
    val start = n.size - 9
    for (k in 0..2) for (c in 0..2) n[start + k * 3 + c] = ns[k][c]
}

// Roblox cylinders lie along the X axis.
private fun cylinder(slices: Int = 28): Mesh = MeshBuilder().apply {
    val h = 0.5f
    for (j in 0 until slices) {
        val a0 = 2 * PI * j / slices
        val a1 = 2 * PI * (j + 1) / slices
        val y0 = (0.5 * cos(a0)).toFloat(); val z0 = (0.5 * sin(a0)).toFloat()
        val y1 = (0.5 * cos(a1)).toFloat(); val z1 = (0.5 * sin(a1)).toFloat()
        tri(v(-h, y0, z0), v(h, y1, z1), v(h, y0, z0))
        replaceNormals(listOf(v(0f, y0 * 2, z0 * 2), v(0f, y1 * 2, z1 * 2), v(0f, y0 * 2, z0 * 2)))
        tri(v(-h, y0, z0), v(-h, y1, z1), v(h, y1, z1))
        replaceNormals(listOf(v(0f, y0 * 2, z0 * 2), v(0f, y1 * 2, z1 * 2), v(0f, y1 * 2, z1 * 2)))
        tri(v(h, 0f, 0f), v(h, y0, z0), v(h, y1, z1), v(1f, 0f, 0f))
        tri(v(-h, 0f, 0f), v(-h, y1, z1), v(-h, y0, z0), v(-1f, 0f, 0f))
    }
}.build()

private const val VERTEX = """
uniform mat4 uViewProj;
uniform mat4 uModel;     // translate * rotate * scale
uniform mat4 uRot;       // rotation only
uniform vec3 uSize;
attribute vec3 aPos;
attribute vec3 aNormal;
varying vec3 vNormal;
varying vec3 vWorld;
varying vec3 vLocal;
void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorld = world.xyz;
    vLocal = aPos * uSize;
    // inverse-transpose of rotate*scale is rotate*(1/scale)
    vNormal = normalize((uRot * vec4(aNormal / uSize, 0.0)).xyz);
    gl_Position = uViewProj * world;
}
"""

private const val FRAGMENT = """
precision mediump float;
uniform vec3 uColor;
uniform float uAlpha;
uniform float uGrid;
uniform vec3 uEye;
uniform vec3 uSky;
varying vec3 vNormal;
varying vec3 vWorld;
varying vec3 vLocal;
void main() {
    vec3 n = normalize(vNormal);
    vec3 light = normalize(vec3(0.45, 0.85, 0.3));
    float diff = max(dot(n, light), 0.0);
    float hemi = 0.5 + 0.5 * n.y;
    vec3 col = uColor * (0.38 + 0.22 * hemi + 0.55 * diff);
    if (uGrid > 0.5 && n.y > 0.9) {
        // stud-sized grid on the baseplate top
        vec2 g = abs(fract(vWorld.xz / 4.0 + 0.5) - 0.5) * 4.0;
        float line = 1.0 - smoothstep(0.0, 0.12, min(g.x, g.y));
        col = mix(col, col * 0.82, line);
    }
    float dist = length(vWorld - uEye);
    float fog = clamp((dist - 220.0) / 380.0, 0.0, 1.0);
    col = mix(col, uSky, fog);
    gl_FragColor = vec4(col, uAlpha);
}
"""

class SceneRenderer(private val scene: Scene, private val camera: Camera, private val dark: Boolean) : GLSurfaceView.Renderer {
    private var program = 0
    private val meshes = HashMap<Int, Mesh>()
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val viewProj = FloatArray(16)
    private val model = FloatArray(16)
    private val rot = FloatArray(16)
    private val tmp = FloatArray(16)
    private val eye = FloatArray(3)
    private var width = 1
    private var height = 1
    private var lastNanos = 0L
    @Volatile var paused = false

    private val sky = if (dark) floatArrayOf(0.11f, 0.12f, 0.14f) else floatArrayOf(0.73f, 0.82f, 0.9f)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = link(VERTEX, FRAGMENT)
        meshes[Shape.BLOCK] = cube()
        meshes[Shape.BALL] = sphere()
        meshes[Shape.CYLINDER] = cylinder()
        meshes[Shape.WEDGE] = wedge()
        meshes[Shape.CORNER_WEDGE] = wedge()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        // no back-face culling: meshes are small and this keeps every face visible
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glClearColor(sky[0], sky[1], sky[2], 1f)
        lastNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w); height = max(1, h)
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = (now - lastNanos) / 1e9
        lastNanos = now
        if (!paused) scene.step(dt)
        if (camera.follow) {
            scene.character?.takeIf { it.alive }?.let { c ->
                // ease towards the character so the view doesn't jitter
                val k = min(1.0, dt * 12).toFloat()
                camera.targetX += (c.pos[0].toFloat() - camera.targetX) * k
                camera.targetY += (c.pos[1].toFloat() + 1.5f - camera.targetY) * k
                camera.targetZ += (c.pos[2].toFloat() - camera.targetZ) * k
            }
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.perspectiveM(proj, 0, 55f, width.toFloat() / height, 0.5f, 2000f)
        camera.eye(eye)
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], camera.targetX, camera.targetY, camera.targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProj, 0, proj, 0, view, 0)

        GLES20.glUseProgram(program)
        val uViewProj = GLES20.glGetUniformLocation(program, "uViewProj")
        GLES20.glUniformMatrix4fv(uViewProj, 1, false, viewProj, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uEye"), eye[0], eye[1], eye[2])
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uSky"), sky[0], sky[1], sky[2])

        val parts = scene.snapshot()
        val opaque = parts.filter { it.transparency < 0.01f }
        val clear = parts.filter { it.transparency >= 0.01f && it.transparency < 0.999f }
            .sortedByDescending { dist2(it) }

        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        for (p in opaque) draw(p)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        for (p in clear) draw(p)
        GLES20.glDepthMask(true)
    }

    private fun dist2(p: Part): Double {
        val dx = p.pos[0] - eye[0]; val dy = p.pos[1] - eye[1]; val dz = p.pos[2] - eye[2]
        return dx * dx + dy * dy + dz * dz
    }

    private fun draw(p: Part) {
        val mesh = meshes[p.shape] ?: meshes[Shape.BLOCK]!!
        // column-major rotation matrix from the row-major CFrame rotation
        Matrix.setIdentityM(rot, 0)
        for (r in 0..2) for (c in 0..2) rot[c * 4 + r] = p.rot[r * 3 + c].toFloat()
        var sx = p.size[0].toFloat(); var sy = p.size[1].toFloat(); var sz = p.size[2].toFloat()
        if (p.shape == Shape.BALL) {
            val m = min(sx, min(sy, sz)); sx = m; sy = m; sz = m
        } else if (p.shape == Shape.CYLINDER) {
            val d = min(sy, sz); sy = d; sz = d
        }
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, p.pos[0].toFloat(), p.pos[1].toFloat(), p.pos[2].toFloat())
        Matrix.multiplyMM(tmp, 0, model, 0, rot, 0)
        Matrix.scaleM(tmp, 0, sx, sy, sz)

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uModel"), 1, false, tmp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uRot"), 1, false, rot, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uSize"), sx, sy, sz)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uColor"), p.color[0], p.color[1], p.color[2])
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uAlpha"), 1f - p.transparency)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uGrid"), if (sx > 60 && sz > 60) 1f else 0f)

        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        val aNormal = GLES20.glGetAttribLocation(program, "aNormal")
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, mesh.positions)
        GLES20.glEnableVertexAttribArray(aNormal)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 0, mesh.normals)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.count)
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
        return s
    }

    private fun link(vs: String, fs: String): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }
}
