package com.waraqati.app.export

import android.graphics.*
import android.text.TextPaint
import com.waraqati.app.core.ShapeSpec
import java.io.ByteArrayOutputStream
import kotlin.math.*

/** Draws geometric figures as lines, sharp at any size in the PDF. */
object Shapes {
    private const val INK = 0xFF15181E.toInt()

    /** Width divided by height. */
    fun aspect(s: ShapeSpec): Float = when (s.type) { ShapeSpec.Type.NUMBER_LINE -> 6f; ShapeSpec.Type.ANGLE, ShapeSpec.Type.TRAPEZOID, ShapeSpec.Type.PARALLELOGRAM, ShapeSpec.Type.RECTANGLE, ShapeSpec.Type.CUBOID -> 1.5f
        ShapeSpec.Type.TRIANGLE -> 1.3f; ShapeSpec.Type.CYLINDER, ShapeSpec.Type.CONE -> .85f; else -> 1f }

    fun png(s: ShapeSpec, width: Int, font: Typeface): ByteArray {
        val h = (width / aspect(s)).roundToInt(); val b = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(Color.WHITE); draw(c, s, RectF(0f, 0f, width.toFloat(), h.toFloat()), width / 15f * if (s.type == ShapeSpec.Type.NUMBER_LINE) .6f else 1f, font)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    fun draw(c: Canvas, s: ShapeSpec, box: RectF, text: Float, font: Typeface, eastern: Boolean = false) = Pen(c, s, box, text, font, eastern).draw()

    private class Pen(val c: Canvas, val s: ShapeSpec, box: RectF, val text: Float, font: Typeface, val eastern: Boolean) {
        private val pad = text * 2.1f
        private val r = RectF(box.left + pad, box.top + pad, box.right - pad, box.bottom - pad)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(.9f, text * .1f); color = INK; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val dash = Paint(line).apply { pathEffect = DashPathEffect(floatArrayOf(text * .4f, text * .35f), 0f); strokeWidth = line.strokeWidth * .8f }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
        private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = text; typeface = font; color = INK; textAlign = Paint.Align.CENTER }

        private fun p(x: Float, y: Float) = PointF(r.left + x * r.width(), r.top + y * r.height())
        private fun say(t: String, x: Float, y: Float) {
            if (t.isEmpty()) return
            val d = if (eastern) t.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("") else t
            c.drawText(d, x, y - (ink.ascent() + ink.descent()) / 2, ink)
        }
        private fun seg(a: PointF, b: PointF, q: Paint = line) = c.drawLine(a.x, a.y, b.x, b.y, q)
        private fun point(i: Int) = s.points.getOrElse(i) { "" }
        private fun side(i: Int) = s.sides.getOrElse(i) { "" }

        /** Corners get their letters outside, and each side its measure. */
        private fun polygon(v: List<PointF>, label: Boolean = true) {
            v.indices.forEach { seg(v[it], v[(it + 1) % v.size]) }; if (label) labels(v)
        }
        private fun labels(v: List<PointF>) {
            val cx = v.map { it.x }.average().toFloat(); val cy = v.map { it.y }.average().toFloat()
            v.forEachIndexed { i, a ->
                val d = hypot(a.x - cx, a.y - cy).coerceAtLeast(1f); say(point(i), a.x + (a.x - cx) / d * text * .95f, a.y + (a.y - cy) / d * text * .95f)
                val b = v[(i + 1) % v.size]; var nx = b.y - a.y; var ny = a.x - b.x; val n = hypot(nx, ny).coerceAtLeast(1f); val mx = (a.x + b.x) / 2; val my = (a.y + b.y) / 2
                if (nx * (mx - cx) + ny * (my - cy) < 0) { nx = -nx; ny = -ny }
                val t = side(i); val away = text * .4f + abs(nx / n) * ink.measureText(t) / 2 + abs(ny / n) * text * .65f; say(t, mx + nx / n * away, my + ny / n * away)
            }
        }
        private fun corner(o: PointF, a: PointF, b: PointF) {
            val q = text * .7f; fun to(t: PointF): PointF { val d = hypot(t.x - o.x, t.y - o.y); return PointF((t.x - o.x) / d * q, (t.y - o.y) / d * q) }
            val u = to(a); val w = to(b); c.drawPath(Path().apply { moveTo(o.x + u.x, o.y + u.y); lineTo(o.x + u.x + w.x, o.y + u.y + w.y); lineTo(o.x + w.x, o.y + w.y) }, line)
        }
        private fun regular(n: Int) { val R = min(r.width(), r.height()) / 2; val turn = if (n % 2 == 0) PI / n else 0.0
            polygon(List(n) { val a = -PI / 2 + turn - 2 * PI * it / n; PointF(r.centerX() + R * cos(a).toFloat(), r.centerY() + R * sin(a).toFloat()) }) }
        private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, q: Paint = line) = c.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), q)
        /** Front half solid, back half dashed. */
        private fun ring(cx: Float, cy: Float, rx: Float, ry: Float) { val o = RectF(cx - rx, cy - ry, cx + rx, cy + ry); c.drawArc(o, 0f, 180f, false, line); c.drawArc(o, 180f, 180f, false, dash) }
        private fun arrow(at: PointF, dx: Float, dy: Float) { val q = text * .5f
            c.drawPath(Path().apply { moveTo(at.x, at.y); lineTo(at.x - dx * q - dy * q * .45f, at.y - dy * q + dx * q * .45f); lineTo(at.x - dx * q + dy * q * .45f, at.y - dy * q - dx * q * .45f); close() }, dot) }

        fun draw() {
            when (s.type) {
                ShapeSpec.Type.TRIANGLE -> polygon(listOf(p(.36f, 0f), p(0f, 1f), p(1f, 1f)))
                ShapeSpec.Type.RIGHT_TRIANGLE -> { val v = listOf(p(0f, 0f), p(0f, 1f), p(1f, 1f)); polygon(v); corner(v[1], v[0], v[2]) }
                ShapeSpec.Type.EQUILATERAL -> regular(3)
                ShapeSpec.Type.SQUARE, ShapeSpec.Type.RECTANGLE -> { val v = listOf(p(0f, 0f), p(0f, 1f), p(1f, 1f), p(1f, 0f)); polygon(v); corner(v[1], v[0], v[2]) }
                ShapeSpec.Type.PARALLELOGRAM -> polygon(listOf(p(.25f, 0f), p(0f, 1f), p(.75f, 1f), p(1f, 0f)))
                ShapeSpec.Type.TRAPEZOID -> polygon(listOf(p(.24f, 0f), p(0f, 1f), p(1f, 1f), p(.7f, 0f)))
                ShapeSpec.Type.RHOMBUS -> polygon(listOf(p(.5f, 0f), p(.12f, .5f), p(.5f, 1f), p(.88f, .5f)))
                ShapeSpec.Type.PENTAGON -> regular(5)
                ShapeSpec.Type.HEXAGON -> regular(6)
                ShapeSpec.Type.CIRCLE -> { val R = min(r.width(), r.height()) / 2; val o = PointF(r.centerX(), r.centerY()); ellipse(o.x, o.y, R, R); c.drawCircle(o.x, o.y, text * .13f, dot); say(point(0), o.x - text * .5f, o.y + text * .75f)
                    if (side(0).isNotEmpty() || point(1).isNotEmpty()) { val e = PointF(o.x + R, o.y); seg(o, e); say(side(0), (o.x + e.x) / 2, o.y - text); say(point(1), e.x + text * .8f, e.y) } }
                ShapeSpec.Type.ANGLE -> angle()
                ShapeSpec.Type.NUMBER_LINE -> numberLine()
                ShapeSpec.Type.AXES -> axes()
                ShapeSpec.Type.CUBE, ShapeSpec.Type.CUBOID -> { val d = .26f; val dy = if (s.type == ShapeSpec.Type.CUBE) d else .32f
                    val f = listOf(p(0f, dy), p(0f, 1f), p(1 - d, 1f), p(1 - d, dy)); val b = listOf(p(d, 0f), p(d, 1 - dy), p(1f, 1 - dy), p(1f, 0f)); polygon(f, false)
                    seg(b[0], b[3]); seg(b[3], b[2]); seg(f[0], b[0]); seg(f[3], b[3]); seg(f[2], b[2]); seg(b[0], b[1], dash); seg(b[1], b[2], dash); seg(f[1], b[1], dash)
                    say(side(0), (f[1].x + f[2].x) / 2, f[1].y + text * .85f); say(side(1), (f[2].x + b[2].x) / 2 + text * (.6f + side(1).length * .22f), (f[2].y + b[2].y) / 2 + text * .4f); say(side(2), f[0].x - text * (.4f + side(2).length * .22f), (f[0].y + f[1].y) / 2) }
                ShapeSpec.Type.CYLINDER -> { val ry = r.height() * .12f; val rx = r.width() * .42f; val x = r.centerX(); val t = r.top + ry; val b = r.bottom - ry
                    ellipse(x, t, rx, ry); ring(x, b, rx, ry); c.drawLine(x - rx, t, x - rx, b, line); c.drawLine(x + rx, t, x + rx, b, line); base(x, b, rx, ry + text * .75f); say(side(1), x + rx + text * (.4f + side(1).length * .22f), (t + b) / 2) }
                ShapeSpec.Type.CONE -> { val ry = r.height() * .12f; val rx = r.width() * .46f; val x = r.centerX(); val b = r.bottom - ry
                    ring(x, b, rx, ry); c.drawLine(x - rx, b, x, r.top, line); c.drawLine(x + rx, b, x, r.top, line); base(x, b, rx, ry + text * .75f); c.drawLine(x, r.top, x, b, dash); say(side(1), x - text * (.3f + side(1).length * .22f), (r.top + b) / 2 + text) }
                ShapeSpec.Type.SPHERE -> { val R = min(r.width(), r.height()) / 2; val x = r.centerX(); val y = r.centerY(); ellipse(x, y, R, R); ring(x, y, R, R * .28f); base(x, y, R, -R * .25f - text * .85f) }
                ShapeSpec.Type.PYRAMID -> { val a = p(.5f, 0f); val v = listOf(p(0f, .82f), p(.62f, 1f), p(1f, .74f), p(.38f, .58f)); seg(v[0], v[1]); seg(v[1], v[2]); seg(v[2], v[3], dash); seg(v[3], v[0], dash); for (i in 0..2) seg(a, v[i]); seg(a, v[3], dash)
                    say(point(0), a.x, a.y - text * .9f); say(side(0), (v[0].x + v[1].x) / 2, (v[0].y + v[1].y) / 2 + text); say(side(1), a.x - r.width() * .3f - text * side(1).length * .2f, r.top + r.height() * .4f) }
            }
        }
        /** Centre and radius of a round base; the measure goes [away] from the line, clear of the curves. */
        private fun base(x: Float, y: Float, R: Float, away: Float) { c.drawCircle(x, y, text * .12f, dot); if (side(0).isNotEmpty()) { c.drawLine(x, y, x + R, y, dash); say(side(0), x + R / 2, y + away) } }

        private fun angle() {
            val deg = (Regex("[0-9٠-٩]+").find(side(0))?.value?.map { it.digitToInt() }?.fold(0) { a, d -> a * 10 + d } ?: 50).coerceIn(5, 180)
            val a = deg * PI / 180; val o = p(if (deg > 90) .5f else .1f, .95f); val e = p(1f, .95f); val R = min(e.x - o.x, r.height() * .95f)
            val u = PointF(o.x + R * cos(a).toFloat(), o.y - R * sin(a).toFloat()); seg(o, e); seg(o, u); arrow(e, 1f, 0f); arrow(u, cos(a).toFloat(), -sin(a).toFloat())
            if (deg == 90) corner(o, u, e) else { val q = text * 1.7f; c.drawArc(RectF(o.x - q, o.y - q, o.x + q, o.y + q), -deg.toFloat(), deg.toFloat(), false, line) }
            say(side(0), o.x + text * 3.1f * cos(a / 2).toFloat() + text * .3f, o.y - text * 2.7f * sin(a / 2).toFloat() - if (deg < 35) text * .2f else 0f)
            say(point(0), u.x + text * .9f, u.y); say(point(1), o.x - text * .5f, o.y + text * .9f); say(point(2), e.x, e.y + text)
        }

        private fun range(): IntRange { val (a, b) = s.range; return a..b }
        /** With ٠١٢٣ the sign stands to the right of its number, as in the exam's text. */
        private fun mark(n: Int) = if (n >= 0) "$n" else if (eastern) "\u202D${-n}-\u202C" else "\u200E-${-n}"
        private fun numberLine() {
            val q = range(); val y = r.centerY(); val x0 = r.left; val x1 = r.right; val step = (x1 - x0) / (q.last - q.first + 1.2f); val o = x0 + step * .6f
            seg(PointF(x0, y), PointF(x1, y)); arrow(PointF(x1, y), 1f, 0f); arrow(PointF(x0, y), -1f, 0f)
            val every = max(1, ceil(text * 1.9f / step).toInt())
            for (n in q) { val x = o + (n - q.first) * step; c.drawLine(x, y - text * .32f, x, y + text * .32f, line); if ((n - q.first) % every == 0) say(mark(n), x, y + text * 1.05f) }
            for (n in s.marks) if (n in q) c.drawCircle(o + (n - q.first) * step, y, text * .3f, dot)
        }
        private fun axes() {
            val q = range(); val n = q.last - q.first; val side = min(r.width(), r.height()); val step = side / n; val x0 = r.centerX() - side / 2; val y0 = r.centerY() + side / 2
            fun x(v: Int) = x0 + (v - q.first) * step
            fun y(v: Int) = y0 - (v - q.first) * step
            val grid = Paint(line).apply { strokeWidth = line.strokeWidth * .4f; color = 0xFFB9C0CC.toInt() }
            for (v in q) { c.drawLine(x(v), y(q.first), x(v), y(q.last), grid); c.drawLine(x(q.first), y(v), x(q.last), y(v), grid) }
            val zero = if (0 in q) 0 else q.first; val m = text * .7f
            seg(PointF(x0 - m, y(zero)), PointF(x0 + side + m, y(zero))); seg(PointF(x(zero), y0 + m), PointF(x(zero), y0 - side - m)); arrow(PointF(x0 + side + m, y(zero)), 1f, 0f); arrow(PointF(x(zero), y0 - side - m), 0f, -1f)
            ink.textSize = text * .72f; val every = max(1, ceil(text * 1.3f / step).toInt())
            for (v in q) if (v != 0 && v % every == 0) { say(mark(v), x(v), y(zero) + text * .65f); say(mark(v), x(zero) - text * .7f, y(v)) }
            ink.textSize = text; say(point(0).ifEmpty { "x" }, x0 + side + m, y(zero) - text * .8f); say(point(1).ifEmpty { "y" }, x(zero) + text * .8f, y0 - side - m)
        }
    }
}
