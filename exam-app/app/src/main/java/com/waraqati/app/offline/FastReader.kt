package com.waraqati.app.offline

import android.content.Context
import com.waraqati.app.core.ExamParser
import kotlinx.coroutines.*
import org.opencv.core.*
import org.opencv.dnn.Dnn
import java.io.File
import kotlin.math.*

/**
 * Reads pages with ReadNet, our own small line reader (see /training). It ships inside the app, needs no download
 * and little memory, and runs on every phone, 32-bit ones included.
 */
class FastReader(context: Context, private val load: (File) -> Mat = PagePrep::load) : PageReader {
    private val prep = PagePrep(context)
    private val net = context.assets.open("readnet.onnx").use { Dnn.readNetFromONNX(MatOfByte(*it.readBytes())) }
    private val chars = context.assets.open("readnet.txt").use { it.readBytes().toString(Charsets.UTF_8) }
    private val list = context.assets.open("words.txt").use { it.bufferedReader().readLines() }
    private val words = Lexicon(list); private val decoder = Decoder(chars, list); private val digits = DigitScript(chars)

    override suspend fun read(photo: File, report: (String, Float, String) -> Unit): List<ExamParser.Part> = withContext(Dispatchers.Default) {
        report("تقويم الصفحة وتنقيتها", .03f, "")
        val page = prep.prepare(load(photo)); ensureActive()
        report("تقسيم الأسطر", .3f, "")
        val lines = page.lines(); ensureActive()
        val read = ArrayList<List<Glyph>>(); val all = StringBuilder(); val doubts = HashSet<String>(); val numeric = HashMap<Int, Scores>()
        for ((i, l) in lines.withIndex()) {
            ensureActive()
            val s = scores(l); val g = decoder.decode(s.lp, s.steps); read += g; if (g.any { it.c.isDigit() }) numeric[i] = s
            all.append(compose(g, l, rtl(g) ?: true, HashSet())).append('\n')
            report("قراءة السطر ${i + 1} من ${lines.size}", .35f + .65f * (i + 1) / lines.size, all.toString())
        }
        digits.judge(read)?.let { v -> for ((i, s) in numeric) if (digits.needed(read[i], v)) { digits.settle(s.lp, s.steps, v); read[i] = decoder.decode(s.lp, s.steps) } }
        numeric.clear()
        // A line of numbers only takes the direction of the page.
        val votes = read.mapNotNull(::rtl); val page0 = votes.count { it } * 2 >= votes.size
        val text = read.indices.map { compose(read[it], lines[it], rtl(read[it]) ?: page0, doubts) }.filter { it.isNotBlank() }.joinToString("\n")
        lines.forEach { it.ink.release() }
        page.interleave(ExamParser.Part.Text(text, doubts))
    }

    /** A character with its place on the line ([at], in 4 px steps) and how sure the network was. */
    internal class Glyph(val c: Char, val at: Int, val p: Float)

    private fun rtl(g: List<Glyph>): Boolean? {
        val a = g.count { it.c in '\u0621'..'\u064A' }; val l = g.count { it.c in 'a'..'z' || it.c in 'A'..'Z' }
        return if (a > 0) a >= l * .5 else if (l >= 4) false else null
    }

    /** What the network saw on a line: log-probabilities, class by class. */
    private class Scores(val lp: FloatArray, val steps: Int)

    private fun scores(line: LineCutter.Line): Scores {
        val w = (line.ink.cols() + 15) / 16 * 16; val x = Mat(LineCutter.HEIGHT, w, CvType.CV_32F, Scalar(0.0))
        line.ink.copyTo(x.submat(0, LineCutter.HEIGHT, 0, line.ink.cols()))
        val blob = Dnn.blobFromImage(x); net.setInput(blob)
        val o = net.forward(); val n = chars.length + 1; val t = (o.total() / n).toInt()
        val v = FloatArray(n * t); o.reshape(1, 1).get(0, 0, v)
        x.release(); blob.release(); o.release()
        val used = min(t, (line.ink.cols() + 3) / 4); val lp = FloatArray(n * used)
        for (i in 0 until used) {
            var top = v[i]; for (c in 1 until n) top = max(top, v[c * t + i])
            var sum = 0.0; for (c in 0 until n) sum += exp((v[c * t + i] - top).toDouble())
            val z = top + ln(sum).toFloat(); for (c in 0 until n) lp[c * used + i] = v[c * t + i] - z
        }
        return Scores(lp, used)
    }

    private fun compose(g: List<Glyph>, line: LineCutter.Line, rtl: Boolean, doubts: MutableSet<String>): String {
        class Word(val text: String, val p: Float, val from: Int, val to: Int)
        val ws = ArrayList<Word>(); var cur = ArrayList<Glyph>()
        fun flush() { if (cur.isNotEmpty()) ws += Word(cur.joinToString("") { it.c.toString() }, cur.minOf { it.p }, cur.first().at, cur.last().at); cur = ArrayList() }
        for (c in g) if (c.c == ' ') flush() else cur += c
        flush()
        val order = VisualText.order(ws.map { it.text }, rtl); val out = StringBuilder(); var prev: Word? = null
        for (place in order) {
            val w = ws[place.index]
            prev?.let { p -> out.append(if (gap(line, min(p.to, w.to), max(p.from, w.from)) > 1.25 * LineCutter.HEIGHT && !(p.text in BRACKETS && w.text in BRACKETS)) "    " else " ") }
            var t = VisualText.word(w.text, !place.ltr).replace("…", "........")
            val f = words.fix(t, w.p); if (f != null) t = f
            if (w.p < SURE || f != null) t.split(EDGE).filterTo(doubts) { it.isNotEmpty() }
            out.append(t); prev = w
        }
        return Habits.fix(out.toString())
    }

    /** Widest empty stretch, in pixels, between two places on the line. */
    private fun gap(line: LineCutter.Line, a: Int, b: Int): Int {
        val ink = line.ink; val from = (a * 4).coerceIn(0, ink.cols()); val to = (b * 4).coerceIn(from, ink.cols()); if (to - from < LineCutter.HEIGHT) return 0
        val v = FloatArray(ink.cols() * ink.rows()); ink.get(0, 0, v); var run = 0; var best = 0
        for (x in from until to) { if ((4 until ink.rows() - 4).count { v[it * ink.cols() + x] > .5f } < 2) best = max(best, ++run) else run = 0 }
        return best
    }

    override fun close() = prep.close()

    private companion object { const val SURE = .6f; val BRACKETS = setOf("(", ")", "[", "]"); val EDGE = Regex("""[^\p{L}\p{N}\p{M}]+""") }
}

/** Marks every exam uses, put right when one stroke of them was misread. */
object Habits {
    private val absolute = Regex("""\|[-−+×÷\s0-9٠-٩A-Za-z]{1,14}\|""")
    /** A bar belongs to an absolute value; any other is a stray stroke or a ruled line. */
    private fun bars(line: String): String {
        if ('|' !in line) return line
        val keep = absolute.findAll(line).flatMap { listOf(it.range.first, it.range.last) }.toSet()
        return line.filterIndexed { i, c -> c != '|' || i in keep }.replace(Regex(" {2,}"), " ").trim()
    }
    private val blank = Regex("""[()]\s*[()]\s*$"""); private val second = Regex("""(?<=\s)ب[دذر]?[-.)]?(?=\s+[\u0621-\u064A0-9])""")
    fun fix(line: String): String {
        val s = bars(line).replace(blank, "(    )"); val a = s.indexOf("أ-"); val c = s.indexOf(" ج-")
        if (a != 0 || c < 0) return s
        val b = second.find(s, 2)?.takeIf { it.range.first < c } ?: return s
        return s.replaceRange(b.range, "ب-")
    }
}

interface PageReader : AutoCloseable {
    /** [report] receives the step, the progress of this page (0..1) and the text read so far. */
    suspend fun read(photo: File, report: (String, Float, String) -> Unit): List<ExamParser.Part>
}

/** Known words, most frequent first. Repairs an uncertain word that is one letter away from exactly one likely word. */
class Lexicon(list: List<String>) {
    private val rank = HashMap<String, Int>(list.size * 2).apply { list.forEachIndexed { i, w -> putIfAbsent(w, i) } }
    operator fun contains(w: String) = w in rank

    fun fix(token: String, p: Float): String? {
        val m = core.find(token) ?: return null; val w = m.value
        if (w.length < 4 || known(w)) return null
        if (w[0] < '\u0600') return latin(w, p)?.let { token.replaceRange(m.range, it) }
        parted(w)?.let { return token.replaceRange(m.range, it) }
        if (p > .85f) return null
        val near = HashSet<String>()
        for (i in w.indices) {
            for (c in LOOKALIKE[w[i]].orEmpty()) near += w.substring(0, i) + c + w.substring(i + 1)
            near += w.removeRange(i, i + 1)
        }
        val best = near.filter { it in rank }.sortedBy { rank[it] }
        if (best.isEmpty() || best.size > 1 && rank[best[1]]!! < rank[best[0]]!! * 4 + 400) return null
        return token.replaceRange(m.range, best[0])
    }

    /** An English word with one wrong letter. */
    private fun latin(w: String, p: Float): String? {
        val l = w.lowercase(); if (p > .85f || l in rank || w.any { it.isUpperCase() } && !w.drop(1).all { it.isLowerCase() }) return null
        val near = HashSet<String>(); for (i in l.indices) for (c in 'a'..'z') near += l.substring(0, i) + c + l.substring(i + 1)
        val best = near.filter { it in rank }.sortedBy { rank[it] }
        if (best.isEmpty() || best.size > 1 && rank[best[1]]!! < rank[best[0]]!! * 4 + 400) return null
        return if (w[0].isUpperCase()) best[0].replaceFirstChar { it.uppercase() } else best[0]
    }

    /** Two long, common words written without a gap: "تعرضهاللهواء". */
    private fun parted(w: String): String? = (4..w.length - 4).filter { w.substring(0, it) in rank && w.substring(it) in rank }
        .minByOrNull { max(rank[w.substring(0, it)]!!, rank[w.substring(it)]!!) }?.let { w.substring(0, it) + " " + w.substring(it) }

    /** Also accepts common joined prefixes: "وبالطاقة". */
    private fun known(w: String): Boolean = w in rank || PREFIX.any { w.startsWith(it) && w.length - it.length >= 3 && w.substring(it.length) in rank }

    private companion object {
        val core = Regex("""[\u0621-\u064A]+|[A-Za-z]+"""); val PREFIX = listOf("و", "ف", "ب", "ل", "ك", "ال", "وال", "بال", "لل", "فال", "كال")
        /** Letters that differ only by dots or a small stroke. */
        val LOOKALIKE: Map<Char, Set<Char>> = HashMap<Char, Set<Char>>().apply {
            for (g in listOf("بتثنيئ", "جحخ", "دذر", "رزو", "سش", "صض", "طظ", "عغف", "فقغ", "هةم", "ىيئ", "أاإآل", "كل", "وؤ", "مه", "سصي")) for (c in g) this[c] = this[c].orEmpty() + (g.toSet() - c)
        }
    }
}
