package com.waraqati.app

import com.waraqati.app.offline.Decoder
import com.waraqati.app.offline.DigitScript
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import kotlin.math.ln

class DecoderTest {
    private val chars = " " + ('\u0621'..'\u064A').joinToString("") + "0123456789٠١٢٣٤٥٦٧٨٩x+-="

    /** Writes [paper] as network output: each character for two steps, then nothing; [doubt] adds a second reading. */
    private fun output(paper: String, doubt: Map<Int, Pair<Char, Float>> = emptyMap()): Pair<FloatArray, Int> {
        val n = chars.length + 1; val t = paper.length * 3; val p = FloatArray(n * t) { 1e-5f }
        paper.forEachIndexed { i, c ->
            val (other, q) = doubt[i] ?: (c to 0f)
            for (k in 0..1) { p[(chars.indexOf(c) + 1) * t + i * 3 + k] = .97f - q; if (q > 0) p[(chars.indexOf(other) + 1) * t + i * 3 + k] = q }
            p[i * 3 + 2] = .98f
        }
        return FloatArray(p.size) { ln(p[it]) } to t
    }
    private fun Decoder.text(o: Pair<FloatArray, Int>) = decode(o.first, o.second).joinToString("") { it.c.toString() }

    @Test fun knownWordsWinCloseCalls() {
        val d = Decoder(chars, listOf("القوة", "الماء"))
        assertEquals("ةوقلا 12", d.text(output("ةوفلا 12", mapOf(2 to ('ق' to .3f)))))
        assertEquals("a clear reading stays", "ةوفلا", d.text(output("ةوفلا")))
        assertEquals("ءاملاو", d.text(output("ءاملاو")))
        assertEquals("", d.text(output(" ")))
    }

    /** On a page written with ١٢٣ a lone 0 was a ٥; formulas and pages that mix both kinds stay as they are. */
    @Test fun onePageOneKindOfDigits() {
        val d = Decoder(chars, listOf("العدد")); val k = DigitScript(chars)
        fun page(vararg l: String): List<String> {
            val o = l.map { output(it) }; val g = o.map { d.decode(it.first, it.second) }; val v = k.judge(g)
            return o.indices.map { i -> if (v != null && k.needed(g[i], v)) k.settle(o[i].first, o[i].second, v); d.text(o[i]) }
        }
        assertEquals(listOf("٤ + ٣-", "٣٤٣٤٣٤ + ٢٨-", "٥ + ٦-", "3x + 0", "١٢ ددعلا"), page("٤ + ٣-", "٣٤٣٤٣٤ + ٢٨-", "0 + 7-", "3x + 0", "12 ددعلا"))
        assertEquals(listOf("20 - 34", "-60 + 25", "7 ددعلا"), page("20 - 34", "-60 + 25", "٦ ددعلا"))
        val mixed = listOf("٤ + ٣-", "2 + 30", "46"); assertEquals(mixed, page(*mixed.toTypedArray()))
    }

    /** Same text as the Python version on real network output. */
    @Test fun agreesWithPython() {
        val f = System.getProperty("e2e.beam")?.let(::File); assumeTrue(f != null)
        val assets = File("src/main/assets"); val d = Decoder(File(assets, "readnet.txt").readText(), File(assets, "words.txt").readLines())
        DataInputStream(f!!.inputStream().buffered()).use { s ->
            var same = 0; val n = s.readInt()
            repeat(n) {
                val t = s.readInt(); val text = String(ByteArray(s.readInt()).also(s::readFully)); val lp = FloatArray((File(assets, "readnet.txt").readText().length + 1) * t) { s.readFloat() }
                val got = d.text(lp to t); if (got == text) same++ else println("$text\n$got\n")
            }
            assertTrue("$same of $n", same >= n - 1)
        }
    }
}
