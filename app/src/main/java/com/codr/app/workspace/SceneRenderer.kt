package com.codr.app.workspace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.codr.app.roblox.RobloxAssets
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val LIGHTS = 8
private const val SHADOW = 1024

private const val VERTEX = """
uniform mat4 uViewProj;
uniform mat4 uModel;
uniform mat4 uShadow;
uniform vec3 uSize;
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUV;
attribute vec4 aColor;
varying vec3 vNormal;
varying vec3 vWorld;
varying vec3 vLocal;
varying vec3 vSide;
varying vec2 vUV;
varying vec4 vColor;
varying vec3 vShade;
void main() {
    vec4 world = uModel * vec4(aPos * uSize, 1.0);
    vWorld = world.xyz;
    vLocal = aPos * uSize;
    vSide = aNormal / uSize;
    vNormal = (uModel * vec4(vSide, 0.0)).xyz;
    vUV = aUV;
    vColor = aColor;
    vec4 s = uShadow * vec4(vWorld + normalize(vNormal) * 0.12, 1.0);
    vShade = s.xyz * 0.5 + 0.5;
    gl_Position = uViewProj * world;
}
"""

private const val GRADE = """
uniform vec3 uGrade;
uniform vec3 uTint;
uniform float uExposure;
vec3 grade(vec3 c) {
    c *= uExposure;
    c = (c - 0.5) * (1.0 + uGrade.y) + 0.5 + uGrade.x;
    c = mix(vec3(dot(c, vec3(0.3, 0.59, 0.11))), c, 1.0 + uGrade.z);
    return c * uTint;
}
"""

private const val FRAGMENT = """
precision highp float;
uniform vec3 uColor;
uniform float uAlpha;
uniform float uKind;
uniform float uShine;
uniform vec3 uEye;
uniform vec3 uSun;
uniform vec3 uSunColor;
uniform vec3 uAmbient;
uniform vec3 uFog;
uniform vec2 uFogRange;
uniform vec3 uSky;
uniform highp sampler2D uShadowMap; // without highp, phones may round what they read
uniform float uGrain;
uniform sampler2D uTexture;
uniform float uTextured;
uniform float uPass;
uniform vec4 uLightAt[8];
uniform vec4 uLightColor[8];
uniform vec4 uLightDir[8];
varying vec3 vNormal;
varying vec3 vWorld;
varying vec3 vLocal;
varying vec3 vSide;
varying vec2 vUV;
varying vec4 vColor;
varying vec3 vShade;
""" + GRADE + """
float hash(vec2 p) { return fract(sin(dot(mod(p, 289.0), vec2(12.9898, 78.233))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float near(vec2 at, float slack) {
    vec4 d = texture2D(uShadowMap, at);
    return step(vShade.z - slack, dot(d, vec4(1.0, 1.0 / 255.0, 1.0 / 65025.0, 1.0 / 16581375.0)));
}
// uGrain is how wide a shadow pixel is. Flat light needs more slack than light from straight above.
float lit(float sun) {
    float slack = (0.15 + uGrain * 3.2 * min(sqrt(max(1.0 - sun * sun, 0.0)) / sun, 8.0)) / 899.0;
    vec2 edge = abs(vShade.xy - 0.5);
    if (edge.x > 0.495 || edge.y > 0.495 || vShade.z > 1.0) return 1.0;
    float s = 0.0;
    float t = 0.9 / 1024.0;
    s += near(vShade.xy + vec2(-t, -t), slack);
    s += near(vShade.xy + vec2(t, -t), slack);
    s += near(vShade.xy + vec2(-t, t), slack);
    s += near(vShade.xy + vec2(t, t), slack);
    s += near(vShade.xy, slack);
    float border = smoothstep(0.42, 0.495, max(edge.x, edge.y));
    return mix(s / 5.0, 1.0, border);
}
void main() {
    // land and water come in one piece; each is drawn in its own turn
    if (uPass > 0.5 && (vColor.a < 0.99) != (uPass > 1.5)) discard;
    vec3 n = normalize(vNormal);
    vec3 look = uEye - vWorld;
    float dist = length(look);
    look /= dist;
    if (dot(n, look) < 0.0 && uAlpha < 0.99) n = -n;
    vec4 base = vec4(uColor * vColor.rgb, uAlpha * vColor.a);
    if (uTextured > 0.5) {
        vec4 t = texture2D(uTexture, vUV);
        if (uTextured > 1.5) base = vec4(mix(base.rgb, t.rgb, t.a), base.a); else base *= t;
    }
    // patterns are laid on the side of the part facing us most
    vec3 a = abs(vSide);
    vec2 uv = a.y > a.x && a.y > a.z ? vLocal.xz : (a.x > a.z ? vLocal.zy : vLocal.xy);
    float calm = clamp(1.0 - dist / 160.0, 0.0, 1.0);
    float shine = uShine;
    float gloss = 0.12;
    if (uKind > 0.5) {
        if (uKind < 1.5) {                       // baseplate: stud grid
            vec2 g = abs(fract(vLocal.xz / 4.0 + 0.5) - 0.5) * 4.0;
            float line = (1.0 - smoothstep(0.0, 0.1, min(g.x, g.y))) * step(0.9, n.y);
            base.rgb *= 1.0 - 0.16 * line * clamp(1.0 - dist / 260.0, 0.0, 1.0);
        } else if (uKind < 2.5) {                // wood
            float plank = floor(uv.y / 1.0);
            float grain = noise(vec2(uv.x * 0.7 + plank * 7.0, uv.y * 9.0));
            float gap = smoothstep(0.0, 0.05, fract(uv.y)) ;
            base.rgb *= mix(1.0, (0.82 + 0.3 * grain) * (0.75 + 0.25 * gap), 0.35 + 0.65 * calm);
        } else if (uKind < 3.5) {                // brick
            vec2 b = uv / vec2(2.0, 1.0);
            b.x += 0.5 * mod(floor(b.y), 2.0);
            vec2 f = fract(b);
            float mortar = step(0.04, f.x) * step(0.08, f.y);
            base.rgb = mix(base.rgb * 0.8, base.rgb * (0.88 + 0.22 * hash(floor(b))), mix(0.8, mortar, calm));
        } else if (uKind < 4.5) {                // grass, sand, snow, ground
            base.rgb *= mix(1.0, 0.8 + 0.4 * noise(uv * 3.0) * (0.6 + 0.8 * noise(uv * 0.35)), 0.4 + 0.6 * calm);
        } else if (uKind < 5.5) {                // metal
            shine = max(shine, 0.28);
            gloss = 0.6;
            base.rgb *= 0.94 + 0.1 * noise(vec2(uv.x * 0.6, uv.y * 24.0)) * calm;
        } else if (uKind < 6.5) {                // diamond plate
            shine = max(shine, 0.18);
            gloss = 0.5;
            vec2 d = fract(vec2(uv.x + uv.y, uv.x - uv.y) * 1.2) - 0.5;
            float bump = 1.0 - smoothstep(0.02, 0.09, min(abs(d.x) + step(0.3, abs(d.y)), abs(d.y) + step(0.3, abs(d.x))));
            base.rgb *= 1.0 + 0.25 * bump * calm;
        } else if (uKind < 7.5) {                // concrete, slate, rock
            base.rgb *= mix(1.0, 0.82 + 0.2 * noise(uv * 1.3) + 0.16 * noise(uv * 7.0), 0.35 + 0.65 * calm);
        } else if (uKind < 8.5) {                // cobblestone, pebble
            vec2 b = uv * 1.1;
            b.x += 0.5 * mod(floor(b.y), 2.0);
            vec2 f = fract(b) - 0.5;
            float stone = 1.0 - smoothstep(0.36, 0.5, length(f) * 0.95);
            base.rgb *= mix(0.85, (0.62 + 0.38 * stone) * (0.85 + 0.3 * hash(floor(b))), calm);
        } else if (uKind < 9.5) {                // ice, glass, marble
            shine = max(shine, 0.2);
            gloss = 0.7;
            base.rgb *= 0.95 + 0.1 * noise(uv * 0.8);
        } else if (uKind < 10.5) {               // fabric, carpet
            base.rgb *= 1.0 - 0.18 * calm * step(0.5, fract((floor(uv.x * 7.0) + floor(uv.y * 7.0)) * 0.5));
            gloss = 0.0;
        }
    }
    vec3 col;
    if (uKind > 19.0) {
        col = base.rgb * 1.25;                   // neon shines by itself
    } else {
        float sun = max(dot(n, uSun), 0.0);
        if (sun > 0.0) sun *= mix(1.0, lit(min(sun, 1.0)), smoothstep(0.02, 0.25, sun)); // light along a side makes stripes
        vec3 light = uAmbient * (0.72 + 0.28 * n.y) + uSunColor * sun;
        for (int i = 0; i < 8; i++) {
            if (uLightAt[i].w <= 0.0) break;
            vec3 to = uLightAt[i].xyz - vWorld;
            float d = length(to);
            to /= max(d, 0.001);
            float reach = clamp(1.0 - d / uLightAt[i].w, 0.0, 1.0);
            float cone = smoothstep(uLightDir[i].w - 0.05, uLightDir[i].w + 0.03, dot(-to, uLightDir[i].xyz));
            light += uLightColor[i].rgb * reach * reach * cone * (0.25 + 0.75 * max(dot(n, to), 0.0));
        }
        col = base.rgb * light;
        vec3 mirror = reflect(-look, n);
        vec3 sky = mix(uFog, uSky, clamp(mirror.y, 0.0, 1.0));
        float rim = pow(clamp(1.0 - dot(n, look), 0.001, 1.0), 4.0);
        col = mix(col, sky, clamp(shine + rim * 0.5 * step(0.15, shine), 0.0, 1.0));
        col += uSunColor * gloss * pow(clamp(dot(mirror, uSun), 0.001, 1.0), 28.0) * step(0.001, sun);
    }
    float fog = clamp((dist - uFogRange.x) / max(uFogRange.y - uFogRange.x, 0.01), 0.0, 1.0);
    gl_FragColor = vec4(grade(mix(col, uFog, fog)), base.a);
}
"""

private const val DEPTH_FRAGMENT = """
precision highp float;
varying vec4 vColor;
varying vec3 vShade;
void main() {
    if (vColor.a < 0.99) discard;
    // not gl_FragCoord.z: phones may round that to half a stud, which shades everything in stripes
    vec4 e = fract(vShade.z * vec4(1.0, 255.0, 65025.0, 16581375.0));
    gl_FragColor = e - e.yzww * vec4(1.0 / 255.0, 1.0 / 255.0, 1.0 / 255.0, 0.0);
}
"""

private const val SKY_VERTEX = """
attribute vec3 aPos;
uniform vec3 uRight;
uniform vec3 uUp;
uniform vec3 uBack;
varying vec3 vRay;
void main() {
    vRay = uRight * aPos.x + uUp * aPos.y - uBack;
    gl_Position = vec4(aPos.xy, 0.9999, 1.0);
}
"""

private const val SKY_FRAGMENT = """
precision highp float;
uniform vec3 uSky;
uniform vec3 uFog;
uniform vec3 uSun;
uniform vec3 uSunColor;
uniform float uNight;
uniform float uHaze;
varying vec3 vRay;
""" + GRADE + """
void main() {
    vec3 d = normalize(vRay);
    vec3 col = mix(uFog, uSky, smoothstep(-0.02, 0.55, d.y));
    float s = dot(d, uSun);
    // some phones make pow(0.0, ...) "not a number", which shows as black on the whole side away from the sun
    float glow = s > 0.5 ? pow(s, 60.0) : 0.0;
    col += uSunColor * (0.35 * glow + step(0.9993, s));
    col += vec3(0.75, 0.78, 0.85) * smoothstep(0.9990, 0.9993, -s) * uNight;
    vec3 cell = floor(d * 90.0);
    float star = fract(sin(dot(cell, vec3(12.98, 78.23, 37.72))) * 43758.55);
    vec3 mid = (cell + 0.5) / 90.0 - d;
    col += step(0.992, star) * uNight * (1.0 - smoothstep(0.001, 0.004, length(mid))) * step(0.0, d.y);
    gl_FragColor = vec4(grade(mix(col, uFog, uHaze)), 1.0);
}
"""

private const val FLAT_VERTEX = """
uniform mat4 uViewProj;
attribute vec3 aPos;
attribute vec2 aUV;
attribute vec4 aColor;
varying vec2 vUV;
varying vec4 vColor;
void main() {
    vUV = aUV;
    vColor = aColor;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""

// colours and textures arrive multiplied by their alpha, so one blend mode does both glow and smoke
private const val FLAT_FRAGMENT = """
precision mediump float;
uniform sampler2D uTexture;
varying vec2 vUV;
varying vec4 vColor;
void main() {
    gl_FragColor = texture2D(uTexture, vUV) * vColor;
}
"""

/** Draws the workspace: sky, sunlight with shadows, parts, terrain, meshes, effects and signs. */
class SceneRenderer(
    private val scene: Scene,
    private val camera: Camera,
    private val assets: RobloxAssets? = null,
    private val density: Float = 1f,
) : GLSurfaceView.Renderer {
    /** A linked program and where its inputs live. */
    private class Program(val id: Int) {
        private val uniforms = HashMap<String, Int>()
        fun u(name: String) = uniforms.getOrPut(name) { GLES20.glGetUniformLocation(id, name) }
    }

    private class Buffer(val id: Int, val count: Int)
    private class Sign(val texture: Int, var source: String, var assets: Int)

    private lateinit var solid: Program
    private lateinit var depth: Program
    private lateinit var skyProgram: Program
    private lateinit var flat: Program
    private val shapes = HashMap<Int, Buffer>()
    private val meshes = HashMap<String, Pair<Buffer, FloatArray>?>()
    private val terrain = HashMap<Int, Buffer>()
    private var terrainVersion = -1
    private var grain = 0.1f
    private val textures = HashMap<String, Int>()
    private val signs = HashMap<Int, Sign>()
    private val painter = GuiPainter(assets)
    private var shadowTexture = 0
    private var shadowFrame = 0
    private var white = 0
    private var screenQuad = Buffer(0, 0)
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val viewProj = FloatArray(16)
    private val shadow = FloatArray(16)
    private val model = FloatArray(16)
    private var width = 1
    private var height = 1
    private var lastNanos = 0L
    @Volatile var paused = false
    /** Keeps the last picture on screen while the world is being put together again. */
    @Volatile var hold = false
    /** The signs to show, set from the UI thread. */
    @Volatile var panels: List<GuiPanel> = emptyList()

    private var batch = FloatArray(9 * 6 * 256)
    private var batched = 0
    private var batchBuffer: FloatBuffer = floats(batch.size)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        solid = link(VERTEX, FRAGMENT)
        depth = link(VERTEX.replace("gl_Position = uViewProj * world;", "gl_Position = uViewProj * world; vShade = gl_Position.xyz * 0.5 + 0.5;"), DEPTH_FRAGMENT)
        skyProgram = link(SKY_VERTEX, SKY_FRAGMENT)
        flat = link(FLAT_VERTEX, FLAT_FRAGMENT)
        shapes.clear(); meshes.clear(); terrain.clear(); textures.clear(); signs.clear()
        terrainVersion = -1
        shapes[Shape.BLOCK] = upload(cube())
        shapes[Shape.BALL] = upload(sphere())
        shapes[Shape.CYLINDER] = upload(cylinder())
        shapes[Shape.WEDGE] = upload(wedge())
        shapes[Shape.CORNER_WEDGE] = upload(cornerWedge())
        shapes[HEAD] = upload(head())
        screenQuad = upload(floatArrayOf(
            -1f, -1f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, -1f, 0f, 0f, 0f, 1f, 1f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f,
            -1f, -1f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f, -1f, 1f, 0f, 0f, 0f, 1f, 0f, 1f,
        ))
        white = pixels(1, 1, IntArray(1) { -1 })
        textures["fire"] = glowTexture { x, y -> max(0f, 1 - sqrt(x * x + y * y)).let { it * it * (3 - 2 * it) } }
        textures["smoke"] = glowTexture { x, y -> max(0f, 1 - sqrt(x * x + y * y)).let { it * (0.75f + 0.25f * kotlin.math.sin(x * 9 + y * 5) * kotlin.math.cos(y * 8 - x * 3)) } }
        textures["sparkle"] = glowTexture { x, y ->
            val star = max(0f, 1 - sqrt(abs(x) * 1.2f) - sqrt(abs(y) * 1.2f) + 0.12f)
            min(1f, star * 1.6f + max(0f, 1 - 4 * sqrt(x * x + y * y)))
        }
        makeShadowMap()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        lastNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w); height = max(1, h)
        camera.width = width; camera.height = height
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = min((now - lastNanos) / 1e9, 0.25)
        lastNanos = now
        if (!paused) scene.step(dt)
        draw(dt.toFloat())
    }

    internal fun draw(dt: Float) {
        val parts = scene.snapshot()
        val byId = parts.associateBy { it.id }
        val stage = scene.stage
        if (!paused) stage.step(dt, byId)
        follow(dt, byId)

        val cam = camera.frame()
        val fx = stage.effects
        val day = stage.daylight
        val light = Light(day)
        val shown = parts.filter { it.transparency < 0.999f && !(it.isCharacter && camera.inside) }

        loadTerrain()
        drawShadows(shown, light.dir, cam)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(light.fog[0], light.fog[1], light.fog[2], 1f)
        GLES20.glDepthMask(true)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT or GLES20.GL_STENCIL_BUFFER_BIT)
        Matrix.perspectiveM(proj, 0, camera.fov, width.toFloat() / height, 0.3f, 3000f)
        camera.view(view, cam)
        Matrix.multiplyMM(viewProj, 0, proj, 0, view, 0)

        GLES20.glDisable(GLES20.GL_BLEND)
        drawSky(cam, day, light)

        begin(solid, viewProj)
        setLight(cam, day, light, fx, byId)
        val (clear, opaque) = shown.partition { it.transparency >= 0.01f }
        for (p in opaque) drawPart(solid, p, fx)
        drawTerrain(false)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        drawPictures(fx, byId)
        GLES20.glDepthMask(false)
        for (p in clear.sortedByDescending { far(it.pos[0], it.pos[1], it.pos[2], cam) }) drawPart(solid, p, fx)
        drawTerrain(true)
        drawGlows(fx, byId)

        GLES20.glUseProgram(flat.id)
        GLES20.glUniformMatrix4fv(flat.u("uViewProj"), 1, false, viewProj, 0)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        drawEffects(fx, byId, cam)
        drawSigns(byId, cam)
        GLES20.glDepthMask(true)
    }

    private fun far(x: Double, y: Double, z: Double, cam: FloatArray): Double {
        val dx = x - cam[0]; val dy = y - cam[1]; val dz = z - cam[2]
        return dx * dx + dy * dy + dz * dz
    }

    private fun follow(dt: Float, parts: Map<Int, Part>) {
        if (!camera.follow) { camera.room = camera.maxDistance; return }
        val other = camera.subject?.let { parts[it] }
        val at = other?.pos ?: scene.character?.takeIf { it.alive }?.pos ?: return
        // ease towards the character so the view doesn't jitter
        val k = if (camera.firstPerson) 1f else min(1f, dt * 14)
        camera.targetX += (at[0].toFloat() - camera.targetX) * k
        camera.targetY += (at[1].toFloat() + (if (other == null) 1.5f else 0f) - camera.targetY) * k
        camera.targetZ += (at[2].toFloat() - camera.targetZ) * k

        // come closer when a wall or the ground is in the way: from behind it you'd only see its dark back
        val back = camera.back()
        val free = scene.clearView(camera.targetX, camera.targetY, camera.targetZ, back, camera.distance + 1f)
        val room = if (free == null) camera.distance else max(0.5f, free - 0.6f)
        camera.room = if (room < camera.room) room else camera.room + (room - camera.room) * min(1f, dt * 8)
    }

    // Light ---------------------------------------------------------------------------------

    private class Light(d: Daylight) {
        val height = d.sun[1]
        val night = (1 - (height + 0.12f) / 0.3f).coerceIn(0f, 1f)
        /** The sun by day, the moon by night. */
        val dir = if (height > -0.08f) d.sun else FloatArray(3) { -d.sun[it] }
        private val dusk = (1 - abs(height) / 0.35f).coerceIn(0f, 1f)
        private val strength = d.brightness / 2 * (if (height > -0.08f) ((height + 0.08f) / 0.25f).coerceIn(0f, 1f) * 0.75f else 0.12f)
        val sun = floatArrayOf(strength, strength * (0.96f - 0.3f * dusk), strength * (0.88f - 0.5f * dusk))
        val ambient = FloatArray(3) { (d.ambient[it] * (1.1f - 0.75f * night) + (if (it == 2) 0.06f else 0.02f)).coerceAtLeast(0.03f) }
        val sky = FloatArray(3) { k -> mix(floatArrayOf(0.30f, 0.54f, 0.86f)[k], floatArrayOf(0.02f, 0.03f, 0.08f)[k], night) }
        /** Where the ground meets the sky. Real fog has the colour the game chose. */
        val fog = FloatArray(3) { k ->
            val clear = mix(mix(floatArrayOf(0.74f, 0.85f, 0.95f)[k], floatArrayOf(0.95f, 0.62f, 0.42f)[k], dusk * 0.8f), floatArrayOf(0.05f, 0.06f, 0.12f)[k], night)
            if (d.fogEnd < 5000) d.fog[k] else clear
        }
        val haze = if (d.fogEnd < 5000) (1.1f - d.fogEnd / 2500).coerceIn(0f, 1f) else 0f
        val range = if (d.fogEnd < 5000) floatArrayOf(d.fogStart, d.fogEnd) else floatArrayOf(500f, 2200f)
        private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    }

    private fun setGrade(p: Program, d: Daylight) {
        GLES20.glUniform3f(p.u("uGrade"), d.grade[0], d.grade[1], d.grade[2])
        GLES20.glUniform3f(p.u("uTint"), d.grade[3], d.grade[4], d.grade[5])
        GLES20.glUniform1f(p.u("uExposure"), Math.pow(2.0, d.exposure.toDouble()).toFloat())
    }

    private fun setLight(cam: FloatArray, d: Daylight, l: Light, fx: Effects, parts: Map<Int, Part>) {
        val p = solid
        GLES20.glUniform3f(p.u("uEye"), cam[0], cam[1], cam[2])
        GLES20.glUniform3f(p.u("uSun"), l.dir[0], l.dir[1], l.dir[2])
        GLES20.glUniform3f(p.u("uSunColor"), l.sun[0], l.sun[1], l.sun[2])
        GLES20.glUniform3f(p.u("uAmbient"), l.ambient[0], l.ambient[1], l.ambient[2])
        GLES20.glUniform3f(p.u("uFog"), l.fog[0], l.fog[1], l.fog[2])
        GLES20.glUniform2f(p.u("uFogRange"), l.range[0], l.range[1])
        GLES20.glUniform3f(p.u("uSky"), l.sky[0], l.sky[1], l.sky[2])
        GLES20.glUniformMatrix4fv(p.u("uShadow"), 1, false, shadow, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTexture)
        GLES20.glUniform1i(p.u("uShadowMap"), 1)
        GLES20.glUniform1f(p.u("uGrain"), grain)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(p.u("uTexture"), 0)
        setGrade(p, d)
        // the nearest lamps win; phones can't do all of them at once
        val near = fx.lights.mapNotNull { x -> parts[x.part]?.let { x to it.world(x.at) } }
            .sortedBy { far(it.second[0].toDouble(), it.second[1].toDouble(), it.second[2].toDouble(), floatArrayOf(camera.targetX, camera.targetY, camera.targetZ)) }.take(LIGHTS)
        val at = FloatArray(LIGHTS * 4); val color = FloatArray(LIGHTS * 4); val dir = FloatArray(LIGHTS * 4)
        for ((i, e) in near.withIndex()) {
            val (x, pos) = e
            val spot = x.angle < 359
            val way = parts.getValue(x.part).turn(x.dir)
            for (k in 0..2) { at[i * 4 + k] = pos[k]; color[i * 4 + k] = x.color[k] * x.brightness; dir[i * 4 + k] = way[k] }
            at[i * 4 + 3] = x.range
            dir[i * 4 + 3] = if (spot) kotlin.math.cos(Math.toRadians(x.angle / 2.0)).toFloat() else -2f
        }
        GLES20.glUniform4fv(p.u("uLightAt"), LIGHTS, at, 0)
        GLES20.glUniform4fv(p.u("uLightColor"), LIGHTS, color, 0)
        GLES20.glUniform4fv(p.u("uLightDir"), LIGHTS, dir, 0)
    }

    private fun drawSky(cam: FloatArray, d: Daylight, l: Light) {
        val p = skyProgram
        GLES20.glUseProgram(p.id)
        GLES20.glDepthMask(false)
        val tall = kotlin.math.tan(Math.toRadians(camera.fov / 2.0)).toFloat()
        val wide = tall * width / height
        GLES20.glUniform3f(p.u("uRight"), cam[3] * wide, cam[6] * wide, cam[9] * wide)
        GLES20.glUniform3f(p.u("uUp"), cam[4] * tall, cam[7] * tall, cam[10] * tall)
        GLES20.glUniform3f(p.u("uBack"), cam[5], cam[8], cam[11])
        GLES20.glUniform3f(p.u("uSky"), l.sky[0], l.sky[1], l.sky[2])
        GLES20.glUniform3f(p.u("uFog"), l.fog[0], l.fog[1], l.fog[2])
        GLES20.glUniform3f(p.u("uSun"), d.sun[0], d.sun[1], d.sun[2])
        val up = (d.sun[1] * 8 + 1).coerceIn(0f, 1f)
        GLES20.glUniform3f(p.u("uSunColor"), up, up * 0.93f, up * 0.75f)
        GLES20.glUniform1f(p.u("uNight"), l.night)
        GLES20.glUniform1f(p.u("uHaze"), l.haze)
        setGrade(p, d)
        plain(screenQuad)
        GLES20.glDepthMask(true)
    }

    private fun drawShadows(parts: List<Part>, sun: FloatArray, cam: FloatArray) {
        // cover what's in front of the camera, finer when it is close
        val reach = (camera.distance * 1.3f).coerceIn(45f, 220f)
        val c = if (camera.script == null) floatArrayOf(camera.targetX, camera.targetY, camera.targetZ)
        else FloatArray(3) { cam[it] - cam[5 + it * 3] * 30 }
        val v = FloatArray(16)
        val p = FloatArray(16)
        Matrix.setLookAtM(v, 0, c[0] + sun[0] * 400, c[1] + sun[1] * 400, c[2] + sun[2] * 400, c[0], c[1], c[2], 0f, if (abs(sun[1]) > 0.99f) 0f else 1f, if (abs(sun[1]) > 0.99f) 1f else 0f)
        // whole steps of a shadow pixel, so edges don't crawl when the camera moves
        val step = 2 * reach / SHADOW
        grain = step
        v[12] = Math.floor((v[12] / step).toDouble()).toFloat() * step + step / 2
        v[13] = Math.floor((v[13] / step).toDouble()).toFloat() * step + step / 2
        Matrix.orthoM(p, 0, -reach, reach, -reach, reach, 1f, 900f)
        Matrix.multiplyMM(shadow, 0, p, 0, v, 0)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFrame)
        GLES20.glViewport(0, 0, SHADOW, SHADOW)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        begin(depth, shadow)
        val fx = scene.stage.effects
        for (q in parts) if (q.transparency < 0.5f && q.size[0] < 400) drawPart(depth, q, fx)
        for (t in terrain.values) terrainBuffer(depth, t)
    }

    // Parts ---------------------------------------------------------------------------------

    private fun begin(p: Program, vp: FloatArray) {
        GLES20.glUseProgram(p.id)
        GLES20.glUniformMatrix4fv(p.u("uViewProj"), 1, false, vp, 0)
        if (p === solid) GLES20.glUniform1f(p.u("uTextured"), 0f)
    }

    private fun place(p: Part, offset: FloatArray? = null) {
        val at = if (offset == null) null else p.world(offset)
        Matrix.setIdentityM(model, 0)
        for (r in 0..2) for (c in 0..2) model[c * 4 + r] = p.rot[r * 3 + c].toFloat()
        for (k in 0..2) model[12 + k] = at?.get(k) ?: p.pos[k].toFloat()
    }

    private fun drawPart(g: Program, p: Part, fx: Effects, grow: Float = 0f) {
        val m = fx.meshes[p.id]
        var shape = p.shape
        val size = FloatArray(3) { p.size[it].toFloat() }
        var buffer: Buffer? = null
        var texture: Int? = null
        if (m != null) {
            when (m.kind) {
                "FileMesh", "MeshPart" -> mesh(m.mesh)?.let { (b, box) ->
                    buffer = b
                    if (m.kind == "MeshPart") {
                        // a MeshPart's Size is the size of the whole mesh
                        for (k in 0..2) size[k] = size[k] / max(box[3 + k] - box[k], 1e-4f)
                    } else {
                        for (k in 0..2) size[k] = m.scale[k]
                    }
                }
                "Sphere" -> shape = SPHERE_MESH
                "Head" -> shape = HEAD
                "Cylinder" -> shape = Shape.CYLINDER
                "Wedge" -> shape = Shape.WEDGE
                "Brick" -> shape = Shape.BLOCK
            }
            if (buffer == null) for (k in 0..2) size[k] *= m.scale[k]
            texture = m.texture.takeIf { it.isNotEmpty() }?.let { texture(it) }
        } else if (p.isCharacter && p.head) {
            shape = HEAD
            size[0] = 1.25f; size[1] = 1.25f; size[2] = 1.25f
        }
        if (shape == Shape.BALL) {
            val s = min(size[0], min(size[1], size[2])); size.fill(s)
        } else if (shape == Shape.CYLINDER && m == null) {
            val d = min(size[1], size[2]); size[1] = d; size[2] = d
        }
        if (grow > 0) for (k in 0..2) size[k] = if (buffer != null) size[k] * (1 + grow / 4) else size[k] + grow * 2
        place(p, m?.offset)
        GLES20.glUniformMatrix4fv(g.u("uModel"), 1, false, model, 0)
        GLES20.glUniform3f(g.u("uSize"), max(size[0], 1e-3f), max(size[1], 1e-3f), max(size[2], 1e-3f))
        if (g === solid && grow == 0f) {
            val tint = m?.tint
            val own = if (texture != null) floatArrayOf(1f, 1f, 1f) else p.color
            GLES20.glUniform3f(g.u("uColor"), own[0] * (tint?.get(0) ?: 1f), own[1] * (tint?.get(1) ?: 1f), own[2] * (tint?.get(2) ?: 1f))
            GLES20.glUniform1f(g.u("uAlpha"), 1f - p.transparency)
            GLES20.glUniform1f(g.u("uKind"), if (texture != null) 0f else kind(p))
            GLES20.glUniform1f(g.u("uShine"), p.reflectance)
            GLES20.glUniform1f(g.u("uTextured"), if (texture != null) 1f else 0f)
            if (texture != null) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        }
        solidBuffer(buffer ?: shapes[if (shape == SPHERE_MESH) Shape.BALL else shape] ?: shapes.getValue(Shape.BLOCK))
        if (p.isCharacter && p.head && g === solid && grow == 0f) face(p)
    }

    /** Which pattern of the shader suits an Enum.Material. */
    private fun kind(p: Part): Float = when (p.material) {
        288 -> 20f                                             // Neon
        512, 528, 2308 -> 2f                                   // Wood, WoodPlanks, RoofShingles
        848, 2307, 2306 -> 3f                                  // Brick, ClayRoofTiles, CeramicTiles
        1280, 1284, 1296, 1328, 1344, 1360, 1376, 1392 -> 4f   // Grass, sand, snow, mud, ground...
        1040, 1072, 1088, 1584 -> 5f                           // Metals, ForceField
        1056 -> 6f                                             // DiamondPlate
        788, 800, 804, 816, 820, 832, 836, 896, 912, 2310 -> 7f // Stone and concrete
        864, 880 -> 8f                                         // Pebble, Cobblestone
        784, 1536, 1552, 1568 -> 9f                            // Marble, Ice, Glacier, Glass
        1312, 2305 -> 10f                                      // Fabric, Carpet
        else -> if (p.size[0] > 60 && p.size[2] > 60) 1f else 0f
    }

    private fun face(p: Part) {
        val tex = textures.getOrPut("face") {
            pixels(64, 64, IntArray(64 * 64) { i ->
                val x = i % 64 - 31.5f
                val y = i / 64 - 31.5f
                val eye = (abs(x) - 10) * (abs(x) - 10) / 9 + (y + 6) * (y + 6) / 36
                val r = sqrt(x * x + (y - 1) * (y - 1))
                val mouth = abs(r - 15) < 1.6f && y > 8
                if (eye < 1 || mouth) 0xFF151515.toInt() else 0
            })
        }
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        // wrapped a little around the front of the head
        val n = 6
        val out = ArrayList<Float>()
        fun corner(i: Int, bottom: Boolean) {
            val a = (i / n.toFloat() - 0.5f) * 1.5f
            val x = -kotlin.math.sin(a) * 0.762f
            val z = -kotlin.math.cos(a) * 0.762f
            out += listOf(x, if (bottom) -0.5f else 0.5f, z, x, 0f, z, i / n.toFloat(), if (bottom) 1f else 0f)
        }
        for (i in 0 until n) { corner(i, false); corner(i, true); corner(i + 1, true); corner(i, false); corner(i + 1, true); corner(i + 1, false) }
        val b = shapes.getOrPut(FACE) { upload(out.toFloatArray()) }
        GLES20.glUniform3f(solid.u("uSize"), 1f, 1f, 1f)
        GLES20.glUniform3f(solid.u("uColor"), 1f, 1f, 1f)
        GLES20.glUniform1f(solid.u("uAlpha"), 1f)
        GLES20.glUniform1f(solid.u("uKind"), 0f)
        GLES20.glUniform1f(solid.u("uTextured"), 1f)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        solidBuffer(b)
        GLES20.glUniform1f(solid.u("uTextured"), 0f)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun solidBuffer(b: Buffer) {
        GLES20.glDisableVertexAttribArray(COLOR)
        GLES20.glVertexAttrib4f(COLOR, 1f, 1f, 1f, 1f)
        plain(b)
    }

    private fun plain(b: Buffer) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b.id)
        attribute(POS, 3, 32, 0)
        attribute(NORMAL, 3, 32, 12)
        attribute(UV, 2, 32, 24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, b.count)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun attribute(at: Int, n: Int, stride: Int, offset: Int) {
        GLES20.glEnableVertexAttribArray(at)
        GLES20.glVertexAttribPointer(at, n, GLES20.GL_FLOAT, false, stride, offset)
    }

    private fun mesh(address: String): Pair<Buffer, FloatArray>? = meshes[address] ?: run {
        val m = assets?.mesh(address) ?: return null
        if (m.corners.isEmpty()) return null
        // centred, the way MeshParts are
        val c = m.corners.copyOf()
        (upload(c) to (m.min + m.max)).also { meshes[address] = it }
    }

    // Terrain -------------------------------------------------------------------------------

    private fun loadTerrain() {
        val (version, chunks) = scene.terrain(terrainVersion) ?: return
        terrainVersion = version
        for ((id, data) in chunks) {
            terrain.remove(id)?.let { GLES20.glDeleteBuffers(1, intArrayOf(it.id), 0) }
            if (data.isNotEmpty()) terrain[id] = upload(data, 10)
        }
    }

    private fun drawTerrain(water: Boolean) {
        if (terrain.isEmpty()) return
        val g = solid
        GLES20.glUniform1f(g.u("uAlpha"), 1f)
        GLES20.glUniform3f(g.u("uColor"), 1f, 1f, 1f)
        GLES20.glUniform1f(g.u("uKind"), if (water) 9f else 4f)
        GLES20.glUniform1f(g.u("uShine"), 0f)
        GLES20.glUniform1f(g.u("uTextured"), 0f)
        GLES20.glUniform1f(g.u("uPass"), if (water) 2f else 1f)
        for (t in terrain.values) terrainBuffer(g, t)
        GLES20.glUniform1f(g.u("uPass"), 0f)
    }

    private fun terrainBuffer(g: Program, b: Buffer) {
        Matrix.setIdentityM(model, 0)
        GLES20.glUniformMatrix4fv(g.u("uModel"), 1, false, model, 0)
        GLES20.glUniform3f(g.u("uSize"), 1f, 1f, 1f)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b.id)
        attribute(POS, 3, 40, 0)
        attribute(NORMAL, 3, 40, 12)
        attribute(COLOR, 4, 40, 24)
        GLES20.glDisableVertexAttribArray(UV)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, b.count)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    // Decals, highlights --------------------------------------------------------------------

    private fun drawPictures(fx: Effects, parts: Map<Int, Part>) {
        for (d in fx.pictures) {
            val p = parts[d.part] ?: continue
            if (d.fade >= 1) continue
            val tex = texture(d.image) ?: continue
            val h = FloatArray(3) { p.size[it].toFloat() / 2 + 0.01f }
            val (o, r, dn) = side(d.face, h)
            val w = 2 * r.maxOf { abs(it) }
            val t = 2 * dn.maxOf { abs(it) }
            val u = if (d.tileU > 0) w / d.tileU else 1f
            val v = if (d.tileV > 0) t / d.tileV else 1f
            val n = FloatArray(3) { o[it] }
            fun c(a: Float, b: Float) = listOf(o[0] + r[0] * a + dn[0] * b, o[1] + r[1] * a + dn[1] * b, o[2] + r[2] * a + dn[2] * b, n[0], n[1], n[2], (a + 1) / 2 * u, (b + 1) / 2 * v)
            val quad = (c(-1f, -1f) + c(-1f, 1f) + c(1f, 1f) + c(-1f, -1f) + c(1f, 1f) + c(1f, -1f)).toFloatArray()
            place(p)
            val g = solid
            GLES20.glUniformMatrix4fv(g.u("uModel"), 1, false, model, 0)
            GLES20.glUniform3f(g.u("uSize"), 1f, 1f, 1f)
            GLES20.glUniform3f(g.u("uColor"), d.color[0], d.color[1], d.color[2])
            GLES20.glUniform1f(g.u("uAlpha"), 1 - d.fade)
            GLES20.glUniform1f(g.u("uKind"), 0f)
            GLES20.glUniform1f(g.u("uShine"), 0f)
            GLES20.glUniform1f(g.u("uTextured"), 1f)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            val b = floats(quad.size).apply { put(quad); position(0) }
            GLES20.glDisableVertexAttribArray(COLOR)
            GLES20.glVertexAttrib4f(COLOR, 1f, 1f, 1f, 1f)
            client(POS, 3, 32, b, 0); client(NORMAL, 3, 32, b, 3); client(UV, 2, 32, b, 6)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        }
        GLES20.glUniform1f(solid.u("uTextured"), 0f)
    }

    /** Middle of a side, half its width to the right, half its height down. */
    private fun side(face: Int, h: FloatArray): Triple<FloatArray, FloatArray, FloatArray> = when (face) {
        0 -> Triple(floatArrayOf(h[0], 0f, 0f), floatArrayOf(0f, 0f, -h[2]), floatArrayOf(0f, -h[1], 0f))
        1 -> Triple(floatArrayOf(0f, h[1], 0f), floatArrayOf(h[0], 0f, 0f), floatArrayOf(0f, 0f, h[2]))
        2 -> Triple(floatArrayOf(0f, 0f, h[2]), floatArrayOf(h[0], 0f, 0f), floatArrayOf(0f, -h[1], 0f))
        3 -> Triple(floatArrayOf(-h[0], 0f, 0f), floatArrayOf(0f, 0f, h[2]), floatArrayOf(0f, -h[1], 0f))
        4 -> Triple(floatArrayOf(0f, -h[1], 0f), floatArrayOf(h[0], 0f, 0f), floatArrayOf(0f, 0f, -h[2]))
        else -> Triple(floatArrayOf(0f, 0f, -h[2]), floatArrayOf(-h[0], 0f, 0f), floatArrayOf(0f, -h[1], 0f))
    }

    private fun drawGlows(fx: Effects, parts: Map<Int, Part>) {
        if (fx.glows.isEmpty()) return
        val g = solid
        GLES20.glEnable(GLES20.GL_STENCIL_TEST)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        for (h in fx.glows) {
            val own = h.parts.mapNotNull { parts[it] }
            GLES20.glClear(GLES20.GL_STENCIL_BUFFER_BIT)
            fun pass(color: FloatArray, fade: Float, grow: Float) {
                GLES20.glUniform3f(g.u("uColor"), color[0] / 1.25f, color[1] / 1.25f, color[2] / 1.25f)
                GLES20.glUniform1f(g.u("uAlpha"), 1 - fade)
                GLES20.glUniform1f(g.u("uKind"), 20f)
                GLES20.glUniform1f(g.u("uTextured"), 0f)
                for (p in own) drawPart(g, p, fx, grow)
            }
            // the shape itself first, once per pixel, then a slightly bigger one around it
            GLES20.glStencilFunc(GLES20.GL_NOTEQUAL, 1, 0xff)
            GLES20.glStencilOp(GLES20.GL_KEEP, GLES20.GL_KEEP, GLES20.GL_REPLACE)
            pass(h.fill, h.fillFade, 0.001f)
            if (h.outlineFade < 1) pass(h.outline, h.outlineFade, 0.09f)
        }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_STENCIL_TEST)
    }

    // Particles, beams, trails ---------------------------------------------------------------

    private fun corner(x: Float, y: Float, z: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float) {
        if (batched + 9 > batch.size) { batch = batch.copyOf(batch.size * 2); batchBuffer = floats(batch.size) }
        val i = batched
        batch[i] = x; batch[i + 1] = y; batch[i + 2] = z; batch[i + 3] = u; batch[i + 4] = v
        batch[i + 5] = r; batch[i + 6] = g; batch[i + 7] = b; batch[i + 8] = a
        batched += 9
    }

    private fun flush(texture: Int) {
        if (batched == 0) return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        batchBuffer.position(0)
        batchBuffer.put(batch, 0, batched)
        client(POS, 3, 36, batchBuffer, 0)
        client(UV, 2, 36, batchBuffer, 3)
        client(COLOR, 4, 36, batchBuffer, 5)
        GLES20.glDisableVertexAttribArray(NORMAL)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, batched / 9)
        batched = 0
    }

    private fun client(at: Int, n: Int, stride: Int, b: FloatBuffer, from: Int) {
        b.position(from)
        GLES20.glEnableVertexAttribArray(at)
        GLES20.glVertexAttribPointer(at, n, GLES20.GL_FLOAT, false, stride, b)
    }

    private fun drawEffects(fx: Effects, parts: Map<Int, Part>, cam: FloatArray) = scene.stage.read { particles, trails, blasts ->
        for ((id, list) in particles) {
            val e = fx.emitters[id] ?: continue
            val tex = textures[e.look] ?: texture(e.look) ?: textures.getValue("sparkle")
            for (p in list.sortedByDescending { far(it.x[0].toDouble(), it.x[1].toDouble(), it.x[2].toDouble(), cam) }) {
                val t = p.age / p.life
                val s = (e.size.at(t) + p.wide * e.size.at(t, 2)) / 2
                val a = (1 - e.fade.at(t)).coerceIn(0f, 1f)
                if (s <= 0 || a <= 0) continue
                billboard(p.x, s, p.angle, cam, e.color.at(t, 1) * a, e.color.at(t, 2) * a, e.color.at(t, 3) * a, a * (1 - e.glow))
            }
            flush(tex)
        }
        for ((id, r) in fx.ribbons) {
            if (r.trail) trail(r, trails[id] ?: continue) else beam(r, parts, cam)
        }
        flush(white)
        for (b in blasts) {
            val t = b.age / 0.9f
            for (i in 0 until 14) {
                val a = i * 2.4f
                val h = (i % 5) / 4f - 0.4f
                val out = b.radius * 0.55f * sqrt(t) * (0.4f + 0.6f * ((i * 7) % 10) / 10f)
                val at = floatArrayOf(b.at[0] + kotlin.math.cos(a) * out, b.at[1] + h * out + t * 2, b.at[2] + kotlin.math.sin(a) * out)
                val f = (1 - t) * (1 - t)
                billboard(at, b.radius * (0.25f + 0.25f * t), a, cam, f, f * (0.75f - 0.5f * t), f * 0.25f * (1 - t), f * 0.35f)
            }
        }
        flush(textures.getValue("fire"))
    }

    private fun billboard(p: FloatArray, s: Float, angle: Float, cam: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        val c = kotlin.math.cos(angle) * s
        val n = kotlin.math.sin(angle) * s
        fun at(u: Float, v: Float) {
            val x = u * c - v * n
            val y = u * n + v * c
            corner(p[0] + cam[3] * x + cam[4] * y, p[1] + cam[6] * x + cam[7] * y, p[2] + cam[9] * x + cam[10] * y, (u + 1) / 2, (1 - v) / 2, r, g, b, a)
        }
        at(-1f, -1f); at(1f, -1f); at(1f, 1f); at(-1f, -1f); at(1f, 1f); at(-1f, 1f)
    }

    private fun trail(r: Ribbon, points: Collection<FloatArray>) {
        var last: FloatArray? = null
        for (p in points) {
            last?.let { l -> strip(l.copyOfRange(0, 3), l.copyOfRange(3, 6), p.copyOfRange(0, 3), p.copyOfRange(3, 6), r, l[6] / r.lifetime, p[6] / r.lifetime) }
            last = p
        }
    }

    private fun strip(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, r: Ribbon, t0: Float, t1: Float) {
        fun put(p: FloatArray, t: Float) {
            val a1 = (1 - r.fade.at(t)).coerceIn(0f, 1f)
            corner(p[0], p[1], p[2], 0.5f, 0.5f, r.color.at(t, 1) * a1, r.color.at(t, 2) * a1, r.color.at(t, 3) * a1, a1 * (1 - r.glow))
        }
        put(a, t0); put(b, t0); put(d, t1); put(a, t0); put(d, t1); put(c, t1)
    }

    private fun beam(r: Ribbon, parts: Map<Int, Part>, cam: FloatArray) {
        val p0 = parts[r.part0] ?: return
        val p1 = parts[r.part1] ?: return
        val a = p0.world(r.at0)
        val d = p1.world(r.at1)
        // the curve leaves along each attachment's right side
        val x0 = p0.turn(floatArrayOf(r.at0[3], r.at0[6], r.at0[9]))
        val x1 = p1.turn(floatArrayOf(r.at1[3], r.at1[6], r.at1[9]))
        val b = FloatArray(3) { a[it] + x0[it] * r.curve0 }
        val c = FloatArray(3) { d[it] - x1[it] * r.curve1 }
        fun point(t: Float) = FloatArray(3) { val s = 1 - t; s * s * s * a[it] + 3 * s * s * t * b[it] + 3 * s * t * t * c[it] + t * t * t * d[it] }
        var left: FloatArray? = null
        var right: FloatArray? = null
        for (i in 0..r.segments) {
            val t = i / r.segments.toFloat()
            val p = point(t)
            val q = point(min(t + 0.01f, 1f))
            val o = point(max(t - 0.01f, 0f))
            val along = FloatArray(3) { q[it] - o[it] }
            val to = if (r.faceCamera) FloatArray(3) { cam[it] - p[it] } else FloatArray(3) { p0.turn(floatArrayOf(r.at0[4], r.at0[7], r.at0[10]))[it] }
            val w = if (r.faceCamera) cross(along, to) else cross(along, cross(to, along))
            val l = sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]).coerceAtLeast(1e-6f)
            val half = (r.width0 + (r.width1 - r.width0) * t) / 2 / l
            val nl = FloatArray(3) { p[it] - w[it] * half }
            val nr = FloatArray(3) { p[it] + w[it] * half }
            val pl = left
            val pr = right
            if (pl != null && pr != null) strip(pl, pr, nl, nr, r, t - 1f / r.segments, t)
            left = nl; right = nr
        }
    }

    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    // Signs ---------------------------------------------------------------------------------

    private fun drawSigns(parts: Map<Int, Part>, cam: FloatArray) {
        val list = panels
        val gone = signs.keys - list.mapTo(HashSet()) { it.id }
        for (id in gone) GLES20.glDeleteTextures(1, intArrayOf(signs.remove(id)!!.texture), 0)
        val ready = list.mapNotNull { p -> parts[p.part]?.let { part -> panelPlace(p, part, cam, camera.fov, height / density)?.let { p to it } } }
        for ((p, at) in ready.sortedByDescending { it.second.distance }) {
            val version = assets?.version ?: 0
            var sign = signs[p.id]
            if (sign == null || sign.source != p.source || sign.assets != version) {
                val scale = min(density.coerceAtMost(2.5f), 1024 / max(p.width, p.height))
                val bmp = Bitmap.createBitmap(max(1, (p.width * scale).toInt()), max(1, (p.height * scale).toInt()), Bitmap.Config.ARGB_8888)
                Canvas(bmp).apply { scale(scale, scale); painter.draw(this, p.items) }
                val tex = sign?.texture ?: newTexture()
                fill(tex, bmp)
                bmp.recycle()
                sign = Sign(tex, p.source, version).also { signs[p.id] = it }
            }
            val c = at.corner
            if (!p.billboard) {
                // lift it off the surface a little
                val n = cross(at.down, at.right)
                val l = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]).coerceAtLeast(1e-6f)
                val front = (0..2).sumOf { ((cam[it] - c[it]) * n[it]).toDouble() }
                if (front <= 0) continue
                for (k in 0..2) c[k] += n[k] / l * 0.03f
            }
            fun put(u: Float, v: Float) = corner(c[0] + at.right[0] * u + at.down[0] * v, c[1] + at.right[1] * u + at.down[1] * v, c[2] + at.right[2] * u + at.down[2] * v, u, v, 1f, 1f, 1f, 1f)
            put(0f, 0f); put(0f, 1f); put(1f, 1f); put(0f, 0f); put(1f, 1f); put(1f, 0f)
            if (p.onTop) GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            flush(sign.texture)
            if (p.onTop) GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        }
    }

    // OpenGL housekeeping -------------------------------------------------------------------

    private fun texture(address: String): Int? {
        textures[address]?.let { return it }
        val bmp = assets?.picture(address) ?: return null
        val t = newTexture()
        fill(t, bmp, repeat = Integer.bitCount(bmp.width) == 1 && Integer.bitCount(bmp.height) == 1)
        textures[address] = t
        return t
    }

    private fun newTexture() = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]

    private fun fill(t: Int, bmp: Bitmap, repeat: Boolean = false) {
        // straight from the bitmap, whose colours are already multiplied by their alpha
        val b = ByteBuffer.allocateDirect(bmp.width * bmp.height * 4).order(ByteOrder.nativeOrder())
        bmp.copyPixelsToBuffer(b)
        b.position(0)
        load(t, bmp.width, bmp.height, b, repeat)
    }

    private fun load(t: Int, w: Int, h: Int, b: ByteBuffer, repeat: Boolean) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (repeat) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b)
        if (repeat) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
    }

    private fun pixels(w: Int, h: Int, argb: IntArray): Int {
        val b = ByteBuffer.allocateDirect(w * h * 4)
        for (c in argb) { b.put((c shr 16).toByte()); b.put((c shr 8).toByte()); b.put(c.toByte()); b.put((c ushr 24).toByte()) }
        b.position(0)
        return newTexture().also { load(it, w, h, b, false) }
    }

    private fun glowTexture(f: (Float, Float) -> Float) = pixels(64, 64, IntArray(64 * 64) { i ->
        val v = (f((i % 64 + 0.5f) / 32 - 1, (i / 64 + 0.5f) / 32 - 1).coerceIn(0f, 1f) * 255).toInt()
        (v shl 24) or (v shl 16) or (v shl 8) or v
    })

    private fun makeShadowMap() {
        shadowTexture = newTexture()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTexture)
        for (k in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_NEAREST)
        for (k in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, SHADOW, SHADOW, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        val id = IntArray(1)
        GLES20.glGenRenderbuffers(1, id, 0)
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, id[0])
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, SHADOW, SHADOW)
        val frame = IntArray(1)
        GLES20.glGenFramebuffers(1, frame, 0)
        shadowFrame = frame[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFrame)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, shadowTexture, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, id[0])
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private fun upload(data: FloatArray, perCorner: Int = 8): Buffer {
        val id = IntArray(1)
        GLES20.glGenBuffers(1, id, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, floats(data.size).apply { put(data); position(0) }, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return Buffer(id[0], data.size / perCorner)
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

    private fun link(vs: String, fs: String): Program {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        for ((i, name) in listOf("aPos", "aNormal", "aUV", "aColor").withIndex()) GLES20.glBindAttribLocation(p, i, name)
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(p) }
        return Program(p)
    }

    private companion object {
        const val HEAD = 100
        const val SPHERE_MESH = 101
        const val FACE = 102
        const val POS = 0
        const val NORMAL = 1
        const val UV = 2
        const val COLOR = 3
    }
}
