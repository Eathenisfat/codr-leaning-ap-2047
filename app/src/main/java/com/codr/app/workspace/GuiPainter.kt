package com.codr.app.workspace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import com.codr.app.roblox.RobloxAssets
import kotlin.math.max
import kotlin.math.min

/** One thing screen.luau worked out a place for. Sizes are in dp, which is what Roblox calls pixels. */
class GuiItem(f: List<String>) {
    val id = f[0].toInt()
    val kind = f[1]
    val box = f[2].numbers()
    val clip = f[3].numbers()
    val turn = f[4].toFloat()
    val color = f[5].numbers()
    val fade = f[6].toFloat()
    val radius = f[7].toFloat()
    val border = f[8].line()
    val stroke = f[9].line()
    val gradient = f[10].takeIf { it.isNotEmpty() }?.split('|')
    val text = f[11].replace(Regex("\\\\(.)")) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }
    val style = f[12].takeIf { it.isNotEmpty() }?.split(',')
    val textStroke = f[13].line()
    val image = f[14].takeIf { it.isNotEmpty() }?.split('|')
    val bar = f[15].takeIf { it.isNotEmpty() }?.numbers()
    val solid get() = kind != "plain"
    val isButton get() = kind.startsWith("button")

    fun holds(x: Float, y: Float) = x >= box[0] && y >= box[1] && x < box[0] + box[2] && y < box[1] + box[3] &&
        x >= clip[0] && y >= clip[1] && x < clip[0] + clip[2] && y < clip[1] + clip[3]

    private fun String.line() = takeIf { it.isNotEmpty() }?.numbers()
}

/** A BillboardGui or SurfaceGui. */
class GuiPanel(f: List<String>, val items: List<GuiItem>, val source: String) {
    val id = f[1].toInt()
    val part = f[2].toInt()
    val billboard = f[0] == "=billboard"
    val offset = if (billboard) f[3].numbers() else FloatArray(3)
    val viewOffset = if (billboard) f[4].numbers() else FloatArray(3)
    val worldOffset = if (billboard) f[5].numbers() else FloatArray(3)
    val width = f[if (billboard) 6 else 4].toFloat()
    val height = f[if (billboard) 7 else 5].toFloat()
    val inStuds = billboard && f[8] == "1"
    val onTop = billboard && f[9] == "1"
    val maxDistance = if (billboard) f[10].toFloat() else 0f
    val face = if (billboard) -1 else f[3].toInt()
}

class GuiPage(val screen: List<GuiItem>, val panels: List<GuiPanel>) {
    /** The topmost thing at a point that would swallow a touch. */
    fun hit(x: Float, y: Float) = hit(screen, x, y)

    companion object {
        val EMPTY = GuiPage(emptyList(), emptyList())
        fun hit(items: List<GuiItem>, x: Float, y: Float) = items.lastOrNull { it.solid && it.holds(x, y) }

        fun parse(text: String): GuiPage {
            val screen = ArrayList<GuiItem>()
            val panels = ArrayList<GuiPanel>()
            var head: List<String>? = null
            var into = screen
            var from = 0
            var at = 0
            fun close() { head?.let { h -> runCatching { panels += GuiPanel(h, into, text.substring(from, min(at, text.length))) } } }
            for (line in text.lineSequence()) {
                if (line.startsWith("=")) {
                    close()
                    val f = line.split('\t')
                    if (f[0] == "=screen") { head = null; into = screen } else { head = f; into = ArrayList(); from = at }
                } else if (line.isNotEmpty()) {
                    runCatching { into += GuiItem(line.split('\t')) }
                }
                at += line.length + 1
            }
            close()
            return GuiPage(screen, panels)
        }
    }
}

/** Draws GuiItems on any canvas: the screen, or the picture stuck to a part. */
class GuiPainter(private val assets: RobloxAssets?) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val layouts = object : LinkedHashMap<String, StaticLayout>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, StaticLayout>?) = size > 200
    }

    fun draw(c: Canvas, items: List<GuiItem>, pressed: Int = 0) {
        for (g in items) {
            val b = g.box
            if (b[2] <= 0 || b[3] <= 0 || g.clip[2] <= 0 || g.clip[3] <= 0) continue
            c.save()
            c.clipRect(g.clip[0], g.clip[1], g.clip[0] + g.clip[2], g.clip[1] + g.clip[3])
            if (g.turn != 0f) c.rotate(g.turn, b[0] + b[2] / 2, b[1] + b[3] / 2)
            one(c, g, g.id == pressed && g.kind == "button+")
            c.restore()
        }
    }

    private fun one(c: Canvas, g: GuiItem, pressed: Boolean) {
        val r = RectF(g.box[0], g.box[1], g.box[0] + g.box[2], g.box[1] + g.box[3])
        if (g.fade < 1) {
            g.border?.let {
                paint.style = Paint.Style.FILL
                paint.color = argb(it, 1, 1 - g.fade)
                val o = RectF(r).apply { inset(-it[0], -it[0]) }
                c.drawRect(o.left, o.top, o.right, r.top, paint)
                c.drawRect(o.left, r.bottom, o.right, o.bottom, paint)
                c.drawRect(o.left, r.top, r.left, r.bottom, paint)
                c.drawRect(r.right, r.top, o.right, r.bottom, paint)
            }
            paint.style = Paint.Style.FILL
            val shade = if (pressed) 0.7f else 1f
            paint.color = argb(FloatArray(3) { g.color[it] * shade }, 0, 1 - g.fade)
            paint.shader = g.gradient?.let { shader(it, r, g.color, 1 - g.fade) }
            if (paint.shader != null) paint.alpha = 255
            c.drawRoundRect(r, g.radius, g.radius, paint)
            paint.shader = null
        }
        g.image?.let { image(c, it, r, g.radius) }
        g.stroke?.let {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = it[0]
            paint.color = argb(it, 1, 1 - it[4])
            val o = RectF(r).apply { inset(-it[0] / 2, -it[0] / 2) }
            c.drawRoundRect(o, if (g.radius > 0) g.radius + it[0] / 2 else 0f, if (g.radius > 0) g.radius + it[0] / 2 else 0f, paint)
            paint.style = Paint.Style.FILL
        }
        g.bar?.let { scrollBar(c, it, r) }
        if (g.text.isNotEmpty() && g.style != null) text(c, g, g.style, r)
    }

    private fun shader(g: List<String>, r: RectF, base: FloatArray, alpha: Float): Shader {
        val color = Track(g[1])
        val fade = Track(g[2])
        val a = Math.toRadians(g[0].toDouble())
        val dx = (kotlin.math.cos(a) * r.width() / 2).toFloat()
        val dy = (kotlin.math.sin(a) * r.height() / 2).toFloat()
        val n = 12
        val colors = IntArray(n + 1) { i ->
            val t = i / n.toFloat()
            argb(FloatArray(3) { base[it] * color.at(t, it + 1) }, 0, alpha * (1 - fade.at(t)))
        }
        return LinearGradient(r.centerX() - dx, r.centerY() - dy, r.centerX() + dx, r.centerY() + dy, colors, null, Shader.TileMode.CLAMP)
    }

    private fun image(c: Canvas, i: List<String>, r: RectF, radius: Float) {
        val alpha = 1 - i[2].toFloat()
        if (alpha <= 0) return
        val tint = i[1].numbers()
        val bmp: Bitmap? = assets?.picture(i[0])
        c.save()
        if (radius > 0) c.clipPath(Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) })
        if (bmp == null) {
            // not downloaded: a plain picture frame, so you can still see where it goes
            paint.style = Paint.Style.FILL
            paint.color = argb(tint, 0, alpha * 0.25f)
            c.drawRect(r, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = argb(tint, 0, alpha * 0.8f)
            val s = min(r.width(), r.height()) * 0.22f
            val p = Path().apply {
                moveTo(r.centerX() - s, r.centerY() + s * 0.7f)
                lineTo(r.centerX() - s * 0.2f, r.centerY() - s * 0.4f)
                lineTo(r.centerX() + s * 0.3f, r.centerY() + s * 0.25f)
                lineTo(r.centerX() + s * 0.6f, r.centerY() - s * 0.05f)
                lineTo(r.centerX() + s, r.centerY() + s * 0.7f)
                close()
            }
            c.drawPath(p, paint)
            c.drawCircle(r.centerX() + s * 0.5f, r.centerY() - s * 0.6f, s * 0.2f, paint)
            paint.style = Paint.Style.FILL
        } else {
            paint.color = argb(floatArrayOf(1f, 1f, 1f), 0, alpha)
            paint.isFilterBitmap = true
            if (tint.any { it < 0.999f }) paint.colorFilter = android.graphics.PorterDuffColorFilter(argb(tint, 0, 1f), android.graphics.PorterDuff.Mode.MULTIPLY)
            val m = Matrix()
            val sx = r.width() / bmp.width
            val sy = r.height() / bmp.height
            when (i.getOrElse(3) { "Stretch" }) {
                "Fit" -> { val s = min(sx, sy); m.setScale(s, s); m.postTranslate(r.centerX() - bmp.width * s / 2, r.centerY() - bmp.height * s / 2) }
                "Crop" -> { val s = max(sx, sy); m.setScale(s, s); m.postTranslate(r.centerX() - bmp.width * s / 2, r.centerY() - bmp.height * s / 2) }
                else -> { m.setScale(sx, sy); m.postTranslate(r.left, r.top) }
            }
            c.clipRect(r)
            c.drawBitmap(bmp, m, paint)
            paint.colorFilter = null
        }
        c.restore()
    }

    private fun scrollBar(c: Canvas, b: FloatArray, r: RectF) {
        val t = b[4]
        if (t <= 0 || b[8] == 0f) return
        paint.style = Paint.Style.FILL
        paint.color = argb(b, 5, 0.6f)
        if (b[1] > r.height() + 0.5f) {
            val h = max(r.height() * r.height() / b[1], t)
            val y = r.top + (r.height() - h) * (b[3] / (b[1] - r.height()))
            c.drawRoundRect(r.right - t, y, r.right, y + h, t / 2, t / 2, paint)
        }
        if (b[0] > r.width() + 0.5f) {
            val w = max(r.width() * r.width() / b[0], t)
            val x = r.left + (r.width() - w) * (b[2] / (b[0] - r.width()))
            c.drawRoundRect(x, r.bottom - t, x + w, r.bottom, t / 2, t / 2, paint)
        }
    }

    // style: r,g,b,fade,size,scaled,wrapped,rich,xalign,yalign,family,weight,italic,lineheight,padL,padR,padT,padB,maxSize
    private fun text(c: Canvas, g: GuiItem, s: List<String>, r: RectF) {
        val alpha = 1 - s[3].toFloat()
        val left = r.left + s[14].toFloat()
        val top = r.top + s[16].toFloat()
        val w = r.right - s[15].toFloat() - left
        val h = r.bottom - s[17].toFloat() - top
        if (w <= 0 || h <= 0) return
        val scaled = s[5] == "1"
        val wrap = scaled || s[6] == "1"
        val color = argb(floatArrayOf(s[0].toFloat(), s[1].toFloat(), s[2].toFloat()), 0, alpha)
        val key = g.text + "\u0000" + s.joinToString(",") + "\u0000" + w + "," + h
        val content: CharSequence = if (s[7] == "1") richText(g.text) else g.text
        val layout = layouts.getOrPut(key) {
            var size = s[4].toFloat()
            if (scaled) {
                var lo = 1f
                var hi = min(s[18].toFloat(), 100f)
                repeat(8) {
                    val mid = (lo + hi) / 2
                    val l = lay(content, s, mid, w, true)
                    if (l.height <= h && fitsWords(g.text, l)) lo = mid else hi = mid
                }
                size = lo
            }
            lay(content, s, size, w, wrap)
        }
        val y = top + when (s[9]) { "0" -> 0f; "2" -> h - layout.height; else -> (h - layout.height) / 2 }
        // text that doesn't wrap may run over both sides, so it is laid out in a wide box
        val x = if (wrap) left else when (s[8]) { "0" -> left; "1" -> left + w - layout.width; else -> left + (w - layout.width) / 2 }
        c.save()
        c.translate(x, y)
        g.textStroke?.let {
            if (alpha > 0) {
                layout.paint.style = Paint.Style.STROKE
                layout.paint.strokeWidth = it[0] * 2
                layout.paint.strokeJoin = Paint.Join.ROUND
                layout.paint.color = argb(it, 1, (1 - it[4]) * alpha)
                layout.draw(c)
                layout.paint.style = Paint.Style.FILL
            }
        }
        layout.paint.color = color
        layout.draw(c)
        c.restore()
    }

    private fun fitsWords(text: String, l: StaticLayout): Boolean {
        for (i in 0 until l.lineCount - 1) {
            val end = l.getLineEnd(i)
            if (end in 1 until text.length && !text[end - 1].isWhitespace() && l.text === text) return false
        }
        return true
    }

    private fun lay(text: CharSequence, s: List<String>, size: Float, width: Float, wrap: Boolean): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = size
        p.typeface = typeface(s[10], s[11].toInt(), s[12] == "1")
        val w = if (wrap) width.toInt().coerceAtLeast(1) else 4000
        val align = when (s[8]) {
            "0" -> Layout.Alignment.ALIGN_NORMAL
            "1" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_CENTER
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, p, w)
            .setAlignment(align).setIncludePad(false).setLineSpacing(0f, s[13].toFloat()).build()
    }

    private fun typeface(name: String, weight: Int, italic: Boolean): Typeface {
        val family = when {
            Regex("Code|Mono|Inconsolata").containsMatchIn(name) -> "monospace"
            Regex("Merriweather|Garamond|Antique|Fantasy|Bodoni|Times|Guru").containsMatchIn(name) -> "serif"
            Regex("Fredoka|Luckiest|Cartoon|Comic|Bangers|Patrick|Indie|Amatic|Creepster").containsMatchIn(name) -> "casual"
            Regex("Oswald|Bebas|Teko|Condensed|Arcade").containsMatchIn(name) -> "sans-serif-condensed"
            else -> "sans-serif"
        }
        val base = Typeface.create(family, Typeface.NORMAL)
        return if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, weight, italic)
        else Typeface.create(base, (if (weight >= 600) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0))
    }

    companion object {
        fun argb(c: FloatArray, at: Int, alpha: Float): Int {
            fun b(v: Float) = (v.coerceIn(0f, 1f) * 255 + 0.5f).toInt()
            return (b(alpha) shl 24) or (b(c[at]) shl 16) or (b(c[at + 1]) shl 8) or b(c[at + 2])
        }

        /** Roblox's rich text tags. */
        fun richText(s: String): CharSequence {
            val out = SpannableStringBuilder()
            val open = ArrayList<Pair<String, Pair<Int, List<Any>>>>()
            var at = 0
            for (m in Regex("<(/?)([a-zA-Z]+)([^>]*)>").findAll(s)) {
                out.append(plain(s.substring(at, m.range.first)))
                at = m.range.last + 1
                val tag = m.groupValues[2].lowercase()
                val rest = m.groupValues[3]
                if (tag == "br") {
                    out.append('\n')
                } else if (m.groupValues[1].isEmpty()) {
                    val spans: List<Any> = when (tag) {
                        "b" -> listOf(StyleSpan(Typeface.BOLD))
                        "i" -> listOf(StyleSpan(Typeface.ITALIC))
                        "u" -> listOf(UnderlineSpan())
                        "s" -> listOf(StrikethroughSpan())
                        "font" -> listOfNotNull(
                            Regex("color=[\"']([^\"']+)").find(rest)?.let { color(it.groupValues[1]) }?.let { ForegroundColorSpan(it) },
                            Regex("size=[\"'](\\d+)").find(rest)?.let { AbsoluteSizeSpan(it.groupValues[1].toInt()) },
                            Regex("weight=[\"'](bold|heavy|[6-9]00)").find(rest)?.let { StyleSpan(Typeface.BOLD) },
                        )
                        else -> emptyList()
                    }
                    open += tag to (out.length to spans)
                } else {
                    val i = open.indexOfLast { it.first == tag }
                    if (i >= 0) {
                        val (start, spans) = open.removeAt(i).second
                        for (sp in spans) out.setSpan(sp, start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            return out.append(plain(s.substring(at)))
        }

        private fun plain(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        private fun color(s: String): Int? {
            Regex("rgb\\((\\d+), *(\\d+), *(\\d+)\\)").find(s)?.let { m ->
                val (r, g, b) = m.groupValues.drop(1).map { it.toInt().coerceIn(0, 255) }
                return (255 shl 24) or (r shl 16) or (g shl 8) or b
            }
            return s.removePrefix("#").toLongOrNull(16)?.let { (it or 0xFF000000L).toInt() }
        }
    }
}
