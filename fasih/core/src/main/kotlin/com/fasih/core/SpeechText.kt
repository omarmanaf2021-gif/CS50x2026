package com.fasih.core

/** جملة للنطق مع موضعها في الفقرة الأصلية لتظليلها أثناء القراءة. */
data class Utterance(val paragraph: Int, val start: Int, val end: Int, val pauseMs: Int)

/** تجهيز النص المشكول للنطق: التقسيم إلى جمل، الوقف على أواخرها، وقراءة الأعداد. */
object SpeechText {
    private const val MAX = 180

    fun split(paragraphs: List<String>): List<Utterance> {
        val out = ArrayList<Utterance>()
        paragraphs.forEachIndexed { n, p ->
            var a = 0
            fun add(b: Int, pause: Int) {
                var s = a; var e = b
                while (s < e && p[s].isWhitespace()) s++; while (e > s && p[e - 1].isWhitespace()) e--
                if ((s until e).any { p[it].isLetterOrDigit() }) out.add(Utterance(n, s, e, pause)); a = b
            }
            var i = 0; var letters = 0; var comma = -1; var space = -1
            while (i < p.length) {
                val c = p[i]
                if (!Arabic.isMark(c)) letters++
                val decimal = c in ".," && i > 0 && p[i - 1].isDigit() && i + 1 < p.length && p[i + 1].isDigit()
                if ((c in ".؟?!؛\n" && !decimal) || (c == ':' && letters > 60)) {
                    while (i + 1 < p.length && p[i + 1] in ".؟?!»\")]") i++
                    add(i + 1, 380); letters = 0; comma = -1; space = -1
                } else {
                    if (c in "،,:)" && !decimal) comma = i + 1 else if (c == ' ') space = i
                    if (letters >= MAX && (comma > a || space > a)) {
                        val cut = if (comma > a) comma else space
                        add(cut, if (comma == cut) 180 else 40); i = cut - 1; letters = 0; comma = -1; space = -1
                    }
                }
                i++
            }
            add(p.length, 600)
        }
        return out
    }

    /** يقسم أول جملة تُنطق إلى مقطع قصير وبقية، فيبدأ الصوت دون انتظار الجملة كلها. */
    fun quickStart(s: String): List<String> {
        var n = 0; var space = -1
        for (i in s.indices) { val c = s[i]; if (!Arabic.isMark(c)) n++
            if (c in "،," && n in 15..60) return listOf(s.substring(0, i + 1), s.substring(i + 1))
            if (c == ' ' && space < 0 && n >= 38) space = i }
        return if (space > 0 && n > 70) listOf(s.substring(0, space) + "،", s.substring(space)) else listOf(s)
    }

    private val waqf = Regex("(\u0651?)[\u064C-\u0650\u0652]+(?=\\s*(?:[.،,؟?!:؛»)\\]\"]|$))")
    private val hamza = Regex("([أإءؤئ])[\u064B-\u0650\u0652]")
    private val num = Regex("[0-9\u0660-\u0669]+(?:[.,٫][0-9\u0660-\u0669]+)?")
    private val junk = Regex("https?://\\S+|[*_#=~|<>{}\\\\^•●▪]+")
    private val vowelFirst = Regex("([\u064B-\u0650\u0652])\u0651")
    private val dagger = Regex("([\u0621-\u064A])(\u0651?)\u064E?\u0670")
    private val quran = Regex("[\u0640\u0670\u06D6-\u06ED\u0653-\u065F]")

    /** رسم المؤلف كما ينطقه المحرك: «هٰذا» ← «هَاذا»، و«عَلَىٰ» ← «عَلَى»، والشدة قبل حركتها، دون تغيير أي حركة. */
    private fun spelling(s: String) = s.replace("ا\u0653", "آ").replace("\u064E\u0670", "\u0670").replace("ى\u0670", "ى").replace('\u0671', 'ا').let { vowelFirst.replace(it, "\u0651$1") }.let { dagger.replace(it, "$1$2\u064Eا") }.let { quran.replace(it, "") }

    /**
     * @param full محرك «كريم» صوتياته مبنية على التشكيل فنعطيه إياه كاملا؛
     * أما المحرك الثاني فيلتبس عليه تشكيل الهمزة فنحذفه منها وحدها (قيس ذلك بالتجربة).
     */
    fun prepare(s: String, full: Boolean): String {
        var t = junk.replace(spelling(s), " ")
        t = num.replace(t) { ArabicNumbers.read(it.value) }.replace("%", " بِالْمِئَةِ").replace("٪", " بِالْمِئَةِ")
        t = t.replace(Regex("[«»\"“”()\\[\\]]"), " ").replace("…", "،").replace(Regex("\\s+"), " ").trim()
        t = waqf.replace(t, "$1")
        if (!full) t = hamza.replace(t, "$1")
        if (t.isNotEmpty() && t.last() !in ".؟?!،؛:") t += "."
        return t
    }
}

object ArabicNumbers {
    private val ones = listOf("صِفْر", "وَاحِد", "اثْنَانِ", "ثَلَاثَة", "أَرْبَعَة", "خَمْسَة", "سِتَّة", "سَبْعَة", "ثَمَانِيَة", "تِسْعَة", "عَشَرَة",
        "أَحَدَ عَشَرَ", "اثْنَا عَشَرَ", "ثَلَاثَةَ عَشَرَ", "أَرْبَعَةَ عَشَرَ", "خَمْسَةَ عَشَرَ", "سِتَّةَ عَشَرَ", "سَبْعَةَ عَشَرَ", "ثَمَانِيَةَ عَشَرَ", "تِسْعَةَ عَشَرَ")
    private val tens = listOf("", "", "عِشْرُونَ", "ثَلَاثُونَ", "أَرْبَعُونَ", "خَمْسُونَ", "سِتُّونَ", "سَبْعُونَ", "ثَمَانُونَ", "تِسْعُونَ")
    private val hundreds = listOf("", "مِئَة", "مِئَتَانِ", "ثَلَاثُمِئَة", "أَرْبَعُمِئَة", "خَمْسُمِئَة", "سِتُّمِئَة", "سَبْعُمِئَة", "ثَمَانِمِئَة", "تِسْعُمِئَة")
    private val scales = listOf(Triple("أَلْف", "أَلْفَانِ", "آلَاف"), Triple("مِلْيُون", "مِلْيُونَانِ", "مَلَايِين"), Triple("مِلْيَار", "مِلْيَارَانِ", "مِلْيَارَات"))

    private fun below1000(n: Int): String {
        val p = ArrayList<String>()
        if (n >= 100) p.add(hundreds[n / 100])
        val r = n % 100
        if (r in 1..19) p.add(ones[r]) else if (r >= 20) { if (r % 10 > 0) p.add(ones[r % 10]); p.add(tens[r / 10]) }
        return p.joinToString(" وَ")
    }

    fun words(n: Long): String {
        if (n == 0L) return ones[0]
        val p = ArrayList<String>(); var div = 1_000_000_000L
        for (s in scales.indices.reversed()) {
            val k = (n / div % 1000).toInt(); div /= 1000
            if (k == 0) continue
            val (one, two, many) = scales[s]
            p.add(when { k == 1 -> one; k == 2 -> two; k % 100 in 3..10 -> below1000(k) + " " + many; else -> below1000(k) + " " + one })
        }
        (n % 1000).toInt().let { if (it > 0) p.add(below1000(it)) }
        return p.joinToString(" وَ")
    }

    fun read(raw: String): String {
        val t = raw.map { if (it in '\u0660'..'\u0669') '0' + (it - '\u0660') else it }.joinToString("").replace('٫', '.')
        val thousands = Regex("\\d{1,3}(,\\d{3})+")
        val s = if (thousands.matches(t)) t.replace(",", "") else t.replace(',', '.')
        val (a, b) = s.split('.').let { it[0] to it.getOrNull(1) }
        fun int(x: String) = if (x.length > 12 || (x.length > 1 && x[0] == '0')) x.map { ones[it - '0'] }.joinToString(" ") else words(x.toLong())
        return " " + int(a) + (b?.let { " فَاصِلَة " + int(it) } ?: "") + " "
    }
}
