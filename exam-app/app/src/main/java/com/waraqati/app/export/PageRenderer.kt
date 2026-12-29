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
    private class Box(val height: Float, val keepWithNext: Boolean = false, val draw: (Canvas, Float) -> Unit)

    private val rtl = exam.rtl
    private val pages: List<List<Pair<Float, Box>>> by lazy { paginate(boxes()) }
    val pageCount get() = pages.size

    private val left = MARGIN
    private val right = W - MARGIN
    private val width = right - left
    private val size = style.fontSize.toFloat()
    /** Gaps shrink with small type, so that it really saves paper; the lines pupils write on stay as they are. */
    private val gap = minOf(1f, size / 14f)

    private fun paint(s: Float = size, b: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = s; typeface = if (b) bold else regular; color = INK
    }

    private fun layout(text: String, w: Float, s: Float = size, b: Boolean = false, center: Boolean = false): StaticLayout {
        val t = Bidi.digits(text, style.easternDigits || exam.eastern).let { if (rtl) Bidi.mark(it) else it }
        return StaticLayout.Builder.obtain(t, 0, t.length, paint(s, b), w.toInt().coerceAtLeast(10))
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
        for (b in exam.blocks) when (b.kind) {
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
        }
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
        val h = HeaderModel.of(exam, style)
        val side = if (h.start.isEmpty() && h.end.isEmpty()) width * 0.12f else width * 0.31f; val mid = width - 2 * side
        val start = h.start.map { layout(it, side - 4, maxOf(size - 1, 5f), true) }
        val end = h.end.map { layout(it, side - 4, maxOf(size - 1, 5f), true) }
        val basmala = h.basmala?.let { layout(it, mid, size, true, true) }
        val title = layout(h.title, mid - 20, size + 4, true, true)
        val sideH = maxOf(start.sumOf { it.height + 3 }, end.sumOf { it.height + 3 })
        val midH = (basmala?.height ?: 0) + 8 + title.height + 14
        val hh = maxOf(sideH, midH) + 8f
        out += Box(hh + 8) { c, y ->
            fun column(ls: List<StaticLayout>, offset: Float) { var yy = y + (hh - ls.sumOf { it.height + 3 }) / 2; ls.forEach { c.put(it, lead(offset, it.width.toFloat()), yy); yy += it.height + 3 } }
            column(start, 2f); column(end, side + mid + 2)
            var yy = y + (hh - midH) / 2
            val mx = left + side
            basmala?.let { c.put(it, mx, yy); yy += it.height + 8 }
            val r = RectF(mx + 4, yy, mx + mid - 4, yy + title.height + 12)
            c.drawRoundRect(r, 8f, 8f, fill(SHADE)); c.drawRoundRect(r, 8f, 8f, stroke(1.1f))
            c.put(title, mx + 10, yy + 6)
            c.drawLine(left, y + hh + 1, right, y + hh + 1, stroke(1.8f)); c.drawLine(left, y + hh + 4, right, y + hh + 4, stroke(0.6f))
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

    private fun question(b: Block, out: MutableList<Box>) {
        val badge = if (b.marks.isEmpty()) null else layout(b.marks, 74f, maxOf(size - 1.5f, 5f), true, true)
        val l = layout(b.text, width - 16 - if (badge != null) 88 else 0, size + 0.5f, true)
        val h = maxOf(l.height, badge?.height ?: 0) + 10f * gap
        out += Box(h + 14 * gap, keepWithNext = true) { c, y ->
            val r = RectF(left, y + 9 * gap, right, y + 9 * gap + h)
            c.drawRoundRect(r, 5f, 5f, fill(SHADE))
            c.drawRect(if (rtl) RectF(right - 3.5f, r.top, right, r.bottom) else RectF(left, r.top, left + 3.5f, r.bottom), fill(ACCENT))
            c.put(l, lead(10f, l.width.toFloat()), r.top + (h - l.height) / 2)
            if (badge != null) {
                val x = lead(width - 80, 76f)
                val rr = RectF(x, r.centerY() - badge.height / 2f - 3 * gap, x + 76, r.centerY() + badge.height / 2f + 3 * gap)
                c.drawRoundRect(rr, 9f, 9f, fill(Color.WHITE)); c.drawRoundRect(rr, 9f, 9f, stroke(0.8f))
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
            val ls = List(n) { layout(r.getOrElse(it) { "" }, cw - 10, size, ri == 0, true) }
            val h = maxOf(ls.maxOf { it.height } + 12f * gap, 28f * gap)
            out += Box(h) { c, y ->
                for (i in 0 until n) {
                    val x = lead(i * cw, cw); val rect = RectF(x, y, x + cw, y + h)
                    if (ri == 0) c.drawRect(rect, fill(SHADE)); c.drawRect(rect, stroke(0.8f))
                    c.put(ls[i], x + 5, y + (h - ls[i].height) / 2)
                }
            }
        }
        out += Box(8f) { _, _ -> }
    }

    private fun figure(b: Block, out: MutableList<Box>) {
        val bmp = b.image?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return
        val k = minOf(width * 0.62f / bmp.width, 210f / bmp.height)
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
        if (style.frame) { c.drawRect(RectF(20f, 20f, W - 20, H - 20), stroke(1.6f)); c.drawRect(RectF(23.5f, 23.5f, W - 23.5f, H - 23.5f), stroke(0.5f)) }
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

    private fun stroke(w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = w; color = INK }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL; color = c }
    private fun dotted(c: Canvas, x0: Float, x1: Float, y: Float) { var x = x0; val p = fill(0xFF777777.toInt()); while (x < x1) { c.drawCircle(x, y, 0.55f, p); x += 3.2f } }

    companion object {
        const val W = 595f; const val H = 842f
        private const val MARGIN = 40f
        private const val TOP = 36f
        private const val BOTTOM = 794f
        private const val INK = 0xFF15181E.toInt()
        private const val SHADE = 0xFFEEF1F7.toInt()
        private const val ACCENT = 0xFF1F3A6E.toInt()
    }
}
