package com.waraqati.app.offline

import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Cuts a flattened page into straight, 48 px high line images, the input of ReadNet. */
object LineCutter {
    const val HEIGHT = 48

    /** [ink] is 0..1 intensity (CV_32F). */
    class Line(val ink: Mat)

    /**
     * [page] is BGR with even light, [mask] marks writing at network scale, [k] is network pixels per page pixel.
     */
    fun cut(page: Mat, mask: Array<BooleanArray>, k: Double): List<Line> {
        val h = mask.size; val w = mask[0].size
        val profile = DoubleArray(h) { y -> mask[y].count { it }.toDouble() }
        if (profile.sum() < 12) return emptyList()
        val pitch = pitch(profile)
        val rows = peaks(profile, pitch)
        if (rows.isEmpty()) return emptyList()
        val label = assign(mask, rows.zipWithNext { a, b -> seam(mask, a, b, w) }, pitch)
        val darkest = Mat(); run { val g = Mat(); Core.extractChannel(page, darkest, 0); for (c in 1..2) { Core.extractChannel(page, g, c); Core.min(darkest, g, darkest) }; g.release() }
        return rows.indices.mapNotNull { straighten(darkest, label, it + 1, k, pitch) }.also { darkest.release() }
    }

    /** Distance between written lines: the strongest repeat of the row profile. */
    fun pitch(p: DoubleArray): Int {
        val a = smooth(p, DoubleArray(7) { .5 - .5 * cos(2 * PI * it / 6) }); val mean = smooth(a, DoubleArray(61) { 1.0 })
        val z = DoubleArray(a.size) { a[it] - mean[it] }
        fun ac(d: Int): Double { var s = 0.0; for (y in 0 until z.size - d) s += z[y] * z[y + d]; return s / max(1, z.size - d) }
        val v = DoubleArray(78) { ac(it + 12) }
        var best = 0.0; var pitch = 30
        for (i in 1 until v.size - 1) if (v[i] > v[i - 1] && v[i] >= v[i + 1] && v[i] > best * 1.25) { best = v[i]; pitch = i + 12 }
        return pitch
    }

    fun peaks(p: DoubleArray, pitch: Int): List<Int> {
        val s = max(1.5, pitch * .16); val r = (3 * s).toInt()
        val g = smooth(p, DoubleArray(2 * r + 1) { exp(-(it - r.toDouble()).pow(2) / 2 / s / s) })
        val pk = (1 until p.size - 1).filterTo(ArrayList()) { g[it] >= g[it - 1] && g[it] > g[it + 1] && g[it] > 1.2 }
        // Rows of dots and tails of letters are not lines of their own.
        var again = true
        while (again) {
            again = false
            for (i in 0 until pk.size - 1) {
                val a = pk[i]; val b = pk[i + 1]; val valley = (a..b).minOf { g[it] }; val lo = min(g[a], g[b])
                if (b - a < pitch * .4 || b - a < pitch * .62 && (valley > .55 * lo || lo < .45 * max(g[a], g[b]))) { pk.removeAt(if (g[a] < g[b]) i else i + 1); again = true; break }
            }
        }
        return pk
    }

    private fun smooth(p: DoubleArray, kernel: DoubleArray): DoubleArray {
        val sum = kernel.sum(); val r = kernel.size / 2
        return DoubleArray(p.size) { y -> var v = 0.0; for (i in kernel.indices) v += kernel[i] * (p.getOrNull(y + i - r) ?: 0.0); v / sum }
    }

    /** The path from left to right between rows [a] and [b] that crosses the least ink. */
    private fun seam(t: Array<BooleanArray>, a: Int, b: Int, w: Int): IntArray {
        val n = b - a + 1; val back = Array(w) { ByteArray(n) }
        fun cost(y: Int, x: Int): Float {
            var c = 0f; for (d in -1..1) if (t[a + y][(x + d).coerceIn(0, w - 1)]) c += 8f / 3
            return c + abs(y - n * .5f) / n * 1.2f
        }
        var d = FloatArray(n) { cost(it, 0) }
        for (x in 1 until w) {
            val e = FloatArray(n)
            for (y in 0 until n) {
                var m = d[y]; var j = 0
                if (y > 0 && d[y - 1] + .15f < m) { m = d[y - 1] + .15f; j = -1 }
                if (y < n - 1 && d[y + 1] + .15f < m) { m = d[y + 1] + .15f; j = 1 }
                back[x][y] = j.toByte(); e[y] = m + cost(y, x)
            }
            d = e
        }
        var y = d.indices.minBy { d[it] }; val r = IntArray(w)
        for (x in w - 1 downTo 0) { r[x] = a + y; y += back[x][y] }
        return r
    }

    /** Line number (from 1) of every ink pixel. A letter cut by a seam goes whole to the line holding most of it. */
    private fun assign(t: Array<BooleanArray>, seams: List<IntArray>, pitch: Int): Array<IntArray> {
        val h = t.size; val w = t[0].size
        val lab = Array(h) { y -> IntArray(w) { x -> if (t[y][x]) 1 + seams.count { y > it[x] } else 0 } }
        val m = Mat(h, w, CvType.CV_8U); for (y in 0 until h) m.put(y, 0, ByteArray(w) { if (t[y][it]) 1 else 0 })
        val cc = Mat(); val st = Mat(); val n = Imgproc.connectedComponentsWithStats(m, cc, st, Mat())
        val v = IntArray(5); val row = IntArray(w)
        for (i in 1 until n) {
            st.get(i, 0, v); if (v[3] > pitch * 1.3) continue
            val count = IntArray(seams.size + 2); val at = ArrayList<Int>()
            for (y in v[1] until v[1] + v[3]) { cc.get(y, 0, row); for (x in v[0] until v[0] + v[2]) if (row[x] == i) { count[lab[y][x]]++; at += y * w + x } }
            if (count.count { it > 0 } > 1) { val to = count.indices.maxBy { count[it] }; for (q in at) lab[q / w][q % w] = to }
        }
        m.release(); cc.release(); st.release()
        return lab
    }

    private fun straighten(page: Mat, lab: Array<IntArray>, i: Int, k: Double, pitch: Int): Line? {
        val h = lab.size; val w = lab[0].size; val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) if (lab[y][x] == i) { xs += x; ys += y }
        if (xs.size < 12) return null
        val x0 = xs.min(); val x1 = xs.max() + 1; val pad = (pitch * .35).toInt()
        val slope = slope(xs, ys, x0, x1, pitch)
        val r = DoubleArray(xs.size) { ys[it] - slope * (xs[it] - x0) }.also { it.sort() }
        fun q(p: Double) = r[((r.size - 1) * p).roundToInt()]
        // Stray ink far above or below the row must not shrink the writing.
        val top = max(q(.003), q(.5) - .8 * pitch) - 2; val s = HEIGHT / (min(q(.997), q(.5) + .8 * pitch) + 3 - top)
        val ow = ((x1 - x0 + 2 * pad) * s).toInt().coerceIn(24, 1600)

        val mx = Mat(HEIGHT, ow, CvType.CV_32F); val my = Mat(HEIGHT, ow, CvType.CV_32F); val px = Mat(HEIGHT, ow, CvType.CV_32F); val py = Mat(HEIGHT, ow, CvType.CV_32F)
        val gx = FloatArray(ow) { ((it + .5) / s + x0 - pad).toFloat() }
        for (y in 0 until HEIGHT) {
            val gy = FloatArray(ow) { ((y + .5) / s + top + slope * (gx[it] - x0)).toFloat() }
            mx.put(y, 0, gx); my.put(y, 0, gy)
            px.put(y, 0, FloatArray(ow) { (gx[it] / k).toFloat() }); py.put(y, 0, FloatArray(ow) { (gy[it] / k).toFloat() })
        }
        // Only the part of the page this line needs, softened when it will be shrunk.
        val o = Mat(); val f = 1 / s / k
        if (f > 1.5) {
            val a = ((top + min(0.0, slope * (x1 - x0)) - 4) / k).toInt().coerceIn(0, page.rows() - 1); val b = ((top + HEIGHT / s + max(0.0, slope * (x1 - x0)) + 4) / k).toInt().coerceIn(a + 1, page.rows())
            val part = Mat(); Imgproc.blur(page.submat(a, b, 0, page.cols()), part, Size(floor(f), floor(f)))
            Core.subtract(py, Scalar(a.toDouble()), py); Imgproc.remap(part, o, px, py, Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT, Scalar(245.0)); part.release()
        } else Imgproc.remap(page, o, px, py, Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT, Scalar(245.0))

        val own = mask(lab) { it == i }; val other = mask(lab) { it > 0 && it != i }; val three = Mat.ones(3, 3, CvType.CV_8U)
        Imgproc.dilate(own, own, three); Imgproc.dilate(other, other, three); other.setTo(Scalar(0.0), own)
        val e = Mat(); Imgproc.remap(other, e, mx, my, Imgproc.INTER_LINEAR)
        val grey = ByteArray(ow * HEIGHT); o.get(0, 0, grey); val hide = ByteArray(ow * HEIGHT); e.get(0, 0, hide)
        val ink = FloatArray(ow * HEIGHT) { ((240 - (grey[it].toInt() and 255)) / 255f).coerceIn(0f, 1f) * (1 - ((hide[it].toInt() and 255) / 127f).coerceIn(0f, 1f)) }
        val peak = max(.12f, ink.sortedArray()[(ink.size * .985).toInt()])
        for (q in ink.indices) ink[q] = min(1f, ink[q] / peak)
        listOf(mx, my, px, py, o, own, other, e).forEach { it.release() }
        return Line(Mat(HEIGHT, ow, CvType.CV_32F).also { it.put(0, 0, ink) })
    }

    /** Straight-line fit through the ink centres of blocks three lines wide. */
    private fun slope(xs: List<Int>, ys: List<Int>, x0: Int, x1: Int, pitch: Int): Double {
        val n = max(1, ((x1 - x0) / (pitch * 3.0)).roundToInt()); val c = IntArray(n); val sy = DoubleArray(n)
        for (q in xs.indices) { val b = ((xs[q] - x0).toLong() * n / (x1 - x0)).toInt(); c[b]++; sy[b] += ys[q].toDouble() }
        val b = (0 until n).filter { c[it] > 15 }; if (b.size < 3) return 0.0
        val cx = b.map { x0 + (it + .5) * (x1 - x0) / n }; val cy = b.map { sy[it] / c[it] }; val ax = cx.average(); val ay = cy.average()
        return cx.indices.sumOf { (cx[it] - ax) * (cy[it] - ay) } / cx.sumOf { (it - ax) * (it - ax) }
    }

    private fun mask(lab: Array<IntArray>, on: (Int) -> Boolean): Mat {
        val m = Mat(lab.size, lab[0].size, CvType.CV_8U)
        for ((y, r) in lab.withIndex()) m.put(y, 0, ByteArray(r.size) { if (on(r[it])) -1 else 0 })
        return m
    }
}
