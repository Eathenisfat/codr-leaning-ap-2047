package com.codr.app.roblox

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.codr.app.project.PropValue
import com.codr.app.workspace.Part
import com.codr.app.workspace.Shape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Writes a Roblox place file (.rbxlx, the XML format Roblox Studio can open).
 *
 * Two kinds of export:
 *  - script: your Luau script goes into ServerScriptService and builds everything when the game starts
 *  - snapshot: the parts currently in the 3D view are saved as plain parts, with no script
 */
object RbxlxWriter {
    private var nextRef = 0

    private fun ref() = "RBX" + String.format(Locale.US, "%032X", nextRef++)

    private fun whole(d: Double) = d.toLong().toString()

    private fun num(d: Double): String {
        if (!d.isFinite()) return if (d.isNaN()) "NAN" else if (d > 0) "INF" else "-INF"
        if (d == d.roundToInt().toDouble() && abs(d) < 1e9) return d.roundToInt().toString()
        return String.format(Locale.US, "%.6f", d).trimEnd('0').trimEnd('.')
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun cdata(s: String) = "<![CDATA[" + s.replace("]]>", "]]]]><![CDATA[>") + "]]>"

    private data class P(
        val className: String,
        val name: String,
        val pos: DoubleArray,
        val size: DoubleArray,
        val rot: DoubleArray,
        val r: Float, val g: Float, val b: Float,
        val transparency: Float,
        val anchored: Boolean,
        val canCollide: Boolean,
        val shape: Int?,
        val locked: Boolean = false,
    )

    private fun partXml(p: P): String {
        val color = (0xFF shl 24) or
            ((p.r * 255).roundToInt().coerceIn(0, 255) shl 16) or
            ((p.g * 255).roundToInt().coerceIn(0, 255) shl 8) or
            (p.b * 255).roundToInt().coerceIn(0, 255)
        val sb = StringBuilder()
        sb.append("<Item class=\"${p.className}\" referent=\"${ref()}\"><Properties>")
        sb.append("<string name=\"Name\">${esc(p.name)}</string>")
        sb.append("<bool name=\"Anchored\">${p.anchored}</bool>")
        sb.append("<bool name=\"CanCollide\">${p.canCollide}</bool>")
        sb.append("<bool name=\"Locked\">${p.locked}</bool>")
        sb.append("<CoordinateFrame name=\"CFrame\">")
        sb.append("<X>${num(p.pos[0])}</X><Y>${num(p.pos[1])}</Y><Z>${num(p.pos[2])}</Z>")
        val names = listOf("R00", "R01", "R02", "R10", "R11", "R12", "R20", "R21", "R22")
        for (i in 0..8) sb.append("<${names[i]}>${num(p.rot[i])}</${names[i]}>")
        sb.append("</CoordinateFrame>")
        sb.append("<Color3uint8 name=\"Color3uint8\">${color.toUInt()}</Color3uint8>")
        sb.append("<float name=\"Transparency\">${num(p.transparency.toDouble())}</float>")
        sb.append("<Vector3 name=\"size\"><X>${num(p.size[0])}</X><Y>${num(p.size[1])}</Y><Z>${num(p.size[2])}</Z></Vector3>")
        sb.append("<token name=\"TopSurface\">0</token><token name=\"BottomSurface\">0</token>")
        p.shape?.let { sb.append("<token name=\"shape\">$it</token>") }
        if (p.className == "SpawnLocation") {
            sb.append("<bool name=\"Neutral\">true</bool><int name=\"Duration\">0</int>")
        }
        sb.append("</Properties></Item>")
        return sb.toString()
    }

    private val identity = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    private fun baseplate() = P(
        "Part", "Baseplate", doubleArrayOf(0.0, -8.0, 0.0), doubleArrayOf(512.0, 16.0, 512.0), identity,
        91 / 255f, 93 / 255f, 105 / 255f, 0f, anchored = true, canCollide = true, shape = 1, locked = true,
    )

    // Out of the way of builds near the middle of the map.
    private fun spawn() = P(
        "SpawnLocation", "SpawnLocation", doubleArrayOf(0.0, 0.5, 60.0), doubleArrayOf(12.0, 1.0, 12.0), identity,
        163 / 255f, 162 / 255f, 165 / 255f, 0f, anchored = true, canCollide = true, shape = null,
    )

    private fun isBaseplate(p: Part) =
        p.anchored && abs(p.size[0] - 512) < 0.01 && abs(p.size[1] - 16) < 0.01 && abs(p.size[2] - 512) < 0.01

    private fun wrap(workspaceItems: String, scriptXml: String?): String = buildString {
        append("<roblox xmlns:xmime=\"http://www.w3.org/2005/05/xmlmime\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" ")
        append("xsi:noNamespaceSchemaLocation=\"http://www.roblox.com/roblox.xsd\" version=\"4\">\n")
        append("<External>null</External><External>nil</External>\n")
        append("<Item class=\"Workspace\" referent=\"${ref()}\"><Properties><string name=\"Name\">Workspace</string></Properties>\n")
        append(workspaceItems)
        append("</Item>\n")
        if (scriptXml != null) {
            append("<Item class=\"ServerScriptService\" referent=\"${ref()}\"><Properties><string name=\"Name\">ServerScriptService</string></Properties>\n")
            append(scriptXml)
            append("</Item>\n")
        }
        append("</roblox>\n")
    }

    /** XML type Roblox expects for each property Codr writes; others are left out. */
    private val PROP_TYPES = mapOf(
        "Anchored" to "bool", "CanCollide" to "bool", "CanTouch" to "bool", "Locked" to "bool", "Disabled" to "bool",
        "Visible" to "bool", "TextScaled" to "bool", "TextWrapped" to "bool", "Enabled" to "bool", "ResetOnSpawn" to "bool",
        "Neutral" to "bool", "RequiresLineOfSight" to "bool", "CharacterAutoLoads" to "bool", "AutoAssignable" to "bool",
        "Transparency" to "float", "Reflectance" to "float", "BackgroundTransparency" to "float", "TextSize" to "float",
        "TextTransparency" to "float", "HoldDuration" to "float", "MaxActivationDistance" to "float",
        "WalkSpeed" to "float", "JumpPower" to "float", "Health" to "float", "MaxHealth" to "float",
        "Gravity" to "float", "ClockTime" to "float", "Brightness" to "float", "RespawnTime" to "float",
        "CharacterWalkSpeed" to "float", "CharacterJumpPower" to "float",
        "ZIndex" to "int", "LayoutOrder" to "int", "DisplayOrder" to "int", "Duration" to "int", "BorderSizePixel" to "int",
        "Text" to "string", "ActionText" to "string", "ObjectText" to "string", "Image" to "Content",
    )

    private fun propXml(className: String, name: String, v: PropValue, refOf: (Int) -> String?): String? {
        fun t(type: String, n: String, body: String) = "<$type name=\"$n\">$body</$type>"
        val saved = com.codr.app.project.SavedProps.byName(className, name)?.saved?.get(0) ?: name
        return when {
            saved == "size" && v is PropValue.Vec3 -> t("Vector3", "size", "<X>${num(v.x)}</X><Y>${num(v.y)}</Y><Z>${num(v.z)}</Z>")
            saved == "Color3uint8" && v is PropValue.Color -> {
                val c = (0xFF shl 24) or ((v.r * 255).roundToInt().coerceIn(0, 255) shl 16) or
                    ((v.g * 255).roundToInt().coerceIn(0, 255) shl 8) or (v.b * 255).roundToInt().coerceIn(0, 255)
                t("Color3uint8", "Color3uint8", c.toUInt().toString())
            }
            name == "Shape" && v is PropValue.EnumNum -> t("token", "shape", v.v.toString())
            name == "Material" && v is PropValue.EnumNum -> t("token", "Material", v.v.toString())
            v is PropValue.CFrame -> {
                val names = listOf("R00", "R01", "R02", "R10", "R11", "R12", "R20", "R21", "R22")
                t("CoordinateFrame", name, "<X>${num(v.x)}</X><Y>${num(v.y)}</Y><Z>${num(v.z)}</Z>" +
                    (0..8).joinToString("") { "<${names[it]}>${num(v.r[it])}</${names[it]}>" })
            }
            v is PropValue.UDim2 -> t("UDim2", name, "<XS>${num(v.xs)}</XS><XO>${v.xo.roundToInt()}</XO><YS>${num(v.ys)}</YS><YO>${v.yo.roundToInt()}</YO>")
            v is PropValue.UDim -> t("UDim", name, "<S>${num(v.s)}</S><O>${v.o.roundToInt()}</O>")
            v is PropValue.Vec2 -> t("Vector2", name, "<X>${num(v.x)}</X><Y>${num(v.y)}</Y>")
            v is PropValue.Vec3 -> t("Vector3", name, "<X>${num(v.x)}</X><Y>${num(v.y)}</Y><Z>${num(v.z)}</Z>")
            v is PropValue.Color -> t("Color3", name, "<R>${num(v.r)}</R><G>${num(v.g)}</G><B>${num(v.b)}</B>")
            v is PropValue.Ref -> refOf(v.id)?.let { t("Ref", name, it) }
            name == "Tags" && v is PropValue.Str -> t("BinaryString", "Tags", java.util.Base64.getEncoder().encodeToString(v.v.toByteArray()))
            name == "Value" -> when (v) {
                is PropValue.Str -> t("string", name, esc(v.v))
                is PropValue.Bool -> t("bool", name, v.v.toString())
                is PropValue.Num -> if (className == "IntValue") t("int64", name, v.v.toLong().toString()) else t("double", name, num(v.v))
                else -> null
            }
            v is PropValue.Attributes -> t("BinaryString", "AttributesSerialize", java.util.Base64.getEncoder().encodeToString(com.codr.app.project.AttributeBlob.write(v)))
            v is PropValue.Bin -> t("BinaryString", name, v.base64)
            v is PropValue.Font -> t("Font", name, "<Family><url>${esc(v.family)}</url></Family><Weight>${v.weight}</Weight><Style>${if (v.style == 1) "Italic" else "Normal"}</Style>")
            v is PropValue.Seq -> when (v.kind) {
                "ns" -> t("NumberSequence", name, v.v.joinToString(" ") { num(it) } + " ")
                "cs" -> t("ColorSequence", name, v.v.chunked(4).joinToString(" ") { k -> k.joinToString(" ") { num(it) } + " 0" } + " ")
                "nr" -> t("NumberRange", name, v.v.joinToString(" ") { num(it) } + " ")
                "rect" -> t("Rect2D", name, "<min><X>${num(v.v[0])}</X><Y>${num(v.v[1])}</Y></min><max><X>${num(v.v[2])}</X><Y>${num(v.v[3])}</Y></max>")
                else -> t("PhysicalProperties", name, "<CustomPhysics>true</CustomPhysics>" + listOf("Density", "Friction", "Elasticity", "FrictionWeight", "ElasticityWeight")
                    .mapIndexed { i, n -> "<$n>${num(v.v[i])}</$n>" }.joinToString(""))
            }
            else -> {
                val known = com.codr.app.project.SavedProps.byName(className, name)
                if (known != null && name !in PROP_TYPES) {
                    val saved = known.saved[0]
                    return when (v) {
                        is PropValue.Bool -> t("bool", saved, v.v.toString())
                        is PropValue.EnumNum -> t("token", saved, v.v.toString())
                        is PropValue.Num -> when (known.type) {
                            "Int32", "BrickColor" -> t("int", saved, whole(v.v))
                            "Int64" -> t("int64", saved, whole(v.v))
                            "Enum" -> t("token", saved, whole(v.v))
                            "Float64" -> t("double", saved, num(v.v))
                            else -> t("float", saved, num(v.v))
                        }
                        is PropValue.Str -> if (known.type == "ContentId") t("Content", saved, "<url>${esc(v.v)}</url>") else t("string", saved, esc(v.v))
                        else -> null
                    }
                }
                val type = PROP_TYPES[name] ?: return null
                when (v) {
                    is PropValue.Bool -> t(type, name, v.v.toString())
                    is PropValue.Num -> t(type, name, if (type == "int") v.v.roundToInt().toString() else num(v.v))
                    is PropValue.Str -> t(type, name, if (type == "Content") "<url>${esc(v.v)}</url>" else esc(v.v))
                    is PropValue.EnumNum -> t("token", name, v.v.toString())
                    else -> null
                }
            }
        }
    }

    /** The whole project: every service, part, GUI and script, ready for Roblox Studio. */
    @Synchronized
    fun project(roots: List<com.codr.app.project.Node>): String {
        nextRef = 0
        val refs = HashMap<Int, String>()
        for (r in roots) r.walk { refs[it.id] = ref() }
        val sb = StringBuilder()
        sb.append("<roblox xmlns:xmime=\"http://www.w3.org/2005/05/xmlmime\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" ")
        sb.append("xsi:noNamespaceSchemaLocation=\"http://www.roblox.com/roblox.xsd\" version=\"4\">\n")
        sb.append("<External>null</External><External>nil</External>\n")
        fun item(n: com.codr.app.project.Node) {
            sb.append("<Item class=\"${esc(n.className)}\" referent=\"${refs[n.id]}\"><Properties>")
            sb.append("<string name=\"Name\">${esc(n.name)}</string>")
            n.source?.let { sb.append("<ProtectedString name=\"Source\">${cdata(it)}</ProtectedString>") }
            if ((n.className == "Part" || n.className == "SpawnLocation") && "TopSurface" !in n.props && "BottomSurface" !in n.props) {
                sb.append("<token name=\"TopSurface\">0</token><token name=\"BottomSurface\">0</token>")
            }
            for ((k, v) in n.props) propXml(n.className, k, v) { refs[it] }?.let { sb.append(it) }
            sb.append("</Properties>\n")
            for (c in n.children) item(c)
            sb.append("</Item>\n")
        }
        for (r in roots) item(r)
        sb.append("</roblox>\n")
        return sb.toString()
    }

    @Synchronized
    fun withScript(source: String, scriptName: String = "CodrScript"): String {
        nextRef = 0
        val items = partXml(baseplate()) + "\n" + partXml(spawn()) + "\n"
        val script = "<Item class=\"Script\" referent=\"${ref()}\"><Properties>" +
            "<string name=\"Name\">${esc(scriptName)}</string>" +
            "<bool name=\"Disabled\">false</bool>" +
            "<token name=\"RunContext\">0</token>" +
            "<ProtectedString name=\"Source\">${cdata(source)}</ProtectedString>" +
            "</Properties></Item>\n"
        return wrap(items, script)
    }

    @Synchronized
    fun snapshot(parts: List<Part>): String {
        nextRef = 0
        val sb = StringBuilder()
        var hasBaseplate = false
        var n = 1
        for (p in parts) {
            if (p.isCharacter) continue
            if (isBaseplate(p)) {
                hasBaseplate = true
                sb.append(partXml(baseplate().copy(r = p.color[0], g = p.color[1], b = p.color[2]))).append('\n')
                continue
            }
            val (cls, shape) = when (p.shape) {
                Shape.BALL -> "Part" to 0
                Shape.CYLINDER -> "Part" to 2
                Shape.WEDGE, Shape.CORNER_WEDGE -> "WedgePart" to null
                else -> "Part" to 1
            }
            // snapshot parts stay where they are; unanchored ones would fall from their current spot anyway
            sb.append(
                partXml(
                    P(cls, "Part${n++}", p.pos, p.size, p.rot, p.color[0], p.color[1], p.color[2],
                        p.transparency, anchored = p.anchored, canCollide = p.canCollide, shape = shape)
                )
            ).append('\n')
        }
        if (!hasBaseplate) sb.append(partXml(baseplate())).append('\n')
        sb.append(partXml(spawn())).append('\n')
        return wrap(sb.toString(), null)
    }
}

data class RobloxTarget(val apiKey: String, val universeId: String, val placeId: String) {
    val complete get() = apiKey.isNotBlank() && universeId.isNotBlank() && placeId.isNotBlank()
}

/**
 * Stores the Open Cloud API key on the phone, encrypted with a key that lives in the
 * Android Keystore (it can't be copied off the device).
 */
class RobloxSettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("roblox", Context.MODE_PRIVATE)

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String = try {
        val data = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, data, 0, 12))
        String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
    } catch (e: Exception) {
        "" // key was lost (e.g. app data restored on another phone); ask for it again
    }

    fun load() = RobloxTarget(
        prefs.getString("apiKey", null)?.let { decrypt(it) } ?: "",
        prefs.getString("universeId", "") ?: "",
        prefs.getString("placeId", "") ?: "",
    )

    fun save(t: RobloxTarget) {
        prefs.edit()
            .putString("apiKey", if (t.apiKey.isBlank()) null else encrypt(t.apiKey.trim()))
            .putString("universeId", t.universeId.trim())
            .putString("placeId", t.placeId.trim())
            .apply()
    }

    private companion object {
        const val ALIAS = "codr_roblox_api_key"
    }
}

/** Publishes a place through Roblox Open Cloud (Place Publishing API). */
object RobloxPublisher {
    sealed interface Result {
        data class Ok(val version: Int?) : Result
        data class Failed(val message: String) : Result
    }

    suspend fun publish(target: RobloxTarget, rbxlx: String): Result = withContext(Dispatchers.IO) {
        if (!target.universeId.all { it.isDigit() } || !target.placeId.all { it.isDigit() }) {
            return@withContext Result.Failed("Universe ID and Place ID should be numbers.")
        }
        val url = URL("https://apis.roblox.com/universes/v1/${target.universeId}/places/${target.placeId}/versions?versionType=Published")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("x-api-key", target.apiKey.trim())
            conn.setRequestProperty("Content-Type", "application/xml")
            conn.outputStream.use { it.write(rbxlx.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code in 200..299) {
                val version = runCatching { JSONObject(body).getInt("versionNumber") }.getOrNull()
                Result.Ok(version)
            } else {
                val detail = runCatching { JSONObject(body).optString("message") }.getOrNull()?.takeIf { it.isNotBlank() } ?: body.take(300)
                val hint = when (code) {
                    401 -> "The API key was rejected. Check you copied all of it."
                    403 -> "The key isn't allowed to publish to this experience. Give it universe-places write access for this experience, and check the IP restrictions on the key."
                    404 -> "Roblox couldn't find that universe/place. Check both IDs."
                    409 -> "Roblox says the place is busy. Try again in a moment."
                    429 -> "Too many requests. Wait a minute and try again."
                    else -> null
                }
                Result.Failed(listOfNotNull("Roblox answered $code.", hint, detail.takeIf { it.isNotBlank() }).joinToString(" "))
            }
        } catch (e: java.io.IOException) {
            Result.Failed("Couldn't reach Roblox: ${e.message ?: e.javaClass.simpleName}. Are you online?")
        } finally {
            conn.disconnect()
        }
    }
}
