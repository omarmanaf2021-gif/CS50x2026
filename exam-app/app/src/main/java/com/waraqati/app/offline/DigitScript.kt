package com.waraqati.app.offline

import kotlin.math.max

/**
 * A teacher writes either 123 or ١٢٣, and several shapes are shared: ٥ looks like 0, ٦ like 7 and ٩ like 9.
 * Once a page has shown which digits it uses, the few that were read as the other kind are read again as this one.
 */
internal class DigitScript(private val chars: String) {
    /** [eastern]: the page is written with ١٢٣. [sure]: so clearly that a 0 on it must be a ٥. */
    class Verdict(val eastern: Boolean, val sure: Boolean)

    /** Null when the page has few digits or really mixes the two kinds. */
    fun judge(lines: List<List<FastReader.Glyph>>): Verdict? {
        var e = 0f; var l = 0f
        for (g in lines) { if (formula(g)) continue; for (c in g) if (c.c in TELLING_EAST) e += c.p else if (c.c in TELLING_LATIN) l += c.p }
        if (e + l < 3f) return null
        val share = max(e, l) / (e + l); return if (share < .75f) null else Verdict(e > l, share >= .9f)
    }

    fun needed(g: List<FastReader.Glyph>, v: Verdict) = !formula(g) && g.any { if (v.eastern) it.c in '0'..'9' else it.c in '٠'..'٩' }

    /** Moves the evidence for one kind of digits to the same shapes of the other. [lp] as in [Decoder.decode]. */
    fun settle(lp: FloatArray, t: Int, v: Verdict) {
        for ((east, latin, shapeOnly) in PAIRS) {
            if (shapeOnly && !v.sure) continue
            val from = id(if (v.eastern) latin else east); val to = id(if (v.eastern) east else latin)
            for (i in 0 until t) { val a = lp[from * t + i]; if (a - PRICE > lp[to * t + i]) lp[to * t + i] = a - PRICE }
        }
        for (c in if (v.eastern) '0'..'9' else '٠'..'٩') { if ((c == '0' || c == '7' || c == '٥' || c == '٦') && !v.sure) continue; val k = id(c); for (i in 0 until t) lp[k * t + i] -= AWAY }
    }

    /** 3x + 5 keeps its digits on any page. */
    private fun formula(g: List<FastReader.Glyph>) = g.count { it.c in 'a'..'z' || it.c in 'A'..'Z' } >= 1 && g.none { it.c in '\u0621'..'\u064A' }
    private fun id(c: Char) = chars.indexOf(c) + 1

    private companion object {
        const val PRICE = 1f; const val AWAY = 12f
        /** Digits whose shape belongs to one kind only. */
        const val TELLING_EAST = "٢٣٤٧٨"; const val TELLING_LATIN = "234568"
        /** Same shape; the last value marks shapes that stand for different numbers. */
        val PAIRS = listOf(Triple('٥', '0', true), Triple('٦', '7', true), Triple('١', '1', false), Triple('٢', '2', false), Triple('٣', '3', false), Triple('٤', '4', false), Triple('٩', '9', false), Triple('٨', '8', false))
    }
}
