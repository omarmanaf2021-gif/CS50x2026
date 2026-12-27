package com.waraqati.app.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.waraqati.app.core.ExamParser
import org.opencv.core.*
import org.opencv.dnn.Dnn
import org.opencv.dnn.Net
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.*

/**
 * From a phone photo to a flat, evenly lit page, cut into writing and drawings.
 * Uses InkNet, our own segmentation network (see /training), to tell desk, paper, writing and drawings apart.
 */
class PagePrep(context: Context) : AutoCloseable {
    private val net: Net = open(context.assets.open("inknet.onnx").use { it.readBytes() })

    class Strip(val rgb: ByteArray, val width: Int, val height: Int)
    /** A range of image rows holding whole written lines. */
    class Lines(val top: Int, val bottom: Int)
    /** [above] is the share (0..1) of the page's writing that comes before the drawing. */
    class Figure(val png: ByteArray, val above: Double)

    /** [image] is BGR, with the drawings taken out. Everything is in reading order. */
    class Page(val image: Mat, private val left: Int, private val right: Int, val texts: List<Lines>, val figures: List<Figure>, private val writing: Array<BooleanArray>, private val scale: Double) {
        /** The written lines, straightened, for the small reader. */
        fun lines() = LineCutter.cut(image, writing, scale)

        /** Cuts one strip, scaled so that it costs about [pixels] pixels. */
        fun strip(t: Lines, pixels: Double): Strip {
            val src = image.submat(t.top, t.bottom, left, right)
            val k = min(1.6, sqrt(pixels / (src.rows().toDouble() * src.cols())))
            val out = Mat(); Imgproc.resize(src, out, Size(max(56.0, src.cols() * k), max(56.0, src.rows() * k)), 0.0, 0.0, if (k < 1) Imgproc.INTER_AREA else Imgproc.INTER_CUBIC)
            Imgproc.cvtColor(out, out, Imgproc.COLOR_BGR2RGB)
            val bytes = ByteArray(out.rows() * out.cols() * 3); out.get(0, 0, bytes)
            return Strip(bytes, out.cols(), out.rows()).also { out.release() }
        }

        /** The whole page for Claude: 2200 px on the long side keeps small handwriting readable. */
        fun jpeg(): ByteArray {
            val k = min(1.0, 2200.0 / max(image.rows(), image.cols()))
            val out = Mat(); Imgproc.resize(image, out, Size(), k, k, Imgproc.INTER_AREA)
            val buf = MatOfByte(); Imgcodecs.imencode(".jpg", out, buf, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 88))
            return buf.toArray().also { out.release() }
        }

        fun interleave(text: ExamParser.Part.Text) = Rows.interleave(text, figures)
    }

    fun prepare(file: File): Page = prepare(load(file))

    fun prepare(photo: Mat): Page {
        var im = photo
        val s = 2600.0 / max(im.rows(), im.cols()); if (s < 1) im = Mat().also { Imgproc.resize(photo, it, Size(), s, s, Imgproc.INTER_AREA) }
        var seg = segment(im)
        quad(seg.classes)?.let { q -> im = warp(im, q.map { Point(it.x / seg.scale, it.y / seg.scale) }); seg = segment(im) }
        val a = skew(seg.classes)
        if (abs(a) >= 0.5) {
            val m = Imgproc.getRotationMatrix2D(Point(im.cols() / 2.0, im.rows() / 2.0), a, 1.0)
            im = Mat().also { Imgproc.warpAffine(im, it, m, im.size(), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE) }
            seg = segment(im)
        }
        im = evenLight(im)
        return split(im, seg)
    }

    // ---- network ------------------------------------------------------------------------------------------------

    /** Class per pixel (0 desk, 1 paper, 2 writing, 3 drawing) at network scale. */
    private class Seg(val classes: Array<ByteArray>, val scale: Double) { val h get() = classes.size; val w get() = classes[0].size }

    private fun segment(im: Mat): Seg {
        val k = min(NW.toDouble() / im.cols(), NH.toDouble() / im.rows())
        val w = (im.cols() * k).roundToInt().coerceIn(1, NW); val h = (im.rows() * k).roundToInt().coerceIn(1, NH)
        val r = Mat(); Imgproc.resize(im, r, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        Core.copyMakeBorder(r, r, 0, NH - h, 0, NW - w, Core.BORDER_REPLICATE)
        val blob = Dnn.blobFromImage(r, 1 / 255.0, Size(NW.toDouble(), NH.toDouble()), Scalar(127.5, 127.5, 127.5), false, false)
        net.setInput(blob)
        val o = net.forward(); val v = FloatArray(4 * NH * NW)
        o.reshape(1, 1).get(0, 0, v)
        val n = NH * NW
        val out = Array(h) { y -> ByteArray(w) { x ->
            val i = y * NW + x; var b = 0
            for (c in 1..3) if (v[c * n + i] > v[b * n + i]) b = c
            b.toByte()
        } }
        r.release(); blob.release(); o.release()
        return Seg(out, k)
    }

    private fun mask(s: Array<ByteArray>, on: (Int) -> Boolean): Mat {
        val m = Mat(s.size, s[0].size, CvType.CV_8U)
        for ((y, row) in s.withIndex()) m.put(y, 0, ByteArray(row.size) { if (on(row[it].toInt())) -1 else 0 })
        return m
    }

    // ---- geometry -----------------------------------------------------------------------------------------------

    /** The four corners of the sheet, or null when the sheet fills the photo or is not a clear quadrilateral. */
    private fun quad(s: Array<ByteArray>): List<Point>? {
        val m = mask(s) { it > 0 }
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_OPEN, Mat.ones(9, 9, CvType.CV_8U)); Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, Mat.ones(15, 15, CvType.CV_8U))
        val cs = ArrayList<MatOfPoint>(); Imgproc.findContours(m, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        val big = cs.maxByOrNull { Imgproc.contourArea(it) } ?: return null
        val idx = MatOfInt(); Imgproc.convexHull(big, idx)
        val pts = big.toArray(); val hull = MatOfPoint2f(*idx.toArray().map { pts[it] }.toTypedArray())
        val area = Imgproc.contourArea(hull); if (area < 0.2 * s.size * s[0].size) return null
        val per = Imgproc.arcLength(hull, true); val ap = MatOfPoint2f(); var e = .01
        while (e < .12) { Imgproc.approxPolyDP(hull, ap, e * per, true); if (ap.rows() <= 4) break; e += .005 }
        if (ap.rows() != 4 || Imgproc.contourArea(ap) < .88 * area) return null
        val p = ap.toArray()
        return listOf(p.minBy { it.x + it.y }, p.maxBy { it.x - it.y }, p.maxBy { it.x + it.y }, p.minBy { it.x - it.y }).takeIf { it.distinct().size == 4 }
    }

    private fun warp(im: Mat, q: List<Point>): Mat {
        fun d(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)
        val w = max(d(q[0], q[1]), d(q[3], q[2])); val h = max(d(q[0], q[3]), d(q[1], q[2]))
        val t = Imgproc.getPerspectiveTransform(MatOfPoint2f(*q.toTypedArray()), MatOfPoint2f(Point(0.0, 0.0), Point(w, 0.0), Point(w, h), Point(0.0, h)))
        return Mat().also { Imgproc.warpPerspective(im, it, t, Size(floor(w), floor(h)), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE) }
    }

    /** The rotation (degrees) that makes the written lines horizontal: it gives the sharpest row profile. */
    private fun skew(s: Array<ByteArray>): Double {
        val m = mask(s) { it == 2 }; Imgproc.resize(m, m, Size(), .5, .5, Imgproc.INTER_AREA)
        var best = -1.0; var angle = 0.0; val r = Mat(); val row = Mat()
        for (i in -10..10) {
            Imgproc.warpAffine(m, r, Imgproc.getRotationMatrix2D(Point(m.cols() / 2.0, m.rows() / 2.0), i * .5, 1.0), m.size())
            Core.reduce(r, row, 1, Core.REDUCE_SUM, CvType.CV_32F)
            val p = FloatArray(row.rows()); row.get(0, 0, p)
            var v = 0.0; for (y in 1 until p.size) { val d = (p[y] - p[y - 1]) / 255.0; v += d * d }
            if (v > best * 1.02) { best = v; angle = i * .5 }
        }
        return angle
    }

    /** Divides by the paper colour, which removes shadows and yellow lamp light. */
    private fun evenLight(im: Mat): Mat {
        val k = 1 / (4 * max(im.rows(), im.cols()) / 1000.0)
        val bg = Mat(); Imgproc.resize(im, bg, Size(), k, k, Imgproc.INTER_AREA)
        Imgproc.dilate(bg, bg, Mat.ones(7, 7, CvType.CV_8U)); Imgproc.medianBlur(bg, bg, 21)
        Imgproc.resize(bg, bg, im.size(), 0.0, 0.0, Imgproc.INTER_CUBIC); Core.max(bg, Scalar(30.0, 30.0, 30.0), bg)
        return Mat().also { Core.divide(im, bg, it, 245.0) }
    }

    // ---- lines and drawings -------------------------------------------------------------------------------------

    private fun split(im: Mat, seg: Seg): Page {
        val w = seg.w; val h = seg.h; val c = seg.classes
        val figures = figures(seg)
        val ink = mask(c) { it >= 2 }
        for (f in figures) Imgproc.rectangle(ink, f.tl(), f.br(), Scalar(0.0), -1)
        val faint = ink.clone() // still has the dots of answer lines
        Imgproc.morphologyEx(ink, ink, Imgproc.MORPH_OPEN, Mat.ones(2, 2, CvType.CV_8U))
        val rows = IntArray(h); var x0 = w; var x1 = 0; val line = ByteArray(w); val cols = IntArray(w)
        for (y in 0 until h) { ink.get(y, 0, line); for (x in 0 until w) if (line[x].toInt() != 0) { rows[y]++; cols[x]++ } }
        for (x in 0 until w) if (cols[x] > 1) { x0 = min(x0, x); x1 = max(x1, x) }
        if (x1 <= x0) { x0 = 0; x1 = w - 1 }
        val pad = (w * .03).toInt(); x0 = max(0, x0 - pad); x1 = min(w, x1 + pad)
        val k = 1 / seg.scale
        val texts = Rows.cut(rows, STRIP * w).map { (a, b) ->
            val t = (a * k).toInt().coerceIn(0, im.rows() - 2); Lines(t, (b * k).toInt().coerceIn(t + 1, im.rows()))
        }
        val written = rows.sum().coerceAtLeast(1).toDouble()
        val cut = figures.sortedBy { it.y + it.height / 2 }.map { f ->
            val r = Rect((f.x * k).toInt().coerceIn(0, im.cols() - 2), (f.y * k).toInt().coerceIn(0, im.rows() - 2), 1, 1)
            r.width = min((f.width * k).toInt(), im.cols() - r.x).coerceAtLeast(1); r.height = min((f.height * k).toInt(), im.rows() - r.y).coerceAtLeast(1)
            r to rows.take(f.y + f.height / 2).sum() / written
        }
        val drawings = cut.map { (r, above) -> Figure(cleanDrawing(im.submat(r)), above) }
        // The reader must not see the drawings, or their labels end up between the questions.
        for ((r, _) in cut) Imgproc.rectangle(im, r.tl(), r.br(), Scalar(245.0, 245.0, 245.0), -1)
        return Page(im, (x0 * k).toInt(), min(im.cols(), (x1 * k).toInt()), texts, drawings, Array(h) { y -> faint.get(y, 0, line); BooleanArray(w) { line[it].toInt() != 0 } }, seg.scale)
    }

    private fun figures(seg: Seg): List<Rect> {
        val m = mask(seg.classes) { it == 3 }; Imgproc.dilate(m, m, Mat.ones(13, 13, CvType.CV_8U))
        val st = Mat(); val n = Imgproc.connectedComponentsWithStats(m, Mat(), st, Mat())
        val out = ArrayList<Rect>()
        for (i in 1 until n) {
            val v = IntArray(5); st.get(i, 0, v)
            if (v[2] < .09 * seg.w || v[3] < .05 * seg.h) continue
            var drawn = 0; var any = 0
            for (y in v[1] until v[1] + v[3]) for (x in v[0] until v[0] + v[2]) { val q = seg.classes[y][x].toInt(); if (q >= 2) any++; if (q == 3) drawn++ }
            if (drawn > .35 * any) out += Rect(v[0], v[1], v[2], v[3])
        }
        var again = true
        while (again) {
            again = false
            loop@ for (i in out.indices) for (j in i + 1 until out.size) {
                val a = out[i]; val b = out[j]
                if (a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height) {
                    val x = min(a.x, b.x); val y = min(a.y, b.y)
                    out[i] = Rect(x, y, max(a.x + a.width, b.x + b.width) - x, max(a.y + a.height, b.y + b.height) - y); out.removeAt(j); again = true; break@loop
                }
            }
        }
        return out.map { withLabels(it, seg) }
    }

    /** Letters and measures written at the edge of a drawing belong to it, unless they are part of a written line. */
    private fun withLabels(f: Rect, seg: Seg): Rect {
        val m = mask(seg.classes) { it >= 2 }; Imgproc.dilate(m, m, Mat.ones(5, 5, CvType.CV_8U))
        val st = Mat(); val n = Imgproc.connectedComponentsWithStats(m, Mat(), st, Mat())
        val dx = (.03 * seg.w).toInt(); val dy = (.006 * seg.h).toInt()
        var x0 = f.x; var y0 = f.y; var x1 = f.x + f.width; var y1 = f.y + f.height
        for (i in 1 until n) {
            val v = IntArray(5); st.get(i, 0, v)
            if (v[2] > .1 * seg.w || v[3] > .05 * seg.h) continue
            if (v[0] < f.x + f.width + dx && v[0] + v[2] > f.x - dx && v[1] < f.y + f.height + dy && v[1] + v[3] > f.y - dy) {
                var own = 0; var row = 0
                for (y in v[1] until v[1] + v[3]) for (x in 0 until seg.w) if (seg.classes[y][x] >= 2 && (x < f.x || x >= f.x + f.width || y < f.y || y >= f.y + f.height)) { row++; if (x in v[0] until v[0] + v[2]) own++ }
                if (row > 1.6 * own) continue
                x0 = min(x0, v[0]); y0 = min(y0, v[1]); x1 = max(x1, v[0] + v[2]); y1 = max(y1, v[1] + v[3])
            }
        }
        return Rect(x0, y0, x1 - x0, y1 - y0)
    }

    /** Black ink on white, without notebook rules when they are clearly lighter than the ink. */
    private fun cleanDrawing(src: Mat): ByteArray {
        val g = Mat(); Core.extractChannel(src, g, 0); val g2 = Mat(); Core.extractChannel(src, g2, 2); Core.min(g, g2, g)
        val otsu = Imgproc.threshold(g, Mat(), 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
        val out = Mat(); g.convertTo(out, CvType.CV_8U, 255.0 / max(30.0, (otsu * 1.05).coerceAtMost(215.0) - 60), -60 * 255.0 / max(30.0, (otsu * 1.05).coerceAtMost(215.0) - 60))
        val k = min(1.0, 1100.0 / max(out.cols(), out.rows())); if (k < 1) Imgproc.resize(out, out, Size(), k, k, Imgproc.INTER_AREA)
        val buf = MatOfByte(); Imgcodecs.imencode(".png", out, buf); return buf.toArray()
    }

    override fun close() {}

    companion object {
        private const val NW = 672
        private const val NH = 896
        /** Writing up to 1.25 times this (as a fraction of page width) is read in one piece, so the model sees the whole page. */
        const val STRIP = 1.3

        init { check(org.opencv.android.OpenCVLoader.initLocal()) { "OpenCV" } }
        private fun open(b: ByteArray): Net = Dnn.readNetFromONNX(MatOfByte(*b))

        fun load(f: File): Mat {
            val bmp = Photos.loadUpright(f, 3200)
            val rgba = Mat(); org.opencv.android.Utils.bitmapToMat(bmp, rgba); bmp.recycle()
            return Mat().also { Imgproc.cvtColor(rgba, it, Imgproc.COLOR_RGBA2BGR); rgba.release() }
        }
    }
}

object Rows {
    /** Puts each drawing back between the lines, where the same share of the writing comes before it as on the paper. */
    fun interleave(text: ExamParser.Part.Text, figures: List<PagePrep.Figure>): List<ExamParser.Part> {
        val lines = text.text.lines().filter { it.isNotBlank() }
        val sums = lines.runningFold(0) { n, l -> n + l.count { !it.isWhitespace() && it !in ".…_" } }; val total = sums.last().coerceAtLeast(1).toDouble()
        val out = ArrayList<ExamParser.Part>(); var from = 0
        fun upTo(to: Int) { if (to > from) { out += ExamParser.Part.Text(lines.subList(from, to).joinToString("\n"), text.doubts); from = to } }
        for (f in figures) { upTo((from..lines.size).minBy { abs(sums[it] / total - f.above) }); out += ExamParser.Part.Figure(f.png) }
        upTo(lines.size)
        return out
    }

    /** Splits the written area between lines, never through one. [rows] is the ink count per row. */
    fun cut(rows: IntArray, maxHeight: Double): List<Pair<Int, Int>> {
        val p = DoubleArray(rows.size); val win = doubleArrayOf(.0366, .1250, .2134, .25, .2134, .1250, .0366)
        for (y in rows.indices) for (d in -3..3) p[y] += win[d + 3] * rows.getOrElse(y + d) { 0 }
        val a0 = p.indexOfFirst { it > 1.5 }; val b0 = p.indexOfLast { it > 1.5 }
        if (a0 < 0) return emptyList()
        val a = max(0, a0 - 4); val b = min(rows.size, b0 + 5)
        val valleys = ArrayList<Int>()
        for (y in a + 4 until b - 4) if (p[y] == (max(0, y - 6)..min(p.size - 1, y + 6)).minOf { p[it] } && (valleys.isEmpty() || y - valleys.last() > 6)) valleys += y
        val n = ceil((b - a) / (maxHeight * 1.25)).toInt().coerceAtLeast(1); val part = (b - a).toDouble() / n
        val out = ArrayList<Pair<Int, Int>>(); var y = a
        for (i in 1 until n) {
            val ideal = a + part * i
            val e = valleys.filter { abs(it - ideal) < part * .2 }.minByOrNull { p[it] + .02 * abs(it - ideal) } ?: ideal.toInt()
            out += y to e; y = e
        }
        out += y to b
        return out
    }
}

object Photos {
    fun loadUpright(f: File, maxSide: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        o.inSampleSize = 1; while (max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= maxSide) o.inSampleSize *= 2
        o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.ARGB_8888
        val b = BitmapFactory.decodeFile(f.path, o) ?: throw java.io.IOException("تعذّر فتح الصورة.")
        val deg = runCatching { ExifInterface(f).rotationDegrees }.getOrDefault(0)
        return if (deg == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
    }
}
