package com.fasih.core

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.LongBuffer

/**
 * نموذج التشكيل المدرَّب (tashkeel.onnx). الترميز هنا يطابق training/common.py حرفيا.
 * نشكّل جملا متتابعة في نوافذ من [WIN] كلمة مع سياق مشترك بين النوافذ.
 */
class TashkeelEngine(model: ByteArray, vocab: List<String>, threads: Int = 4) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads(threads); env.createSession(model, o)
    }
    private val wordId = HashMap<String, Int>(vocab.size * 2).apply { vocab.forEachIndexed { i, w -> put(w, i + 2) } }

    /** وحدة: كلمة عربية (أو جزء منها) أو عدد أو رمز. pos مواضع الحروف في النص الأصلي. */
    private class Tok(val text: String, val pos: IntArray?, val line: Int)

    private fun tokenize(s: String, line: Int, out: MutableList<Tok>) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                Arabic.isLetter(c) -> {
                    val p = ArrayList<Int>()
                    while (i < s.length && (Arabic.isLetter(s[i]) || Arabic.isMark(s[i]) || s[i] == Arabic.TATWEEL || s[i] == Arabic.DAGGER)) {
                        if (Arabic.isLetter(s[i])) p.add(i); i++
                    }
                    for (q in p.chunked(MAXC)) out.add(Tok(String(CharArray(q.size) { s[q[it]] }), q.toIntArray(), line))
                }
                c in '0'..'9' || c in '\u0660'..'\u0669' -> {
                    while (i < s.length && (s[i] in '0'..'9' || s[i] in '\u0660'..'\u0669')) i++
                    out.add(Tok("0", null, line))
                }
                else -> { if (!c.isWhitespace() && !Arabic.isMark(c) && c != Arabic.TATWEEL && c != Arabic.DAGGER) out.add(Tok(c.toString(), null, line)); i++ }
            }
        }
    }

    /** يشكّل فقرات متتابعة ويحافظ على كل حرف وعلى أي حركة كتبها المؤلف. */
    fun diacritize(paragraphs: List<String>,
                   cancelled: () -> Boolean = { false }, progress: (Float) -> Unit = {}): List<String> {
        val marks = paragraphs.map { arrayOfNulls<String>(it.length) }
        val windows = ArrayList<Window>()
        paragraphs.forEachIndexed { n, p ->
            val t = ArrayList<Tok>(); tokenize(p, n, t)
            if (t.none { it.pos != null }) return@forEachIndexed
            var a = 0
            while (a < t.size) {
                val hard = minOf(a + WIN, t.size)
                var b = hard
                if (hard < t.size) { var k = hard; while (k > a + WIN / 2) { if (t[k - 1].text in STOPS) { b = k; break }; k-- } }
                val soft = b < t.size && t[b - 1].text !in STOPS                        // قطع وسط جملة: نأخذ سياقا إضافيا
                val from = if (a > 0 && t[a - 1].text !in STOPS) maxOf(0, a - CTX) else a
                val to = if (soft) minOf(t.size, b + CTX) else b
                windows.add(Window(t.subList(from, to), a - from, b - from)); a = b
            }
        }
        val order = windows.sortedBy { (it.toks.size + 7) / 8 }
        var done = 0
        var i = 0
        while (i < order.size) {
            if (cancelled()) throw java.util.concurrent.CancellationException()
            val w = (order[i].toks.size + 7) / 8; var j = i
            while (j < order.size && j - i < BATCH && (order[j].toks.size + 7) / 8 == w) j++
            run(order.subList(i, j), w * 8, marks); done += j - i; i = j
            progress(done.toFloat() / order.size)
        }
        return paragraphs.mapIndexed { n, p -> rebuild(p, marks[n]) }
    }

    fun diacritize(text: String) = diacritize(text.split("\n")).joinToString("\n")

    private class Window(val toks: List<Tok>, val from: Int, val to: Int)

    private fun run(ws: List<Window>, w: Int, marks: List<Array<String?>>) {
        val b = ws.size
        val len = ws.maxOf { x -> x.toks.sumOf { it.text.length + 1 } + 1 }
        val t = (len + 31) / 32 * 32
        val c = LongArray(b * t); val ix = LongArray(b * t); val wi = LongArray(b * w); val f = LongArray(b * w); val l = LongArray(b * w)
        ws.forEachIndexed { r, win ->
            var p = 1
            win.toks.forEachIndexed { q, tk ->
                f[r * w + q] = p.toLong(); l[r * w + q] = (p + tk.text.length - 1).toLong()
                wi[r * w + q] = if (tk.pos != null) (wordId[tk.text] ?: 1).toLong() else 1L
                for (ch in tk.text) { c[r * t + p] = charId(ch).toLong(); ix[r * t + p] = q.toLong(); p++ }
                p++
            }
        }
        fun ten(a: LongArray, n: Int) = OnnxTensor.createTensor(env, LongBuffer.wrap(a), longArrayOf(b.toLong(), n.toLong()))
        val inp = mapOf("c" to ten(c, t), "w" to ten(wi, w), "f" to ten(f, w), "l" to ten(l, w), "i" to ten(ix, t))
        try {
            session.run(inp).use { res ->
                val lg = (res[0] as OnnxTensor).floatBuffer; val nl = LABELS.size
                ws.forEachIndexed { r, win ->
                    for (q in win.from until win.to) {
                        val tk = win.toks[q]; val pos = tk.pos ?: continue
                        for (k in pos.indices) {
                            val o = (r * t + f[r * w + q].toInt() + k) * nl; var best = 0
                            for (y in 1 until nl) if (lg.get(o + y) > lg.get(o + best)) best = y
                            marks[tk.line][pos[k]] = LABELS[best]
                        }
                    }
                }
            }
        } finally { inp.values.forEach { it.close() } }
    }

    private fun rebuild(s: String, m: Array<String?>) = buildString(s.length * 2) {
        var i = 0
        while (i < s.length) {
            val ch = s[i]; append(ch); i++
            if (!Arabic.isLetter(ch)) continue
            val st = i; while (i < s.length && Arabic.isMark(s[i])) i++
            append(merge(s.substring(st, i), m[st - 1] ?: ""))
        }
    }

    /** حركة المؤلف مقدمة؛ وإن كتب الشدة وحدها أكملنا حركتها. */
    private fun merge(own: String, model: String): String = when {
        own.isEmpty() -> model
        own == Arabic.SHADDA.toString() -> own + model.filter { it != Arabic.SHADDA && it != Arabic.SUKUN }
        else -> own
    }

    override fun close() = session.close()

    companion object {
        const val WIN = 48; const val CTX = 8; const val MAXC = 14; const val BATCH = 16
        private val STOPS = setOf(".", "؟", "?", "!", "؛", ";", ":")
        private const val PUNCT = ".,،؛:;؟?!()[]«»\"'-–…/0"
        private val CHARS = HashMap<Char, Int>().apply {
            var n = 2
            for (c in '\u0621'..'\u063A') put(c, n++)
            for (c in '\u0641'..'\u064A') put(c, n++)
            put('\u0671', n++); for (c in PUNCT) put(c, n++)
        }
        internal fun charId(c: Char) = CHARS[c] ?: 1
        private val V = listOf("", "\u064E", "\u064F", "\u0650", "\u0652", "\u064B", "\u064C", "\u064D")
        val LABELS = V + "\u0651" + listOf(1, 2, 3, 5, 6, 7).map { "\u0651" + V[it] }
    }
}
