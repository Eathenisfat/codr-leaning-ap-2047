package com.codr.app.project

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.sin

/** Native ZSTD decompression (see cpp/place_codec.cpp). Returns null on corrupt data. */
object NativeZstd {
    init {
        System.loadLibrary("codrluau")
    }

    @JvmStatic external fun decompress(src: ByteArray, dstSize: Int): ByteArray?
}

class PlaceFormatException(message: String) : Exception(message)

/**
 * The result of opening a place: the services Codr understands, plus what it had to skip
 * (so the app can tell the learner honestly what's missing).
 */
class LoadedPlace(val roots: List<Node>, val skippedClasses: Map<String, Int>)

/** Things in a project that Codr keeps (and exports again) but can't draw or run, with how many there are. */
fun unseenThings(roots: List<Node>): Map<String, Int> {
    val out = HashMap<String, Int>()
    for (r in roots) r.walk { n -> UNSEEN[n.className]?.let { out[it] = (out[it] ?: 0) + 1 } }
    return out
}

fun unseenNote(roots: List<Node>): String? {
    val list = unseenThings(roots).entries.sortedByDescending { it.value }.take(8)
    if (list.isEmpty()) return null
    return "Codr can't show some of this place: " + list.joinToString { if (it.value > 1) "${it.key} (${it.value})" else it.key } + ". They're still in your project, and in the file you export."
}

private val UNSEEN = mapOf(
    "UnionOperation" to "unions, which show as blocks", "IntersectOperation" to "unions, which show as blocks", "PartOperation" to "unions, which show as blocks",
    "Clouds" to "clouds", "BloomEffect" to "bloom", "BlurEffect" to "blur", "DepthOfFieldEffect" to "depth of field", "SunRaysEffect" to "sun rays",
    "SurfaceAppearance" to "detailed surface textures", "MaterialVariant" to "custom materials", "Shirt" to "clothes", "Pants" to "clothes", "ShirtGraphic" to "clothes",
    "WrapLayer" to "layered clothing", "VideoFrame" to "videos", "ViewportFrame" to "3D views inside the screen", "Dialog" to "old-style dialogs",
    "AudioPlayer" to "the new audio nodes", "AudioEmitter" to "the new audio nodes", "Bone" to "skinned mesh bones", "EditableMesh" to "editable meshes",
)

/**
 * Reads Roblox place and model files (.rbxl, .rbxlx, .rbxm, .rbxmx) into Codr's instance tree.
 * Format reference: rbx-dom's docs/binary.md (github.com/rojo-rbx/rbx-dom).
 */
class PlaceReader(private val zstd: (ByteArray, Int) -> ByteArray? = { s, n -> NativeZstd.decompress(s, n) }) {

    fun read(bytes: ByteArray): LoadedPlace {
        val raw = if (bytes.size >= 8 && String(bytes, 0, 8, Charsets.ISO_8859_1) == "<roblox!") readBinary(bytes)
        else if (String(bytes, 0, minOf(200, bytes.size), Charsets.UTF_8).contains("<roblox")) readXml(bytes)
        else throw PlaceFormatException("This isn't a Roblox place or model file.")
        return tidy(raw)
    }

    // ---- shared clean-up -------------------------------------------------------------------

    private class Raw(val node: Node, val ref: String, var parent: String?, val isService: Boolean = false)

    private val skipped = HashMap<String, Int>()

    /** Builds the tree, keeps the services Codr supports and turns references into node ids. */
    private fun tidy(items: List<Raw>): LoadedPlace {
        val byRef = items.associateBy { it.ref }
        val roots = ArrayList<Node>()
        for (it in items) {
            val p = it.parent?.let { ref -> byRef[ref] }
            if (p != null) p.node.children.add(it.node) else roots.add(it.node)
        }
        // a model file has no services: put its contents in Workspace
        // loose instances at the top (a model file, or odd places) go into Workspace
        val serviceNodes = items.filter { it.isService }.mapTo(HashSet()) { it.node }
        val services = roots.filter { it.className in SERVICES }
        // plain "Instance" objects at the top are Studio internals (selection state etc.)
        val loose = roots.filter { it !in serviceNodes && it.className !in SERVICES && it.className != "Instance" }
        for (r in roots) if (r in serviceNodes && r.className !in SERVICES) count(r.className)
        val top = ArrayList(services)
        if (loose.isNotEmpty()) {
            val ws = top.firstOrNull { it.className == "Workspace" } ?: Node("Workspace", "Workspace").also { top.add(0, it) }
            ws.children.addAll(loose)
        }
        val kept = top.map { prune(it) }
        assignIds(kept)
        // references were stored as the file's referent strings; map them to node ids
        val idOf = HashMap<String, Int>()
        for (it in items) idOf[it.ref] = it.node.id
        for (r in kept) r.walk { n ->
            for ((k, v) in n.props.entries.toList()) {
                if (v is PropValue.Str && v.v.startsWith(REF_MARK)) {
                    val id = idOf[v.v.substring(1)]
                    if (id != null && id != 0) n.props[k] = PropValue.Ref(id) else n.props.remove(k)
                }
            }
        }
        return LoadedPlace(kept, HashMap(skipped))
    }

    private fun count(cls: String) {
        skipped[cls] = (skipped[cls] ?: 0) + 1
    }

    /** Drops what only Studio uses. */
    private fun prune(n: Node): Node {
        val it = n.children.iterator()
        while (it.hasNext()) {
            val c = it.next()
            if (c.className in DROP) {
                it.remove()
                if (c.className != "Camera") count(c.className)
            } else prune(c)
        }
        return n
    }

    // ---- XML (.rbxlx) ----------------------------------------------------------------------

    private val sharedXml = HashMap<String, String>()

    private fun readXml(bytes: ByteArray): List<Raw> {
        val f = DocumentBuilderFactory.newInstance()
        val doc = f.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        sharedXml.clear()
        for (group in doc.documentElement.childElements()) {
            if (group.tagName == "SharedStrings") for (s in group.childElements()) sharedXml[s.getAttribute("md5")] = s.textContent
        }
        val out = ArrayList<Raw>()
        fun visit(item: Element, parent: String?) {
            val cls = item.getAttribute("class")
            val ref = item.getAttribute("referent").ifEmpty { "x" + out.size }
            val node = Node(cls)
            val raw = Raw(node, ref, parent)
            out.add(raw)
            for (child in item.childElements()) {
                when (child.tagName) {
                    "Properties" -> for (p in child.childElements()) xmlProp(node, p)
                    "Item" -> visit(child, ref)
                }
            }
        }
        val rootItems = doc.documentElement.childElements().filter { it.tagName == "Item" }
        // in a place file everything at the top level is a service
        val isPlace = rootItems.any { it.getAttribute("class") in SERVICES }
        for (item in rootItems) visit(item, null)
        if (!isPlace) return out
        val rootRefs = rootItems.map { it.getAttribute("referent") }.toSet()
        return out.map { if (it.parent == null && it.ref in rootRefs) Raw(it.node, it.ref, null, isService = true) else it }
    }

    private fun Element.childElements(): List<Element> {
        val list = ArrayList<Element>()
        val nodes = childNodes
        for (i in 0 until nodes.length) (nodes.item(i) as? Element)?.let { list.add(it) }
        return list
    }

    private fun Element.num(tag: String): Double =
        childElements().firstOrNull { it.tagName == tag }?.textContent?.let { number(it.trim()) } ?: 0.0

    private fun xmlProp(node: Node, e: Element) {
        val name = e.getAttribute("name")
        val text = e.textContent ?: ""
        val value: PropValue? = when (e.tagName) {
            "string", "ProtectedString" -> PropValue.Str(text)
            "Content", "ContentId" -> PropValue.Str(e.childElements().firstOrNull()?.takeIf { it.tagName == "url" || it.tagName == "uri" }?.textContent?.trim() ?: "")
            "NumberSequence" -> numbers(text)?.let { PropValue.Seq("ns", it) }
            "ColorSequence" -> numbers(text)?.let { n -> PropValue.Seq("cs", n.chunked(5).flatMap { it.take(4) }) }
            "NumberRange" -> numbers(text)?.let { PropValue.Seq("nr", it) }
            "Rect2D" -> e.childElements().flatMap { listOf(it.num("X"), it.num("Y")) }.takeIf { it.size == 4 }?.let { PropValue.Seq("rect", it) }
            "PhysicalProperties" -> if (e.childElements().firstOrNull()?.textContent?.trim() == "true") {
                PropValue.Seq("phys", listOf(e.num("Density"), e.num("Friction"), e.num("Elasticity"), e.num("FrictionWeight"), e.num("ElasticityWeight")))
            } else null
            "Font" -> {
                val c = e.childElements().associateBy { it.tagName }
                PropValue.Font(c["Family"]?.textContent?.trim() ?: "", c["Weight"]?.textContent?.trim()?.toIntOrNull() ?: 400, if (c["Style"]?.textContent?.trim() == "Italic") 1 else 0)
            }
            "bool" -> PropValue.Bool(text.trim() == "true")
            "int", "int64", "float", "double" -> number(text.trim())?.let { PropValue.Num(it) }
            "token" -> text.trim().toIntOrNull()?.let { PropValue.EnumNum(it) }
            "BrickColor" -> text.trim().toIntOrNull()?.let { PropValue.Num(it.toDouble()) }
            "Vector3" -> PropValue.Vec3(e.num("X"), e.num("Y"), e.num("Z"))
            "Vector2" -> PropValue.Vec2(e.num("X"), e.num("Y"))
            "CoordinateFrame", "OptionalCoordinateFrame" -> {
                val cf = if (e.tagName == "OptionalCoordinateFrame") e.childElements().firstOrNull() ?: e else e
                PropValue.CFrame(cf.num("X"), cf.num("Y"), cf.num("Z"), DoubleArray(9) {
                    cf.num("R" + (it / 3) + (it % 3))
                })
            }
            "Color3" -> if (e.childElements().isEmpty()) {
                text.trim().toLongOrNull()?.let { argb(it) }
            } else PropValue.Color(e.num("R"), e.num("G"), e.num("B"))
            "Color3uint8" -> text.trim().toLongOrNull()?.let { argb(it) }
            "UDim2" -> PropValue.UDim2(e.num("XS"), e.num("XO"), e.num("YS"), e.num("YO"))
            "UDim" -> PropValue.UDim(e.num("S"), e.num("O"))
            "Ref" -> text.trim().takeIf { it.isNotEmpty() && it != "null" }?.let { PropValue.Str(REF_MARK + it) }
            "BinaryString", "SharedString" -> {
                val body = if (e.tagName == "SharedString") sharedXml[text.trim()] ?: "" else text
                runCatching { java.util.Base64.getMimeDecoder().decode(body.trim()) }.getOrNull()?.let { blob(node.className, name, it) }
            }
            else -> null
        }
        if (value != null) setProp(node, name, value)
    }

    private fun number(s: String): Double? = when (s) {
        "INF" -> Double.POSITIVE_INFINITY
        "-INF" -> Double.NEGATIVE_INFINITY
        "NAN", "-NAN" -> Double.NaN
        else -> s.toDoubleOrNull()
    }

    private fun numbers(s: String): List<Double>? = s.trim().split(Regex("\\s+")).map { number(it) ?: return null }

    /** Properties that are saved as raw bytes. */
    private fun blob(cls: String, saved: String, b: ByteArray): PropValue? = when (SavedProps.fromFile(cls, saved)?.type) {
        "Tags" -> if (b.isEmpty()) null else PropValue.Str(String(b, Charsets.UTF_8))
        "Attributes" -> runCatching { AttributeBlob.read(b) }.getOrNull()
        "BinaryString", "MaterialColors" -> if (b.size < 3) null else PropValue.Bin(java.util.Base64.getEncoder().encodeToString(b))
        else -> null
    }

    private fun argb(v: Long) = PropValue.Color(((v shr 16) and 255) / 255.0, ((v shr 8) and 255) / 255.0, (v and 255) / 255.0)

    // ---- binary (.rbxl) --------------------------------------------------------------------

    private fun readBinary(bytes: ByteArray): List<Raw> {
        val head = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 32) throw PlaceFormatException("The file is too short.")
        head.position(14)
        val version = head.short.toInt()
        if (version != 0) throw PlaceFormatException("Unknown place file version $version.")
        head.int // class count
        head.int // instance count
        var pos = 32

        val classNames = HashMap<Int, String>()
        val classRefs = HashMap<Int, IntArray>()
        val nodes = HashMap<Int, Node>()
        val order = ArrayList<Int>()
        val parents = HashMap<Int, Int>()
        val sharedStrings = ArrayList<ByteArray>()
        val serviceRefs = HashSet<Int>()

        while (pos + 16 <= bytes.size) {
            val name = String(bytes, pos, 4, Charsets.ISO_8859_1).trimEnd('\u0000')
            val hb = ByteBuffer.wrap(bytes, pos + 4, 12).order(ByteOrder.LITTLE_ENDIAN)
            val compressed = hb.int
            val uncompressed = hb.int
            pos += 16
            val dataLen = if (compressed == 0) uncompressed else compressed
            if (pos + dataLen > bytes.size) throw PlaceFormatException("The file is cut off or damaged.")
            val body = if (compressed == 0) bytes.copyOfRange(pos, pos + dataLen)
            else decompress(bytes.copyOfRange(pos, pos + dataLen), uncompressed)
            pos += dataLen
            val r = Reader(body)
            when (name) {
                "SSTR" -> {
                    r.u32()
                    val n = r.u32()
                    repeat(n) {
                        r.skip(16)
                        sharedStrings.add(r.blob())
                    }
                }
                "INST" -> {
                    val id = r.u32()
                    val cls = r.string()
                    val isService = r.u8() == 1
                    val n = r.u32()
                    val refs = r.referents(n)
                    classNames[id] = cls
                    classRefs[id] = refs
                    if (isService) serviceRefs.addAll(refs.toList())
                    for (ref in refs) {
                        nodes[ref] = Node(cls)
                        order.add(ref)
                    }
                }
                "PROP" -> {
                    val id = r.u32()
                    val prop = r.string()
                    val type = r.u8()
                    val refs = classRefs[id] ?: continue
                    val cls = classNames[id]!!
                    if (!wanted(cls, prop)) continue
                    val values = runCatching { readValues(r, type, refs.size, cls, prop, sharedStrings) }.getOrNull() ?: continue
                    for (i in refs.indices) values[i]?.let { setProp(nodes[refs[i]]!!, prop, it) }
                }
                "PRNT" -> {
                    r.u8()
                    val n = r.u32()
                    val child = r.referents(n)
                    val parent = r.referents(n)
                    for (i in 0 until n) parents[child[i]] = parent[i]
                }
                "END" -> break
            }
        }
        return order.map { ref ->
            val p = parents[ref]?.takeIf { it >= 0 }
            Raw(nodes[ref]!!, ref.toString(), p?.toString(), ref in serviceRefs)
        }.also { list ->
            // binary references point at referent numbers; store them as strings like XML does
            for (raw in list) for ((k, v) in raw.node.props.entries.toList()) {
                if (v is PropValue.Ref) raw.node.props[k] = PropValue.Str(REF_MARK + v.id)
            }
        }
    }

    private fun decompress(src: ByteArray, size: Int): ByteArray {
        val isZstd = src.size >= 4 && src[0] == 0x28.toByte() && src[1] == 0xB5.toByte() && src[2] == 0x2F.toByte() && src[3] == 0xFD.toByte()
        return if (isZstd) zstd(src, size) ?: throw PlaceFormatException("Couldn't decompress part of the file (ZSTD).")
        else Lz4.decompressBlock(src, size)
    }

    private fun readValues(r: Reader, type: Int, n: Int, cls: String, prop: String, shared: List<ByteArray>): Array<PropValue?> {
        val out = arrayOfNulls<PropValue>(n)
        when (type) {
            0x01, 0x1D -> if (SavedProps.fromFile(cls, prop)?.type in BLOBS) for (i in 0 until n) out[i] = blob(cls, prop, r.blob())
            else for (i in 0 until n) out[i] = PropValue.Str(r.string())
            0x02 -> for (i in 0 until n) out[i] = PropValue.Bool(r.u8() != 0)
            0x03 -> r.interleavedInt32(n).forEachIndexed { i, v -> out[i] = PropValue.Num(v.toDouble()) }
            0x04 -> r.interleavedFloat(n).forEachIndexed { i, v -> out[i] = PropValue.Num(v.toDouble()) }
            0x05 -> for (i in 0 until n) out[i] = PropValue.Num(r.f64())
            0x06 -> {
                val s = r.interleavedFloat(n); val o = r.interleavedInt32(n)
                for (i in 0 until n) out[i] = PropValue.UDim(s[i].toDouble(), o[i].toDouble())
            }
            0x07 -> {
                val xs = r.interleavedFloat(n); val ys = r.interleavedFloat(n)
                val xo = r.interleavedInt32(n); val yo = r.interleavedInt32(n)
                for (i in 0 until n) out[i] = PropValue.UDim2(xs[i].toDouble(), xo[i].toDouble(), ys[i].toDouble(), yo[i].toDouble())
            }
            0x0B -> r.interleavedU32(n).forEachIndexed { i, v -> out[i] = PropValue.Num(v.toDouble()) }
            0x0C -> {
                val a = r.interleavedFloat(n); val b = r.interleavedFloat(n); val c = r.interleavedFloat(n)
                for (i in 0 until n) out[i] = PropValue.Color(a[i].toDouble(), b[i].toDouble(), c[i].toDouble())
            }
            0x0D -> {
                val x = r.interleavedFloat(n); val y = r.interleavedFloat(n)
                for (i in 0 until n) out[i] = PropValue.Vec2(x[i].toDouble(), y[i].toDouble())
            }
            0x0E -> {
                val x = r.interleavedFloat(n); val y = r.interleavedFloat(n); val z = r.interleavedFloat(n)
                for (i in 0 until n) out[i] = PropValue.Vec3(x[i].toDouble(), y[i].toDouble(), z[i].toDouble())
            }
            0x10, 0x1E -> {
                if (type == 0x1E) r.u8() // the inner type, always a CFrame
                val rots = Array(n) {
                    val id = r.u8()
                    if (id == 0) DoubleArray(9) { r.f32le().toDouble() } else rotationForId(id)
                }
                val x = r.interleavedFloat(n); val y = r.interleavedFloat(n); val z = r.interleavedFloat(n)
                for (i in 0 until n) out[i] = PropValue.CFrame(x[i].toDouble(), y[i].toDouble(), z[i].toDouble(), rots[i])
                if (type == 0x1E) {
                    r.u8()
                    for (i in 0 until n) if (r.u8() == 0) out[i] = null
                }
            }
            0x12 -> r.interleavedU32(n).forEachIndexed { i, v -> out[i] = PropValue.EnumNum(v.toInt()) }
            0x13 -> r.referents(n).forEachIndexed { i, v -> if (v >= 0) out[i] = PropValue.Ref(v) }
            0x1A -> {
                val rr = r.bytes(n); val gg = r.bytes(n); val bb = r.bytes(n)
                for (i in 0 until n) out[i] = PropValue.Color(
                    (rr[i].toInt() and 255) / 255.0, (gg[i].toInt() and 255) / 255.0, (bb[i].toInt() and 255) / 255.0)
            }
            0x1B -> r.interleavedInt64(n).forEachIndexed { i, v -> out[i] = PropValue.Num(v.toDouble()) }
            0x1C -> r.interleavedU32(n).forEachIndexed { i, v -> shared.getOrNull(v.toInt())?.let { out[i] = blob(cls, prop, it) } }
            0x15 -> for (i in 0 until n) out[i] = PropValue.Seq("ns", List(r.u32() * 3) { r.f32le().toDouble() })
            0x16 -> for (i in 0 until n) out[i] = PropValue.Seq("cs", List(r.u32()) { List(4) { r.f32le().toDouble() }.also { r.f32le() } }.flatten())
            0x17 -> for (i in 0 until n) out[i] = PropValue.Seq("nr", List(2) { r.f32le().toDouble() })
            0x18 -> List(4) { r.interleavedFloat(n) }.let { c -> for (i in 0 until n) out[i] = PropValue.Seq("rect", c.map { it[i].toDouble() }) }
            0x19 -> for (i in 0 until n) {
                val flags = r.u8()
                if (flags and 1 != 0) out[i] = PropValue.Seq("phys", List(5) { r.f32le().toDouble() })
                if (flags and 2 != 0) r.f32le()
            }
            0x20 -> for (i in 0 until n) {
                val family = r.string()
                out[i] = PropValue.Font(family, r.u16(), r.u8())
                r.string()
            }
            0x22 -> {
                val kinds = r.interleavedInt32(n)
                val uris = List(r.u32()) { r.string() }
                var next = 0
                for (i in 0 until n) out[i] = PropValue.Str(if (kinds[i] == 1) uris.getOrElse(next++) { "" } else "")
            }
            else -> throw PlaceFormatException("type $type")
        }
        return out
    }


    // ---- property handling -----------------------------------------------------------------

    private fun wanted(cls: String, prop: String) = prop in SPECIAL || SavedProps.fromFile(cls, prop) != null


    private fun setProp(node: Node, rawName: String, v: PropValue) {
        when (rawName) {
            "Name" -> { node.name = (v as? PropValue.Str)?.v ?: node.name; return }
            "Source" -> { node.source = (v as? PropValue.Str)?.v ?: ""; return }
            "BrickColor" -> {
                // older files store a BrickColor number; modern ones also have Color3uint8, which wins
                if (node.props["Color"] == null) (v as? PropValue.Num)?.let { brickColor(it.v.toInt()) }?.let { node.props["Color"] = it }
                return
            }
            "Enabled" -> if (node.isScript) {
                node.props["Disabled"] = PropValue.Bool(!((v as? PropValue.Bool)?.v ?: true)); return
            }
        }
        val prop = SavedProps.fromFile(node.className, rawName) ?: return
        // the usual ones always stay, so they can be edited; the rest only when they say something
        if (prop.name !in KEEP && SavedProps.isDefault(node.className, prop.name, v)) return
        // both the old and the new spelling can be there; an empty one never wins
        if (v is PropValue.Str && v.v.isEmpty() && node.props[prop.name] != null) return
        node.props[prop.name] = v
    }

    companion object {
        internal fun brickColor(n: Int): PropValue.Color? = BRICK[n]?.let { PropValue.Color(it[0] / 255.0, it[1] / 255.0, it[2] / 255.0) }

        /** Fixed rotations used by the binary format; angles from the spec, applied Y then X then Z. */
        internal fun rotationForId(id: Int): DoubleArray {
            val deg = ROTATION_IDS[id] ?: return doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
            return fromOrientation(Math.toRadians(deg[0]), Math.toRadians(deg[1]), Math.toRadians(deg[2]))
        }

        private val BLOBS = setOf("Tags", "Attributes", "BinaryString", "MaterialColors")
        val SERVICES = setOf(
            "Workspace", "Lighting", "ReplicatedStorage", "ReplicatedFirst", "ServerScriptService", "ServerStorage",
            "StarterGui", "StarterPack", "StarterPlayer", "Teams", "SoundService",
        )
        private val DROP = setOf("Camera", "PackageLink")
        /** Properties handled specially in setProp. */
        private val SPECIAL = setOf("Name", "Source", "BrickColor", "Enabled")

        /** Marks a string that is really a reference to another instance, until ids are assigned. */
        private const val REF_MARK = "\u0001"
        /** Kept even at their default, so the properties window offers them. */
        private val KEEP = setOf(
            "CFrame", "Size", "Color", "Transparency", "Anchored", "CanCollide", "CanTouch", "Locked", "Material",
            "Shape", "Disabled", "Value", "PrimaryPart", "Neutral", "Duration", "Tags", "Reflectance",
            // GUI
            "Position", "AnchorPoint", "BackgroundColor3", "BackgroundTransparency", "TextColor3", "Text",
            "TextSize", "TextScaled", "Visible", "ZIndex", "BorderSizePixel", "ResetOnSpawn", "DisplayOrder",
            // prompts and detectors
            "ActionText", "ObjectText", "HoldDuration", "MaxActivationDistance", "RequiresLineOfSight",
            // misc gameplay
            "MaxHealth", "Health", "WalkSpeed", "JumpPower", "Gravity", "ClockTime", "Brightness",
            "RespawnTime", "CharacterAutoLoads", "TeamColor", "AutoAssignable",
            "MaxForce", "Velocity", "AssemblyLinearVelocity",
        )

        private val ROTATION_IDS: Map<Int, DoubleArray> = mapOf(
            0x02 to doubleArrayOf(0.0, 0.0, 0.0), 0x03 to doubleArrayOf(90.0, 0.0, 0.0),
            0x05 to doubleArrayOf(0.0, 180.0, 180.0), 0x06 to doubleArrayOf(-90.0, 0.0, 0.0),
            0x07 to doubleArrayOf(0.0, 180.0, 90.0), 0x09 to doubleArrayOf(0.0, 90.0, 90.0),
            0x0a to doubleArrayOf(0.0, 0.0, 90.0), 0x0c to doubleArrayOf(0.0, -90.0, 90.0),
            0x0d to doubleArrayOf(-90.0, -90.0, 0.0), 0x0e to doubleArrayOf(0.0, -90.0, 0.0),
            0x10 to doubleArrayOf(90.0, -90.0, 0.0), 0x11 to doubleArrayOf(0.0, 90.0, 180.0),
            0x14 to doubleArrayOf(0.0, 180.0, 0.0), 0x15 to doubleArrayOf(-90.0, -180.0, 0.0),
            0x17 to doubleArrayOf(0.0, 0.0, 180.0), 0x18 to doubleArrayOf(90.0, 180.0, 0.0),
            0x19 to doubleArrayOf(0.0, 0.0, -90.0), 0x1b to doubleArrayOf(0.0, -90.0, -90.0),
            0x1c to doubleArrayOf(0.0, -180.0, -90.0), 0x1e to doubleArrayOf(0.0, 90.0, -90.0),
            0x1f to doubleArrayOf(90.0, 90.0, 0.0), 0x20 to doubleArrayOf(0.0, 90.0, 0.0),
            0x22 to doubleArrayOf(-90.0, 90.0, 0.0), 0x23 to doubleArrayOf(0.0, -90.0, 180.0),
        )

        /** Row-major R = Ry * Rx * Rz (Roblox's CFrame.fromOrientation). */
        fun fromOrientation(rx: Double, ry: Double, rz: Double): DoubleArray {
            fun mul(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { i ->
                val r = i / 3; val c = i % 3
                a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
            }
            val cx = cos(rx); val sx = sin(rx); val cy = cos(ry); val sy = sin(ry); val cz = cos(rz); val sz = sin(rz)
            val mx = doubleArrayOf(1.0, 0.0, 0.0, 0.0, cx, -sx, 0.0, sx, cx)
            val my = doubleArrayOf(cy, 0.0, sy, 0.0, 1.0, 0.0, -sy, 0.0, cy)
            val mz = doubleArrayOf(cz, -sz, 0.0, sz, cz, 0.0, 0.0, 0.0, 1.0)
            // snap tiny floating point noise so axis-aligned parts stay exact
            return mul(mul(my, mx), mz).map { if (kotlin.math.abs(it) < 1e-12) 0.0 else Math.rint(it * 1e9) / 1e9 }.toDoubleArray()
        }

        private val BRICK: Map<Int, IntArray> = mapOf(
            1 to intArrayOf(242, 243, 243), 5 to intArrayOf(215, 197, 154), 21 to intArrayOf(196, 40, 28),
            23 to intArrayOf(13, 105, 172), 24 to intArrayOf(245, 205, 48), 26 to intArrayOf(27, 42, 53),
            28 to intArrayOf(40, 127, 71), 37 to intArrayOf(75, 151, 75), 102 to intArrayOf(110, 153, 202),
            104 to intArrayOf(107, 50, 124), 106 to intArrayOf(218, 133, 65), 119 to intArrayOf(164, 189, 71),
            141 to intArrayOf(39, 70, 45), 192 to intArrayOf(105, 64, 40), 194 to intArrayOf(163, 162, 165),
            199 to intArrayOf(99, 95, 98), 208 to intArrayOf(229, 228, 223), 217 to intArrayOf(124, 92, 70),
            1001 to intArrayOf(248, 248, 248), 1002 to intArrayOf(205, 205, 205), 1003 to intArrayOf(17, 17, 17),
            1004 to intArrayOf(255, 0, 0), 1009 to intArrayOf(255, 255, 0), 1010 to intArrayOf(0, 0, 255),
            1015 to intArrayOf(170, 0, 170), 1019 to intArrayOf(0, 255, 255), 1020 to intArrayOf(0, 255, 0),
        )
    }
}

/** Little helpers for the binary format's encodings. */
internal class Reader(private val b: ByteArray) {
    var p = 0

    fun u8(): Int = b[p++].toInt() and 255
    fun u32(): Int {
        val v = (b[p].toInt() and 255) or ((b[p + 1].toInt() and 255) shl 8) or
            ((b[p + 2].toInt() and 255) shl 16) or ((b[p + 3].toInt() and 255) shl 24)
        p += 4
        return v
    }
    fun u16(): Int = u8() or (u8() shl 8)
    fun skip(n: Int) { p += n }
    fun blob(): ByteArray {
        val n = u32()
        if (n < 0 || p + n > b.size) throw PlaceFormatException("bad string")
        return bytes(n)
    }
    fun bytes(n: Int): ByteArray = b.copyOfRange(p, p + n).also { p += n }
    fun string(): String {
        val n = u32()
        if (n < 0 || p + n > b.size) throw PlaceFormatException("bad string")
        return String(b, p, n, Charsets.UTF_8).also { p += n }
    }
    fun f64(): Double = ByteBuffer.wrap(b, p, 8).order(ByteOrder.LITTLE_ENDIAN).double.also { p += 8 }
    fun f32le(): Float = ByteBuffer.wrap(b, p, 4).order(ByteOrder.LITTLE_ENDIAN).float.also { p += 4 }

    /** Reads n big-endian 4-byte values stored column by column. */
    fun interleavedU32(n: Int): LongArray {
        val out = LongArray(n)
        for (i in 0 until n) {
            var v = 0L
            for (k in 0 until 4) v = (v shl 8) or (b[p + k * n + i].toLong() and 255)
            out[i] = v
        }
        p += 4 * n
        return out
    }
    fun interleavedInt32(n: Int): IntArray = interleavedU32(n).map { untransform(it.toInt()) }.toIntArray()
    fun interleavedFloat(n: Int): FloatArray = interleavedU32(n).map {
        val raw = it.toInt()
        // Roblox floats keep the sign bit at the end; rotate it back to the front
        java.lang.Float.intBitsToFloat((raw ushr 1) or (raw shl 31))
    }.toFloatArray()
    fun interleavedInt64(n: Int): LongArray {
        val out = LongArray(n)
        for (i in 0 until n) {
            var v = 0L
            for (k in 0 until 8) v = (v shl 8) or (b[p + k * n + i].toLong() and 255)
            out[i] = (v ushr 1) xor -(v and 1)
        }
        p += 8 * n
        return out
    }
    fun referents(n: Int): IntArray {
        val vals = interleavedInt32(n)
        var acc = 0
        for (i in 0 until n) {
            acc += vals[i]
            vals[i] = acc
        }
        return vals
    }

    private fun untransform(x: Int) = (x ushr 1) xor -(x and 1)
}

/** LZ4 block decompression (the format Roblox uses when a chunk isn't ZSTD). */
object Lz4 {
    fun decompressBlock(src: ByteArray, size: Int): ByteArray {
        val dst = ByteArray(size)
        var s = 0
        var d = 0
        while (s < src.size) {
            val token = src[s++].toInt() and 255
            var lit = token ushr 4
            if (lit == 15) {
                while (true) {
                    val b = src[s++].toInt() and 255
                    lit += b
                    if (b != 255) break
                }
            }
            System.arraycopy(src, s, dst, d, lit)
            s += lit
            d += lit
            if (s >= src.size) break // the last sequence has only literals
            val offset = (src[s].toInt() and 255) or ((src[s + 1].toInt() and 255) shl 8)
            s += 2
            var len = token and 15
            if (len == 15) {
                while (true) {
                    val b = src[s++].toInt() and 255
                    len += b
                    if (b != 255) break
                }
            }
            len += 4
            if (offset == 0 || offset > d) throw PlaceFormatException("The file is damaged (bad LZ4 data).")
            // byte by byte: the copy may overlap itself, which is how LZ4 encodes repeats
            var from = d - offset
            repeat(len) { dst[d++] = dst[from++] }
        }
        if (d != size) throw PlaceFormatException("The file is damaged (LZ4 size mismatch).")
        return dst
    }
}
