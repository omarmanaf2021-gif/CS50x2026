package com.waraqati.app.export

import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.waraqati.app.core.*
import java.io.OutputStream

/** Typesets an exam on A4 pages. The same pages are used for the preview and for the (vector) PDF. */
class PageRenderer(private val exam: Exam, private val style: Style, private val regular: Typeface, private val bold: Typeface) {
    /** A box that is never split across pages. */
    private class Box(val height: Float, val keepWithNext: Boolean = false, val group: Int = 0, val draw: (Canvas, Float) -> Unit)

    private val rtl = exam.rtl
    private val pages: List<List<Pair<Float, Box>>> by lazy { paginate(boxes()) }
    val pageCount get() = pages.size

    private val left = MARGIN
    private val right = W - MARGIN
    private val width = right - left
    private val size = style.fontSize.toFloat()
    /** Gaps shrink with small type, so that it really saves paper; the lines pupils write on stay as they are. */
    private val gap = minOf(1f, size / 14f)

    private val look = style.look
    private val accent = if (look == Look.OFFICIAL) INK else style.color or 0xFF000000.toInt()
    /** The accent, mostly white. */
    private val tint = mix(accent, .07f); private val soft = mix(accent, .45f)
    private fun mix(c: Int, k: Float): Int {
        fun m(shift: Int) = (255 - (255 - (c shr shift and 255)) * k).toInt()
        return Color.rgb(m(16), m(8), m(0)) }
    private var group = 0

    private fun paint(s: Float = size, b: Boolean = false, ink: Int = INK) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = s; typeface = if (b) bold else regular; color = ink
    }

    private fun layout(text: String, w: Float, s: Float = size, b: Boolean = false, center: Boolean = false, ink: Int = INK): StaticLayout {
        val t = Bidi.digits(text, style.easternDigits || exam.eastern).let { if (rtl) Bidi.mark(it) else it }
        return StaticLayout.Builder.obtain(t, 0, t.length, paint(s, b, ink), w.toInt().coerceAtLeast(10))
            .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setLineSpacing(0f, 1.0f).setIncludePad(false).build()
    }

    private fun Canvas.put(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }

    /** x of a box of width [w] whose leading edge is [offset] from the leading margin (right side in Arabic). */
    private fun lead(offset: Float, w: Float) = if (rtl) right - offset - w else left + offset

    private fun boxes(): List<Box> {
        val out = ArrayList<Box>()
        header(out)
        for (b in exam.blocks) { val from = out.size; if (b.kind == Kind.QUESTION) group++ else if (b.kind == Kind.FOOTER) group = 0; when (b.kind) {
            Kind.TITLE, Kind.INFO -> {}
            Kind.QUESTION -> question(b, out)
            Kind.ITEM -> out += textBox(b.text, 14f, 3f)
            Kind.TEXT -> b.lines.forEach { out += textBox(it, 0f, 3f) }
            Kind.TRUE_FALSE -> {
                val t = textBox(b.text, 14f, 3f, width - 80)
                out += Box(t.height + 2f * gap) { c, y ->
                    t.draw(c, y)
                    val m = layout("(", 12f, size + 2 * gap); val n = layout(")", 12f, size + 2 * gap)
                    val x0 = lead(width - 64, 64f)
                    c.put(if (rtl) n else m, x0, y + 2); c.put(if (rtl) m else n, x0 + 52, y + 2)
                }
            }
            Kind.OPTIONS -> options(b, out)
            Kind.ANSWER -> repeat((b.text.toIntOrNull() ?: 1).coerceIn(1, 30)) {
                out += Box(26f) { c, y -> dotted(c, left, right, y + 20) }
            }
            Kind.TABLE -> table(b, out)
            Kind.FIGURE -> figure(b, out)
            Kind.FOOTER -> {
                val n = b.lines.size.coerceAtLeast(1); val w = width / n
                val ls = b.lines.map { layout(it, w - 8, size, true, true) }
                out += Box((ls.maxOfOrNull { it.height } ?: 0) + 22f) { c, y -> ls.forEachIndexed { i, l -> c.put(l, lead(i * w + 4, l.width.toFloat()), y + 16) } }
            }
        }; if (group > 0) for (i in from until out.size) out[i] = out[i].let { Box(it.height, it.keepWithNext, group, it.draw) } }
        return out
    }

    private fun textBox(text: String, indent0: Float, pad0: Float, width: Float = this.width): Box {
        val indent = indent0 * gap; val pad = pad0 * gap
        // hanging indent for "1- ..."
        val m = Regex("""^(\S{1,3}[-)])\s+(.*)$""", RegexOption.DOT_MATCHES_ALL).find(text)
        if (m == null) { val l = layout(text, width - indent); return Box(l.height + 2 * pad) { c, y -> c.put(l, lead(indent, l.width.toFloat()), y + pad) } }
        val hang = size * 1.9f
        val num = layout(if (rtl) m.groupValues[1].replace("-", " -").trim() else m.groupValues[1], hang); val l = layout(m.groupValues[2], width - indent - hang)
        return Box(l.height + 2 * pad) { c, y -> c.put(num, lead(indent, num.width.toFloat()), y + pad); c.put(l, lead(indent + hang, l.width.toFloat()), y + pad) }
    }

    private fun header(out: MutableList<Box>) {
        val h = HeaderModel.of(exam, style); val white = look == Look.MODERN; val ink = if (white) Color.WHITE else INK
        val side = if (h.start.isEmpty() && h.end.isEmpty()) width * 0.12f else width * 0.31f; val mid = width - 2 * side; val inset = if (white || look == Look.OFFICIAL || look == Look.FRIENDLY) 8f else 2f
        val start = h.start.map { layout(it, side - 4 - inset, maxOf(size - 1, 5f), true, ink = ink) }
        val end = h.end.map { layout(it, side - 4 - inset, maxOf(size - 1, 5f), true, ink = ink) }
        val basmala = h.basmala?.let { layout(it, mid, size, true, true, ink) }
        val title = layout(h.title, mid - 20, size + if (look == Look.ELEGANT) 7 else 4, true, true, when (look) { Look.MODERN -> Color.WHITE; Look.ELEGANT, Look.FRIENDLY -> accent; else -> INK })
        val sideH = maxOf(start.sumOf { it.height + 3 }, end.sumOf { it.height + 3 })
        val midH = (basmala?.height ?: 0) + 8 + title.height + 14
        val hh = maxOf(sideH, midH) + 8f + if (white || look == Look.FRIENDLY) 10f else 0f
        out += Box(hh + 8) { c, y ->
            val all = RectF(left, y, right, y + hh)
            when (look) {
                Look.MODERN -> { c.drawRoundRect(all, 10f, 10f, fill(accent)); }
                Look.OFFICIAL -> { c.drawRect(all, stroke(1.2f)); c.drawLine(left + side, y, left + side, y + hh, stroke(.8f)); c.drawLine(right - side, y, right - side, y + hh, stroke(.8f)) }
                Look.FRIENDLY -> { c.drawRoundRect(all, 16f, 16f, fill(tint)); c.drawRoundRect(all, 16f, 16f, stroke(1.4f, accent, true)); val ty = y + (hh + midH) / 2 - 7 - title.height / 2f; val half = title.getLineWidth(0) / 2 + 16; val m = left + side + mid / 2; if (half + 8 < mid / 2) { star(c, m - half, ty, 7f); star(c, m + half, ty, 7f) } }
                else -> {}
            }
            fun column(ls: List<StaticLayout>, offset: Float) { var yy = y + (hh - ls.sumOf { it.height + 3 }) / 2; ls.forEach { c.put(it, lead(offset, it.width.toFloat()), yy); yy += it.height + 3 } }
            column(start, inset); column(end, side + mid + if (look == Look.OFFICIAL) 8 else 2)
            var yy = y + (hh - midH) / 2
            val mx = left + side
            basmala?.let { c.put(it, mx, yy); yy += it.height + 8 }
            if (look == Look.CLASSIC || look == Look.BOXES) { val r = RectF(mx + 4, yy, mx + mid - 4, yy + title.height + 12)
                c.drawRoundRect(r, 8f, 8f, fill(tint)); c.drawRoundRect(r, 8f, 8f, stroke(1.1f, if (look == Look.BOXES) accent else INK)) }
            c.put(title, mx + 10, yy + 6)
            when (look) {
                Look.CLASSIC -> { c.drawLine(left, y + hh + 1, right, y + hh + 1, stroke(1.8f)); c.drawLine(left, y + hh + 4, right, y + hh + 4, stroke(0.6f)) }
                Look.ELEGANT -> { val m = (left + right) / 2; c.drawLine(left, y + hh + 2, m - 12, y + hh + 2, stroke(.7f, accent)); c.drawLine(m + 12, y + hh + 2, right, y + hh + 2, stroke(.7f, accent))
                    c.drawPath(Path().apply { moveTo(m, y + hh - 3); lineTo(m + 5, y + hh + 2); lineTo(m, y + hh + 7); lineTo(m - 5, y + hh + 2); close() }, fill(accent)) }
                else -> {}
            }
        }
        h.name?.let { n ->
            val l = layout(n.substringBefore(':') + ": " + n.substringAfter(':').trim().takeIf { it.any { c -> c.isLetter() } }.orEmpty(), width, size, true)
            out += Box(l.height + 14f) { c, y ->
                c.put(l, left, y + 6)
                val used = l.getLineWidth(0) + 6
                if (n.trimEnd().endsWith(".")) { val x0 = lead(used, width * 0.6f - used); dotted(c, x0, x0 + width * 0.6f - used, y + 6 + l.getLineBaseline(0)) }
            }
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float) = c.drawPath(Path().apply {
        for (i in 0 until 10) { val a = -Math.PI / 2 + i * Math.PI / 5; val q = if (i % 2 == 0) r else r * .45f; val px = x + q * Math.cos(a).toFloat(); val py = y + q * Math.sin(a).toFloat(); if (i == 0) moveTo(px, py) else lineTo(px, py) }; close()
    }, fill(accent))

    private fun question(b: Block, out: MutableList<Box>) {
        val solid = look == Look.MODERN; val ink = when (look) { Look.MODERN -> Color.WHITE; Look.ELEGANT, Look.FRIENDLY -> accent; else -> INK }
        val badge = if (b.marks.isEmpty()) null else layout(b.marks, 74f, maxOf(size - 1.5f, 5f), true, true, if (look == Look.CLASSIC || look == Look.OFFICIAL) INK else accent)
        val start = if (look == Look.FRIENDLY) 24f else if (look == Look.OFFICIAL || look == Look.ELEGANT) 2f else 10f
        val l = layout(b.text, width - 6 - start - if (badge != null) 88 else 0, size + if (look == Look.ELEGANT) 1.5f else .5f, true, ink = ink)
        val h = maxOf(l.height, badge?.height ?: 0) + 10f * gap
        out += Box(h + 14 * gap, keepWithNext = true) { c, y ->
            val r = RectF(left, y + 9 * gap, right, y + 9 * gap + h)
            when (look) {
                Look.CLASSIC -> { c.drawRoundRect(r, 5f, 5f, fill(tint)); c.drawRect(if (rtl) RectF(right - 3.5f, r.top, right, r.bottom) else RectF(left, r.top, left + 3.5f, r.bottom), fill(accent)) }
                Look.OFFICIAL -> c.drawLine(left, r.bottom, right, r.bottom, stroke(1.1f))
                Look.MODERN -> c.drawRoundRect(r, h / 2, h / 2, fill(accent))
                Look.ELEGANT -> { c.drawLine(left, r.bottom, right, r.bottom, stroke(.5f, soft)); val w = width * .16f; val x = lead(0f, w); c.drawLine(x, r.bottom, x + w, r.bottom, stroke(2f, accent)) }
                Look.FRIENDLY -> { c.drawRoundRect(r, h / 2.2f, h / 2.2f, fill(tint)); c.drawRoundRect(r, h / 2.2f, h / 2.2f, stroke(1.2f, accent)); star(c, lead(13f, 0f), r.centerY(), 5f * gap + 1) }
                Look.BOXES -> c.drawRect(RectF(left - 7, r.top - 4 * gap, right + 7, r.bottom), fill(tint))
            }
            c.put(l, lead(start, l.width.toFloat()), r.top + (h - l.height) / 2)
            if (badge != null) {
                val x = lead(width - 80, 76f)
                val rr = RectF(x, r.centerY() - badge.height / 2f - 3 * gap, x + 76, r.centerY() + badge.height / 2f + 3 * gap)
                when (look) {
                    Look.CLASSIC -> { c.drawRoundRect(rr, 9f, 9f, fill(Color.WHITE)); c.drawRoundRect(rr, 9f, 9f, stroke(0.8f)) }
                    Look.OFFICIAL -> c.drawRect(rr, stroke(.8f))
                    Look.ELEGANT -> {}
                    else -> { c.drawRoundRect(rr, rr.height() / 2, rr.height() / 2, fill(Color.WHITE)); if (!solid) c.drawRoundRect(rr, rr.height() / 2, rr.height() / 2, stroke(.8f, accent)) }
                }
                c.put(badge, x + 1, r.centerY() - badge.height / 2f)
            }
        }
    }

    private fun options(b: Block, out: MutableList<Box>) {
        val opts = b.lines.mapIndexed { i, t -> "${ExamParser.optionLetter(i, rtl)}) $t" }
        val inner = width - 34
        val pt = paint()
        var cols = Grid.columns(b.lines)
        while (cols > 1 && opts.any { pt.measureText(it) > inner / cols - 6 }) cols = if (cols > 2) 2 else 1
        for (row in opts.chunked(cols)) {
            val ls = row.map { layout(it, inner / cols - 4) }
            out += Box(ls.maxOf { it.height } + 7f * gap) { c, y -> ls.forEachIndexed { i, l -> c.put(l, lead(34 + i * inner / cols, l.width.toFloat()), y + 2) } }
        }
    }

    private fun table(b: Block, out: MutableList<Box>) {
        val rows = b.lines.map { r -> r.split('|').map { it.trim() } }
        val n = rows.maxOf { it.size }; val cw = width / n
        rows.forEachIndexed { ri, r ->
            val ls = List(n) { layout(r.getOrElse(it) { "" }, cw - 10, size, ri == 0, true, if (ri == 0 && look == Look.MODERN) Color.WHITE else INK) }
            val h = maxOf(ls.maxOf { it.height } + 12f * gap, 28f * gap)
            out += Box(h) { c, y ->
                for (i in 0 until n) {
                    val x = lead(i * cw, cw); val rect = RectF(x, y, x + cw, y + h)
                    if (ri == 0) c.drawRect(rect, fill(if (look == Look.MODERN) accent else tint)); c.drawRect(rect, stroke(0.8f, if (look == Look.CLASSIC || look == Look.OFFICIAL) INK else soft))
                    c.put(ls[i], x + 5, y + (h - ls[i].height) / 2)
                }
            }
        }
        out += Box(8f) { _, _ -> }
    }

    private fun figure(b: Block, out: MutableList<Box>) {
        val s = b.size / 100f
        b.shape?.let { shape ->
            val a = Shapes.aspect(shape); val w = if (a > 3) width * minOf(1f, .8f * s) else minOf(150f * s * a, width); val h = w / a; val t = maxOf(size * .95f, 7f)
            out += Box(h + 10) { c, y -> val x = left + (width - w) / 2; Shapes.draw(c, shape, RectF(x, y + 5, x + w, y + 5 + h), t, bold, style.easternDigits || exam.eastern) }
            return
        }
        val bmp = b.image?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return
        val k = minOf(minOf(width * .62f * s, width) / bmp.width, 210f * s / bmp.height)
        val w = bmp.width * k; val h = bmp.height * k
        out += Box(h + 14) { c, y -> val x = left + (width - w) / 2; c.drawBitmap(bmp, null, RectF(x, y + 7, x + w, y + 7 + h), Paint(Paint.FILTER_BITMAP_FLAG)) }
    }

    private fun paginate(boxes: List<Box>): List<List<Pair<Float, Box>>> {
        val out = ArrayList<MutableList<Pair<Float, Box>>>(); out += ArrayList<Pair<Float, Box>>()
        var y = TOP
        boxes.forEachIndexed { i, b ->
            val need = b.height + if (b.keepWithNext) boxes.getOrNull(i + 1)?.height ?: 0f else 0f
            if (y + need > BOTTOM && out.last().isNotEmpty()) { out += ArrayList<Pair<Float, Box>>(); y = TOP }
            out.last() += y to b; y += b.height
        }
        return out
    }

    fun draw(c: Canvas, page: Int) {
        c.drawColor(Color.WHITE)
        if (style.frame) when (look) {
            Look.CLASSIC -> { c.drawRect(RectF(20f, 20f, W - 20, H - 20), stroke(1.6f)); c.drawRect(RectF(23.5f, 23.5f, W - 23.5f, H - 23.5f), stroke(0.5f)) }
            Look.OFFICIAL -> c.drawRect(RectF(22f, 22f, W - 22, H - 22), stroke(1f))
            Look.MODERN -> { c.drawRect(RectF(0f, 0f, W, 9f), fill(accent)); c.drawRect(RectF(0f, H - 9, W, H), fill(accent)) }
            Look.ELEGANT -> for ((x, dx) in listOf(20f to 1, W - 20 to -1)) for ((yy, dy) in listOf(20f to 1, H - 20 to -1)) { val p = stroke(1.1f, accent); c.drawLine(x, yy, x + 46 * dx, yy, p); c.drawLine(x, yy, x, yy + 46 * dy, p); c.drawLine(x + 5 * dx, yy + 5 * dy, x + 30 * dx, yy + 5 * dy, stroke(.5f, accent)); c.drawLine(x + 5 * dx, yy + 5 * dy, x + 5 * dx, yy + 30 * dy, stroke(.5f, accent)) }
            Look.BOXES -> c.drawRoundRect(RectF(20f, 20f, W - 20, H - 20), 10f, 10f, stroke(1.2f, accent))
            Look.FRIENDLY -> { c.drawRoundRect(RectF(20f, 20f, W - 20, H - 20), 20f, 20f, stroke(2f, accent, true)); for (x in listOf(24f, W - 24)) for (yy in listOf(24f, H - 24)) { c.drawCircle(x, yy, 13f, fill(Color.WHITE)); star(c, x, yy, 10f) } }
        }
        if (look == Look.BOXES) for ((g, bs) in pages[page].groupBy { it.second.group }) if (g > 0) {
            val first = bs.first(); val top = first.first + if (first.second.keepWithNext) 5 * gap else -2f; val end = bs.last().let { it.first + it.second.height } + 3 * gap
            c.drawRect(RectF(left - 7, top, right + 7, end), stroke(1f, accent))
        }
        for ((y, b) in pages[page]) b.draw(c, y)
        val n = layout(if (rtl) "صفحة ${page + 1} من $pageCount" else "Page ${page + 1} of $pageCount", width, 9f, center = true)
        c.put(n, left, H - 38)
    }

    fun bitmap(page: Int, widthPx: Int): Bitmap {
        val k = widthPx / W
        return Bitmap.createBitmap(widthPx, (H * k).toInt(), Bitmap.Config.ARGB_8888).also { Canvas(it).apply { scale(k, k); draw(this, page) } }
    }

    fun writePdf(out: OutputStream) {
        val doc = PdfDocument()
        try {
            repeat(pageCount) { i ->
                val p = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), i + 1).create())
                draw(p.canvas, i); doc.finishPage(p)
            }
            doc.writeTo(out)
        } finally { doc.close() }
    }

    private fun stroke(w: Float, ink: Int = INK, dashed: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = w; color = ink; if (dashed) pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f) }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL; color = c }
    private fun dotted(c: Canvas, x0: Float, x1: Float, y: Float) { var x = x0; val p = fill(0xFF777777.toInt()); while (x < x1) { c.drawCircle(x, y, 0.55f, p); x += 3.2f } }

    companion object {
        const val W = 595f; const val H = 842f
        private const val MARGIN = 40f
        private const val TOP = 36f
        private const val BOTTOM = 794f
        private const val INK = 0xFF15181E.toInt()
    }
}
