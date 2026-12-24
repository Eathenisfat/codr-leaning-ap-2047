package com.codr.app.workspace

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class MeshBuilder {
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

    /** 8 numbers a corner; parts take their texture places from the picture shader, so those stay 0. */
    fun build() = FloatArray(p.size / 3 * 8).also { out ->
        for (i in 0 until p.size / 3) for (k in 0..2) { out[i * 8 + k] = p[i * 3 + k]; out[i * 8 + 3 + k] = n[i * 3 + k] }
    }
}

internal fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)

internal fun cube(): FloatArray = MeshBuilder().apply {
    val h = 0.5f
    quad(v(-h, -h, h), v(h, -h, h), v(h, h, h), v(-h, h, h))      // front +z
    quad(v(h, -h, -h), v(-h, -h, -h), v(-h, h, -h), v(h, h, -h))  // back
    quad(v(h, -h, h), v(h, -h, -h), v(h, h, -h), v(h, h, h))      // right
    quad(v(-h, -h, -h), v(-h, -h, h), v(-h, h, h), v(-h, h, -h))  // left
    quad(v(-h, h, h), v(h, h, h), v(h, h, -h), v(-h, h, -h))      // top
    quad(v(-h, -h, -h), v(h, -h, -h), v(h, -h, h), v(-h, -h, h))  // bottom
}.build()

// Roblox wedge: tall at the back (+Z), sloping down to the front (-Z).
internal fun wedge(): FloatArray = MeshBuilder().apply {
    val h = 0.5f
    tri(v(h, -h, h), v(h, -h, -h), v(h, h, h))                  // right
    tri(v(-h, -h, -h), v(-h, -h, h), v(-h, h, h))               // left
    quad(v(h, -h, h), v(h, h, h), v(-h, h, h), v(-h, -h, h))    // back
    quad(v(-h, -h, -h), v(h, -h, -h), v(h, -h, h), v(-h, -h, h)) // bottom
    quad(v(-h, -h, -h), v(-h, h, h), v(h, h, h), v(h, -h, -h))  // slope
}.build()

internal fun sphere(stacks: Int = 16, slices: Int = 24): FloatArray = MeshBuilder().apply {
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

internal fun MeshBuilder.replaceNormals(ns: List<FloatArray>) {
    val start = n.size - 9
    for (k in 0..2) for (c in 0..2) n[start + k * 3 + c] = ns[k][c]
}

// Roblox cylinders lie along the X axis.
internal fun cylinder(slices: Int = 28): FloatArray = MeshBuilder().apply {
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

// Roblox corner wedge: the tall corner is at the right (+X), front (-Z).
internal fun cornerWedge(): FloatArray = MeshBuilder().apply {
    val h = 0.5f
    val top = v(h, h, -h)
    quad(v(-h, -h, -h), v(h, -h, -h), v(h, -h, h), v(-h, -h, h))
    tri(v(h, -h, h), v(h, -h, -h), top)
    tri(v(h, -h, -h), v(-h, -h, -h), top)
    tri(v(-h, -h, h), v(h, -h, h), top)
    tri(v(-h, -h, -h), v(-h, -h, h), top)
}.build()

/** The rounded head of a classic character. */
internal fun head(slices: Int = 24): FloatArray = MeshBuilder().apply {
    // half-outline from the bottom up: radius, height, and which way it faces
    val line = ArrayList<FloatArray>()
    for (i in 0..5) { val a = PI / 2 * i / 5; line += floatArrayOf((0.38 + 0.22 * sin(a)).toFloat(), (-0.38 - 0.12 * cos(a)).toFloat(), sin(a).toFloat(), -cos(a).toFloat()) }
    for (i in 0..5) { val a = PI / 2 * i / 5; line += floatArrayOf((0.38 + 0.22 * cos(a)).toFloat(), (0.38 + 0.12 * sin(a)).toFloat(), cos(a).toFloat(), sin(a).toFloat()) }
    for (i in 0 until line.size - 1) for (j in 0 until slices) {
        fun p(l: FloatArray, k: Int): Pair<FloatArray, FloatArray> {
            val t = 2 * PI * k / slices
            return v(l[0] * cos(t).toFloat(), l[1], l[0] * sin(t).toFloat()) to v(l[2] * cos(t).toFloat(), l[3], l[2] * sin(t).toFloat())
        }
        val a = p(line[i], j); val b = p(line[i + 1], j); val c = p(line[i + 1], j + 1); val d = p(line[i], j + 1)
        tri(a.first, b.first, c.first); replaceNormals(listOf(a.second, b.second, c.second))
        tri(a.first, c.first, d.first); replaceNormals(listOf(a.second, c.second, d.second))
    }
    for (j in 0 until slices) for (y in listOf(-0.5f, 0.5f)) {
        val a = 2 * PI * j / slices; val b = 2 * PI * (j + 1) / slices
        tri(v(0f, y, 0f), v(0.38f * cos(a).toFloat(), y, 0.38f * sin(a).toFloat()), v(0.38f * cos(b).toFloat(), y, 0.38f * sin(b).toFloat()), v(0f, y * 2, 0f))
    }
}.build()
