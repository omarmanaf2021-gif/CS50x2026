package com.fasih.core

import java.text.Normalizer

enum class TashkeelMode { FULL, NO_ENDINGS, ENDINGS_ONLY }

/** ثوابت الحروف والحركات وأدوات النص العربي. */
object Arabic {
    const val FATHATAN = '\u064B'; const val DAMMATAN = '\u064C'; const val KASRATAN = '\u064D'
    const val FATHA = '\u064E'; const val DAMMA = '\u064F'; const val KASRA = '\u0650'
    const val SHADDA = '\u0651'; const val SUKUN = '\u0652'
    const val TATWEEL = '\u0640'; const val DAGGER = '\u0670'

    fun isMark(c: Char) = c in '\u064B'..'\u0652'
    fun isLetter(c: Char) = c in '\u0621'..'\u063A' || c in '\u0641'..'\u064A' || c == '\u0671'
    fun strip(s: String) = s.filterNot(::isMark)
    fun hasArabic(s: String) = s.any(::isLetter)

    /** هل النص مشكول أصلا بنسبة معتبرة؟ */
    fun markRatio(s: String): Float {
        val l = s.count(::isLetter); return if (l == 0) 0f else s.count(::isMark).toFloat() / l
    }

    /** يحوّل النص التام التشكيل إلى نمط العرض المختار: بلا أواخر، أو أواخر الكلمات (الإعراب) فقط. */
    fun applyMode(s: String, mode: TashkeelMode): String = if (mode == TashkeelMode.FULL) s else buildString(s.length) {
        var i = 0
        while (i < s.length) {
            val ch = s[i]; append(ch); i++
            if (!isLetter(ch)) continue
            val st = i; while (i < s.length && isMark(s[i])) i++
            val m = s.substring(st, i); if (m.isEmpty()) continue
            fun next(k: Int) = s.getOrElse(k) { ' ' }
            val last = !isLetter(next(i)) && next(i) != TATWEEL
            // «ًا» و«ًى»: التنوين قبل الألف الأخيرة من حركات الآخر
            val ending = last || (FATHATAN in m && next(i) in "اى" && !isLetter(next(i + 1)))
            append(when { mode == TashkeelMode.ENDINGS_ONLY -> if (ending) m else ""; ending -> m.filter { it == SHADDA }; else -> m })
        }
    }

    private val invisible = Regex("[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00AD]")

    /** تنظيف نص مستخرج من PDF: أشكال العرض، الرموز الخفية، واتجاه الحروف المعكوس. */
    fun cleanExtracted(text: String, reversed: Boolean = false): String {
        var t = if (text.any { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFE' }) Normalizer.normalize(isolatedMarks(text), Normalizer.Form.NFKC) else text
        t = invisible.replace(t, "").replace('\u06CC', 'ي').replace('\u06A9', 'ك').replace('\u00A0', ' ')
        if (reversed || looksReversed(t)) t = t.split('\n').joinToString("\n", transform = ::reverseLine)
        return t
    }

    /** أشكال الحركات المنفصلة تتحول في NFKC إلى مسافة + حركة، فنعالجها أولا. */
    private fun isolatedMarks(s: String) = buildString(s.length) {
        for (c in s) when (c) {
            in '\uFE70'..'\uFE7F' -> Normalizer.normalize(c.toString(), Normalizer.Form.NFKC).forEach { if (it != ' ' && it != TATWEEL) append(it) }
            else -> append(c)
        }
    }

    private val wordRx = Regex("[\u0621-\u064A]{4,}")
    /** «ال» في أول الكلمات شائعة جدا، فإن غلبت معكوسةً في آخرها فالنص مقلوب. */
    fun looksReversed(t: String): Boolean {
        var ok = 0; var rev = 0
        for (m in wordRx.findAll(strip(t))) {
            val w = m.value
            if (w.startsWith("ال")) ok++
            if (w.endsWith("لا")) rev++
            if (w.startsWith("ة")) rev += 2
            if (w.endsWith("ة")) ok += 2
        }
        return rev >= 3 && rev > ok * 2
    }

    private val ltrRun = Regex("[0-9A-Za-z\u0660-\u0669][0-9A-Za-z\u0660-\u0669.,:/%-]*")
    private fun reverseLine(l: String): String {
        // نبقي كل حركة بعد حرفها ثم نعيد الأرقام واللاتيني إلى اتجاهها
        val units = ArrayList<String>(); var pre = ""
        for (c in l) if (isMark(c)) pre += c else { units.add(c + pre); pre = "" }
        val r = units.asReversed().joinToString("")
        return ltrRun.replace(r) { it.value.reversed() }
    }

    /** دمج أسطر PDF في فقرات: ينتهي السطر بفقرة إن ختم بعلامة وقف أو كان قصيرا. */
    fun mergeLines(text: String): List<String> {
        val lines = text.replace("\r", "").split('\n').map { it.trim().replace(Regex("[ \t]+"), " ") }
        val lens = lines.map { it.length }.filter { it > 20 }.sorted()
        val typical = if (lens.isEmpty()) 0 else lens[lens.size * 3 / 4]
        val out = ArrayList<String>(); val cur = StringBuilder()
        fun flush() { if (cur.isNotBlank()) out.add(cur.toString().trim()); cur.setLength(0) }
        for (l in lines) {
            if (l.isEmpty()) { flush(); continue }
            if (l.length <= 5 && l.all { it.isDigit() || it in "-–() " }) continue          // رقم صفحة
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(l)
            if (l.length < typical * 0.72 || (l.last() in ".؟?!:" && l.length < typical * 0.93)) flush()
        }
        flush(); return out
    }
}
