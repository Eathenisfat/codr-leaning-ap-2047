package com.codr.app.roblox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/** Triangles ready to draw: 8 numbers a corner (position, normal, texture place). */
class MeshData(val corners: FloatArray) {
    val min = FloatArray(3) { k -> (0 until corners.size / 8).minOfOrNull { corners[it * 8 + k] } ?: 0f }
    val max = FloatArray(3) { k -> (0 until corners.size / 8).maxOfOrNull { corners[it * 8 + k] } ?: 0f }
}

/**
 * Reads Roblox's own mesh files, versions 1 to 5. The layout comes from the MIT licensed
 * rbx_mesh crate. Versions 6 and 7 are packed differently and aren't supported.
 */
object MeshFile {
    fun parse(data: ByteArray): MeshData? = try {
        val header = String(data, 0, minOf(12, data.size), Charsets.US_ASCII)
        when {
            header.startsWith("version 1.") -> text(String(data, Charsets.US_ASCII), if (header.endsWith("1.00")) 0.5f else 1f)
            header.startsWith("version 2.") || header.startsWith("version 3.") ||
                header.startsWith("version 4.") || header.startsWith("version 5.") -> binary(data, header[8] - '0')
            else -> null
        }
    } catch (e: RuntimeException) {
        null // cut short or damaged
    }

    private fun text(s: String, scale: Float): MeshData? {
        val body = s.split('\n', limit = 3).getOrNull(2) ?: return null
        val n = Regex("-?[0-9.]+(?:[eE][-+]?[0-9]+)?").findAll(body).map { it.value.toFloat() }.toList()
        val count = n.size / 9
        val out = FloatArray(count * 8)
        for (i in 0 until count) {
            for (k in 0..2) { out[i * 8 + k] = n[i * 9 + k] * scale; out[i * 8 + 3 + k] = n[i * 9 + 3 + k] }
            out[i * 8 + 6] = n[i * 9 + 6]
            out[i * 8 + 7] = 1 - n[i * 9 + 7]
        }
        return MeshData(out)
    }

    private fun binary(data: ByteArray, version: Int): MeshData {
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        b.position(13)
        val start = 13 + b.short.toInt()
        var stride = 40
        var lods = 0
        var bones = 0
        val vertices: Int
        val faces: Int
        if (version <= 3) {
            stride = b.get().toInt()
            b.get()
            if (version == 3) { b.short; lods = b.short.toInt() }
            vertices = b.int
            faces = b.int
        } else {
            b.short
            vertices = b.int
            faces = b.int
            lods = b.short.toInt()
            bones = b.short.toInt()
        }
        val faceStart = start + vertices * stride + if (bones > 0) vertices * 8 else 0
        // only the most detailed version; the others follow it
        var used = faces
        if (lods >= 2) {
            val second = b.getInt(faceStart + faces * 12 + 4)
            if (second in 1..faces) used = second
        }
        require(used in 0..2_000_000)
        val out = FloatArray(used * 24)
        for (i in 0 until used * 3) {
            val at = start + b.getInt(faceStart + i * 4) * stride
            for (k in 0..7) out[i * 8 + k] = b.getFloat(at + k * 4)
        }
        return MeshData(out)
    }
}

/** Downloads pictures, meshes and sounds from Roblox with the user's own Open Cloud key, and keeps them. */
class RobloxAssets(private val dir: File, private val key: () -> String) {
    private val worker = Executors.newFixedThreadPool(3) { r -> Thread(r, "roblox-assets").apply { isDaemon = true } }
    private val pictures = ConcurrentHashMap<String, Any>()
    private val meshes = ConcurrentHashMap<String, Any>()
    private val waiting = ConcurrentHashMap<String, Boolean>()
    /** Goes up whenever something new has arrived. */
    @Volatile var version = 0
        private set
    /** The last reason a download didn't work, in plain words. */
    @Volatile var problem: String? = null
        private set
    val hasKey: Boolean get() = key().isNotBlank()

    fun picture(address: String): Bitmap? = later(pictures, address) { f ->
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, size)
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply {
            inSampleSize = generateSequence(1) { it * 2 }.first { size.outWidth / it <= 1024 && size.outHeight / it <= 1024 }
        })
    }

    fun mesh(address: String): MeshData? = later(meshes, address) { MeshFile.parse(it.readBytes()) }

    /** Calls back on another thread, with null when it can't be had. */
    fun file(id: String, done: (File?) -> Unit) = worker.execute { done(fetch(id)) }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> later(into: ConcurrentHashMap<String, Any>, address: String, read: (File) -> T?): T? {
        val id = idOf(address) ?: return null
        into[id]?.let { return if (it === NOTHING) null else it as T }
        if (waiting.putIfAbsent(id, true) == null) {
            worker.execute {
                val v = runCatching { fetch(id)?.let(read) }.getOrNull()
                // without a key there's nothing to remember: it can be added any time
                if (v != null || hasKey) into[id] = v ?: NOTHING
                waiting.remove(id)
                if (v != null) version++
            }
        }
        return null
    }

    private fun fetch(id: String): File? {
        val f = File(dir, id)
        if (f.exists()) return f
        val k = key().trim()
        if (k.isEmpty()) return null
        return try {
            var bytes = get("https://apis.roblox.com/asset-delivery-api/v1/assetId/$id", k) ?: return null
            // the answer says where the file is; some assets come back as the file itself
            if (bytes.isNotEmpty() && bytes[0] == '{'.code.toByte()) {
                val location = JSONObject(String(bytes)).optString("location")
                if (location.isEmpty()) { problem = "Roblox didn't say where asset $id is."; return null }
                bytes = get(location, null) ?: return null
            }
            if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) bytes = GZIPInputStream(bytes.inputStream()).readBytes()
            dir.mkdirs()
            val part = File(dir, "$id.part")
            part.writeBytes(bytes)
            part.renameTo(f)
            f
        } catch (e: java.io.IOException) {
            problem = "Couldn't reach Roblox for asset $id."
            null
        }
    }

    private fun get(url: String, key: String?): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        if (key != null) c.setRequestProperty("x-api-key", key)
        try {
            if (c.responseCode !in 200..299) {
                problem = when (c.responseCode) {
                    401, 403 -> "Your Roblox key can't download that asset. It needs the legacy-asset permission, and the asset has to be yours or free to use."
                    404 -> "Roblox has no asset with that number."
                    else -> "Roblox answered ${c.responseCode} for an asset."
                }
                return null
            }
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private val NOTHING = Any()
        /** The number in "rbxassetid://123" and the web address forms. */
        fun idOf(address: String): String? =
            if (address.startsWith("rbxasset://") || address.startsWith("rbxthumb://")) null else Regex("\\d{3,}").find(address)?.value

        @Volatile private var shared: RobloxAssets? = null
        fun get(context: Context): RobloxAssets = shared ?: synchronized(this) {
            shared ?: RobloxAssets(File(context.applicationContext.cacheDir, "roblox")) {
                RobloxSettings(context.applicationContext).load().apiKey
            }.also { shared = it }
        }
    }
}
