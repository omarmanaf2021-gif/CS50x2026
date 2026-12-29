package com.waraqati.app.offline

/**
 * ReadNet reports characters in the order they appear on paper, left to right. This puts them in reading order:
 * Arabic is reversed, while numbers, Latin words and formulas inside it keep their direction.
 */
object VisualText {
    private fun arabic(c: Char) = c in '\u0621'..'\u064A'
    private const val OPERATORS = "=+×÷<>√%/◯"
    private const val MIRROR = "()[]<>"

    /** The index on paper of a word, and whether it runs left to right (part of a formula). */
    class Place(val index: Int, val ltr: Boolean)

    /** The words of a line in reading order. */
    fun order(words: List<String>, rtl: Boolean): List<Place> {
        if (!rtl) return words.indices.map { Place(it, true) }
        val out = ArrayList<Place>(); var i = 0
        while (i < words.size) {
            if (words[i].any(::arabic)) { out += Place(i++, false); continue }
            var j = i; while (j < words.size && words[j].none(::arabic)) j++
            var a = i; var b = j
            // Numbering such as "1)" or "-1" and answer brackets around a formula are not part of it.
            while (a < b && (outerLeft.matches(words[a]) || words[a] == "…" || words[a] == ":")) a++
            while (b > a && (outerRight.matches(words[b - 1]) && (b == words.size || !negative.matches(words[b - 1])) || words[b - 1] == "…" && words.getOrNull(b - 2)?.last() !in setOf('=', '-') || words[b - 1] == ":")) b--
            val run = words.subList(a, b)
            // Sums in ١٢٣ digits are written from right to left like the text around them.
            val formula = run.none { w -> w.any { it in EASTERN } } && run.size > 1 && (run.count { w -> w.any { it in 'a'..'z' || it in 'A'..'Z' } } >= 2 || run.any { w -> w.any { it.isLetterOrDigit() } } && run.any { w -> w.any { it in OPERATORS } || w == "-" })
            for (q in i until j) out += if (formula && q in a until b) Place(a + b - 1 - q, true) else Place(q, q < words.size - 1 && negative.matches(words[q]) || enclosed.matches(words[q]))
            i = j
        }
        return out.asReversed()
    }
    private val EASTERN = '٠'..'٩'
    private val negative = Regex("""-[0-9]+""")
    /** |-5| or (-5) in Latin digits, already in reading order. */
    private val enclosed = Regex("""-?\|-[0-9]+\||\(-[0-9]+\)""")
    private val outerLeft = Regex("""[)\](\[]|[0-9٠-٩]+[)\]]""")
    private val outerRight = Regex("""[)\](\[]|[(\[.\-][0-9٠-٩]+\.?|\([0-9٠-٩]+\)|[(\[]""")

    /** One word from paper order to reading order. */
    fun word(w: String, rtl: Boolean): String {
        if (!rtl) return w
        // A formula or Latin word is already in reading order; loose brackets and numbering are not.
        if (w.none(::arabic) && w.any { it in 'a'..'z' || it in 'A'..'Z' || it in "=×÷√" } && w.none { it in EASTERN }) {
            val lead = w.takeWhile { it in ".:،؛" }; return w.drop(lead.length) + lead
        }
        val out = StringBuilder(); var i = w.length
        while (i > 0) {
            val c = w[i - 1]
            if (c.isDigit()) {
                var a = i - 1
                while (a > 0 && (w[a - 1].isDigit() || w[a - 1] in "./," && a > 1 && w[a - 2].isDigit())) a--
                out.append(w, a, i); i = a
            } else if (c in 'a'..'z' || c in 'A'..'Z') {
                var a = i - 1; while (a > 0 && (w[a - 1] in 'a'..'z' || w[a - 1] in 'A'..'Z' || w[a - 1].isDigit())) a--
                out.append(w, a, i); i = a
            } else { val m = MIRROR.indexOf(c); out.append(if (m >= 0) MIRROR[m xor 1] else c); i-- }
        }
        return out.toString()
    }
}
