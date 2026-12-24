package com.codr.app.workspace

import com.codr.app.run.LuauNative

/** The native physics world (world.cpp, built on Jolt Physics). Call it from one thread at a time. */
class Physics private constructor(private var handle: Long) {
    fun setPart(id: Int, fields: DoubleArray) { if (handle != 0L) setPart(handle, id, fields) }
    fun removePart(id: Int) { if (handle != 0L) removePart(handle, id) }
    fun clear() { if (handle != 0L) clear(handle) }
    fun step(dt: Double) { if (handle != 0L) step(handle, dt) }
    fun transform(id: Int): DoubleArray? = if (handle != 0L) transform(handle, id) else null
    /** id then 12 numbers (position, rotation row by row) for every part that can move. */
    fun moving(): DoubleArray = if (handle != 0L) moving(handle) else DoubleArray(0)
    fun pollTouches(): IntArray = if (handle != 0L) pollTouches(handle) else IntArray(0)
    fun command(name: String, args: DoubleArray = DoubleArray(0)): DoubleArray = if (handle != 0L) command(handle, name, args) else DoubleArray(0)
    fun terrainVersion(): Int = if (handle != 0L) terrainVersion(handle) else 0
    fun terrainChanges(since: Int): IntArray = if (handle != 0L) terrainChanges(handle, since) else IntArray(0)
    fun terrainMesh(chunk: Int): FloatArray = if (handle != 0L) terrainMesh(handle, chunk) else FloatArray(0)

    fun close() {
        if (handle != 0L) destroy(handle)
        handle = 0L
    }

    companion object {
        /** Null where the native library doesn't exist, which is only in unit tests on a computer. */
        fun open(): Physics? = if (LuauNative.available) Physics(create()) else null

        @JvmStatic private external fun create(): Long
        @JvmStatic private external fun destroy(h: Long)
        @JvmStatic private external fun setPart(h: Long, id: Int, fields: DoubleArray)
        @JvmStatic private external fun removePart(h: Long, id: Int)
        @JvmStatic private external fun clear(h: Long)
        @JvmStatic private external fun step(h: Long, dt: Double)
        @JvmStatic private external fun transform(h: Long, id: Int): DoubleArray?
        @JvmStatic private external fun moving(h: Long): DoubleArray
        @JvmStatic private external fun pollTouches(h: Long): IntArray
        @JvmStatic private external fun command(h: Long, name: String, args: DoubleArray): DoubleArray
        @JvmStatic private external fun terrainVersion(h: Long): Int
        @JvmStatic private external fun terrainChanges(h: Long, since: Int): IntArray
        @JvmStatic private external fun terrainMesh(h: Long, chunk: Int): FloatArray
    }
}
