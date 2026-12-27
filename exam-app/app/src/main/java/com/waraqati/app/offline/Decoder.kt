package com.waraqati.app.offline

import kotlin.math.*

/**
 * Turns ReadNet's output into text. A beam search weighs what the network saw against a list of known words, so
 * "الاتقال" becomes "الاتصال" when the strokes allow both. Unknown words stay possible at a price, and digits, signs
 * and Latin letters are left to the network alone. (checked against a Python version of the same search.)
 */
class Decoder(private val chars: String, words: List<String>, private val o: Options = Options()) {
    /** [lm] weight of word frequency, [unknown] + [perLetter] price of an unknown word, [space] bonus for a gap. */
    class Options(val lm: Float = .3f, val unknown: Float = -4f, val perLetter: Float = -.5f, val space: Float = 0f, val beam: Int = 24, val top: Int = 9, val gate: Float = 6f)

    /** Known words from their last letter to the first, because the network reads the paper from left to right. */
    private var next = IntArray(1 shl 18); private var child = IntArray(1 shl 18); private var letter = CharArray(1 shl 18)
    private var best = FloatArray(1 shl 18) { FAR }; private var whole = FloatArray(1 shl 18) { FAR }; private var size = 1

    init {
        words.forEachIndexed { i, w -> if (w.length > 1 && w.all(::arabic)) add(w, -ln(i + 30f)) }
        add("و", -6f); add("أ", -6f)
    }

    private fun add(w: String, s: Float) {
        var n = 0
        for (i in w.indices.reversed()) {
            var c = step(n, w[i])
            if (c < 0) {
                if (size == next.size) { val m = size * 2; next = next.copyOf(m); child = child.copyOf(m); letter = letter.copyOf(m); best = best.copyOf(m).also { it.fill(FAR, size) }; whole = whole.copyOf(m).also { it.fill(FAR, size) } }
                c = size++; letter[c] = w[i]; next[c] = child[n]; child[n] = c
            }
            n = c; best[n] = max(best[n], s)
        }
        whole[n] = max(whole[n], s)
    }
    private fun step(n: Int, c: Char): Int { var k = child[n]; while (k != 0) { if (letter[k] == c) return k; k = next[k] }; return -1 }

    /** A text so far. [node]: place in the word tree, or one of the constants below. [n]: letters of the current word. */
    private class Hyp(val parent: Hyp?, val c: Char, val id: Int, val node: Int, val joined: Float, val n: Int, val lm: Float) {
        var b = FAR; var p = FAR; var nb = FAR; var np = FAR; var seen = -1; var score = 0f
        val more = HashMap<Char, Hyp>(4)
    }

    private fun price(n: Int) = o.unknown + o.perLetter * n
    private fun soFar(h: Hyp) = when (h.node) { NONE -> 0f; UNKNOWN -> price(h.n); JOINED -> max(o.lm * h.joined, price(h.n)); else -> max(o.lm * best[h.node], price(h.n)) }
    private fun closed(h: Hyp) = when (h.node) { NONE -> 0f; UNKNOWN -> price(h.n); JOINED -> max(o.lm * h.joined, price(h.n)); else -> max(o.lm * whole[h.node], price(h.n)) }

    private fun extend(h: Hyp, c: Char, id: Int) = h.more.getOrPut(c) {
        if (!arabic(c)) Hyp(h, c, id, NONE, 0f, 0, h.lm + closed(h) + if (c == ' ') o.space else 0f)
        else if (h.node == UNKNOWN || h.node == JOINED) Hyp(h, c, id, UNKNOWN, 0f, h.n + 1, h.lm)
        else {
            val k = step(max(h.node, 0), c); val joint = JOINT[c]
            if (h.node > 0 && joint != null && whole[h.node] > FAR && (k < 0 || best[k] < whole[h.node] - joint)) Hyp(h, c, id, JOINED, whole[h.node] - joint, h.n + 1, h.lm)
            else Hyp(h, c, id, if (k < 0) UNKNOWN else k, 0f, h.n + 1, h.lm)
        }
    }

    /** [lp] holds log-probabilities, class by class ([t] steps each); class 0 is "nothing". Returns the characters in paper order. */
    internal fun decode(lp: FloatArray, t: Int): List<FastReader.Glyph> {
        val classes = chars.length + 1
        val root = Hyp(null, ' ', 0, NONE, 0f, 0, 0f).apply { b = 0f }
        var beam = listOf(root); val pick = IntArray(o.top)
        for (i in 0 until t) {
            // the most likely characters of this step
            var top = FAR; for (c in 0 until classes) top = max(top, lp[c * t + i])
            var m = 0
            for (c in 1 until classes) {
                val v = lp[c * t + i]; if (v <= top - o.gate) continue
                var j = min(m, o.top - 1); if (m == o.top && v <= lp[pick[j] * t + i]) continue
                if (m < o.top) m++
                while (j > 0 && lp[pick[j - 1] * t + i] < v) { pick[j] = pick[j - 1]; j-- }
                pick[j] = c
            }
            val blank = lp[i]; val out = ArrayList<Hyp>(beam.size * 4)
            fun touch(h: Hyp) { if (h.seen != i) { h.seen = i; h.nb = FAR; h.np = FAR; out += h } }
            for (h in beam) {
                val z = add(h.b, h.p); touch(h)
                h.nb = add(h.nb, z + blank); if (h.parent != null) h.np = add(h.np, h.p + lp[h.id * t + i])
                for (q in 0 until m) {
                    val id = pick[q]; val c = chars[id - 1]
                    if (c == ' ' && (h.parent == null || h.c == ' ')) continue
                    val e = extend(h, c, id); touch(e)
                    e.np = add(e.np, (if (h.parent != null && h.c == c) h.b else z) + lp[id * t + i])
                }
            }
            for (h in out) { h.b = h.nb; h.p = h.np; h.score = add(h.b, h.p) + h.lm + soFar(h) }
            if (out.size > o.beam) { out.sortByDescending { it.score }; val drop = out.subList(o.beam, out.size); for (h in drop) { h.b = FAR; h.p = FAR }; beam = ArrayList(out.subList(0, o.beam)) } else beam = out
        }
        var h: Hyp? = beam.maxByOrNull { add(it.b, it.p) + it.lm + closed(it) }; val ids = ArrayList<Int>()
        while (h?.parent != null) { ids += h.id; h = h.parent }
        ids.reverse()
        while (ids.isNotEmpty() && chars[ids.last() - 1] == ' ') ids.removeAt(ids.size - 1)
        return place(lp, t, ids)
    }

    /** Where each character stands on the line, and how sure the network itself was of it. */
    private fun place(lp: FloatArray, t: Int, ids: List<Int>): List<FastReader.Glyph> {
        val s = 2 * ids.size + 1; if (ids.isEmpty() || t == 0) return emptyList()
        fun id(k: Int) = if (k % 2 == 0) 0 else ids[k / 2]
        var v = FloatArray(s) { FAR }; v[0] = lp[0]; v[1] = lp[id(1) * t]; val back = Array(t) { ByteArray(s) }
        for (i in 1 until t) {
            val w = FloatArray(s)
            for (k in 0 until s) {
                var a = v[k]; var j = 0
                if (k > 0 && v[k - 1] > a) { a = v[k - 1]; j = 1 }
                if (k > 1 && k % 2 == 1 && id(k) != id(k - 2) && v[k - 2] > a) { a = v[k - 2]; j = 2 }
                back[i][k] = j.toByte(); w[k] = a + lp[id(k) * t + i]
            }
            v = w
        }
        val at = IntArray(ids.size); val sure = FloatArray(ids.size) { FAR }
        var k = if (v[s - 1] > v[s - 2]) s - 1 else s - 2
        for (i in t - 1 downTo 0) { if (k % 2 == 1) { val p = lp[id(k) * t + i]; if (p >= sure[k / 2]) { sure[k / 2] = p; at[k / 2] = i } }; k -= back[i][k] }
        return ids.indices.map { FastReader.Glyph(chars[ids[it] - 1], at[it], exp(sure[it])) }
    }

    private companion object {
        const val FAR = -1e9f; const val NONE = -1; const val UNKNOWN = -2; const val JOINED = -3
        /** Letters written joined to the front of any word, with their price. */
        val JOINT = mapOf('و' to 1.2f, 'ف' to 2.2f, 'ب' to 1.8f, 'ل' to 1.8f, 'ك' to 2.6f)
        fun arabic(c: Char) = c in '\u0621'..'\u064A'
        fun add(a: Float, b: Float): Float { val m = max(a, b); val d = min(a, b) - m; return if (d < -16f) m else m + ln(1f + exp(d)) }
    }
}
