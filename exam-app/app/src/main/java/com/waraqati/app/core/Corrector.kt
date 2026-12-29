package com.waraqati.app.core

/**
 * Conservative clean-up of recognised text. It repairs exam boilerplate ("الضوال الثاني افتر الاجابة") and typography,
 * and never rewrites the scientific content of a question.
 */
object Corrector {
    private val ordinals = listOf("الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر")

    /** Words that make up instructions, headers and closings. */
    private val vocabulary = (
        "السؤال اختر الإجابة الصحيحة الصحيح الإجابات الصحيحتين ضع علامة إشارة أمام العبارة العبارات التالية الآتية التالي الآتي الخاطئة " +
        "أكمل الفراغ الفراغات بالكلمة بالكلمات المناسبة المناسب بما يناسبها يناسب علل عللي عرف عرفي المصطلحات المفاهيم قارن بين " +
        "أجب عن جميع الأسئلة السابقة احسب أوجد اذكر عدد وضح بالرسم ارسم اشرح استخرج أعرب إعرابا القطعة النص اقرأ حدد صحح " +
        "الخطأ صل العمود المقابل رتب حول صوب اكتب المصطلح العلمي الدال على دلالة درجة درجات اختبار امتحان مادة المادة الصف الشعبة الفصل الدراسي الشهري " +
        "النهائي النصفي الزمن ساعة ساعات ونصف دقيقة التاريخ الاسم الطالب الدرجة العام معلم المعلم المعلمة مدير المدرسة انتهت بالتوفيق والنجاح بالنجاح " +
        "تمنياتي تمنياتنا لكم العلوم الرياضيات الفيزياء الكيمياء الأحياء الجغرافيا العربية الإنجليزية الإسلامية القرآن الكريم الحاسوب الوطنية الاجتماعيات"
    ).split(' ').filter { it.isNotBlank() }.distinct()

    private val byFold = vocabulary.associateBy { fold(it) }

    /** Letter shapes teachers (and OCR) mix freely. */
    fun fold(w: String): String = buildString {
        for (c in w) when (c) {
            'أ', 'إ', 'آ' -> append('ا'); 'ة' -> append('ه'); 'ى' -> append('ي')
            in '\u064B'..'\u0652', 'ـ' -> {}
            else -> append(c)
        }
    }

    fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    fun ordinal(word: String): Int? {
        val f = fold(word)
        ordinals.forEachIndexed { i, o -> if (fold(o) == f) return i + 1 }
        val near = ordinals.withIndex().map { (i, o) -> i + 1 to distance(fold(o), f) }.sortedBy { it.second }
        return near[0].takeIf { it.second <= 1 && near[1].second > it.second }?.first
    }
    fun ordinalWord(n: Int): String? = ordinals.getOrNull(n - 1)

    fun looksLike(word: String, target: String, max: Int) = distance(fold(word), fold(target)) <= max

    private val token = Regex("""[\u0621-\u0652]+""")

    /** @param fuzzy true for instruction lines: near misses of boilerplate words are repaired as well. */
    fun words(line: String, fuzzy: Boolean): String = token.replace(line) { m ->
        val w = m.value; val f = fold(w)
        byFold[f]?.let { return@replace if (fold(it) == f && it.length == w.length) it else w }
        if (!fuzzy || f.length < 5) return@replace w
        val near = byFold.entries.filter { kotlin.math.abs(it.key.length - f.length) <= 1 && it.key.length >= 5 && it.key != "ا$f" }   // "لمادة" is not a misspelt "المادة"
            .map { it.value to distance(it.key, f) }.filter { it.second == 1 }
        if (near.size == 1) near[0].first else w
    }

    private val verbs = "اختر أكمل علل عرف احسب قارن اذكر أوجد أجب ضع وضح اشرح ارسم صوب رتب استخرج أعرب اقرأ اكتب حدد صل".split(' ')

    /** Repairs the instruction verb that opens a question ("افتر الإجابة" → "اختر الإجابة"). */
    fun instruction(s: String): String {
        val m = token.find(s)?.takeIf { it.range.first == 0 } ?: return s
        val f = fold(m.value)
        if (f.length < 4 || verbs.any { fold(it) == f } || f in byFold) return s
        val near = verbs.filter { fold(it).length >= 4 && distance(fold(it), f) == 1 }
        return if (near.size == 1) near[0] + s.substring(m.range.last + 1) else s
    }

    private val latexFrac = Regex("""\\d?frac\{([^{}]*)\}\{([^{}]*)\}""")
    private val latexSqrt = Regex("""\\sqrt\{([^{}]*)\}""")
    private val sup = Regex("""\^\{?([0-9])\}?""")
    private val latexWords = mapOf("\\times" to "×", "\\div" to "÷", "\\cdot" to "·", "\\pi" to "π", "\\theta" to "θ", "\\leq" to "≤", "\\geq" to "≥",
        "\\neq" to "≠", "\\pm" to "±", "\\degree" to "°", "\\circ" to "°", "\\rightarrow" to "→", "\\left" to "", "\\right" to "", "\\quad" to " ")

    fun typography(raw: String): String {
        var s = raw.trim()
        s = s.replace("**", "").replace("__", "").replace("```", "").replace(Regex("^#+\\s*"), "").replace("$", "")
        if ('\\' in s) {
            s = latexFrac.replace(s) { "${it.groupValues[1]}/${it.groupValues[2]}" }
            s = latexSqrt.replace(s) { "√(${it.groupValues[1]})" }
            s = Regex("""\\(text|mathrm)\{([^{}]*)\}""").replace(s) { it.groupValues[2] }
            latexWords.forEach { (k, v) -> s = s.replace(k, v) }
        }
        s = sup.replace(s) { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it.groupValues[1].toInt()].toString() }
        s = s.replace("ـ+(?=[\\s-])".toRegex(), "").replace('✔', '✓').replace('√', '√').replace("✘", "✗")
        s = s.replace(Regex("""[.…_]{4,}|…{2,}"""), "........")
        s = s.replace(Regex("""[ \t]+([،؛:؟!])"""), "$1").replace(Regex("""([،؛؟!])(?=[^\s)»"؟!.])"""), "$1 ")
        if (Bidi.isRtl(s) && s.any { it in '\u0621'..'\u064A' }) {
            s = s.replace(Regex("""(?<=[\u0621-\u064A)])\s*\?"""), "؟").replace(Regex("""(?<=[\u0621-\u064A])\s*,\s*"""), "، ").replace(Regex("""(?<=[\u0621-\u064A])\s*;"""), "؛")
            s = s.replace(Regex("""\(\s*[xX×]\s*\)"""), "(✗)").replace(Regex("""\(\s*(√|v)\s*\)"""), "(✓)")
        }
        return chemistry(s).trim()
    }

    private const val ELEMENT = "(?:Na|Mg|Al|Si|Cl|Ca|Cr|Mn|Fe|Cu|Zn|Br|Ag|Pb|Ba|Li|He|Hg|[HCNOFPSKI])"
    private val compound = Regex("""(?<![A-Za-z0-9])(?=[A-Za-z()]*[0-9])(?:(?:$ELEMENT[0-9]{0,2}){2,}|(?:$ELEMENT[0-9]{0,2})*\((?:$ELEMENT[0-9]{0,2})+\)[0-9]{1,2}|[HNOF]2|Cl2|Br2|O3)(?![A-Za-z0-9])""")

    /** H2O → H₂O */
    fun chemistry(s: String) = compound.replace(s) { m -> m.value.map { if (it in '0'..'9') '₀' + (it - '0') else it }.joinToString("") }
}
