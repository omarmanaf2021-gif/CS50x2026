package com.waraqati.app.core

/** Turns the plain transcription of a page into a structured exam that can be typeset. */
object ExamParser {
    /** A part of the page in reading order: text read by the model, or a drawing cut out of the photo. */
    sealed interface Part {
        data class Text(val text: String, val doubts: Set<String> = emptySet()) : Part
        class Figure(val png: ByteArray) : Part
    }

    private const val D = "0-9٠-٩"
    private val marksRe = Regex("""[(\[]?\s*([$D]+(?:[.,/][$D]+)?|½|درجتان|درجة واحدة)\s*[)\]]?\s*(درجات|درجه|درجة|علامات|علامة|marks?|points?|pts?)?\s*[)\]]?\.?""", RegexOption.IGNORE_CASE)
    private val marksUnit = Regex("""درج(ات|ه|ة|تان)|علام(ات|تان)|\b(marks?|points?|pts?)\b""", RegexOption.IGNORE_CASE)
    private val qShort = Regex("""^\s*(س|Q|Question)\s*[:.\-/]?\s*([$D]{1,2})\s*[:.\-/)]*\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val numbered = Regex("""^\s*[-–(]?\s*([$D]{1,2})\s*[-–).:ـ/]+\s*(?=\S)(.*)$""")
    private val trailingNumber = Regex("""^(.*\S)\s*(?:[-–]\s+|\.\s*)([$D]{1,2})\s*$""")
    private val emptyParens = Regex("""\(\s*[.…]*\s*\)""")
    private val dotsOnly = Regex("""^[\s.…_\-ـ]{6,}$""")
    private val arLetters = listOf("أ", "ب", "ج", "د", "هـ", "و")
    private val enLetters = listOf("a", "b", "c", "d", "e", "f")
    private val arMark = Regex("""(?:^|(?<=[\s\-–|،]))[(]?(أ|ا|إ|ب|ج|ح|خ|د|ر|ذ|هـ|ه|و)\s*[-–).:ـ/]+\s*""")
    private val enMark = Regex("""(?:^|(?<=[\s\-–|,]))[(]?([a-fA-F])\s*[-–).:]+\s*""")
    private val titleRe = Regex("""اختبار|إختبار|امتحان|إمتحان|\b(exam|test|quiz)\b""", RegexOption.IGNORE_CASE)
    private val footerRe = Regex("""^(مع\s+(أطيب\s+)?(تمني|أمني|خالص)|انتهت\s+الأ?ا?سئل|بالتوفيق|والله\s+(ولي\s+)?ال?موفق|معلم(ة)?\s+المادة|مدرس(ة)?\s+المادة|أ\s*/|good\s*luck|best wishes|the end|teacher)""", RegexOption.IGNORE_CASE)
    private val infoKey = Regex("""(?:اسم\s+الطالبة?|الاسم|الإسم|المادة|الصف|الشعبة|الفصل|الزمن|التاريخ|اليوم|الدرجة(?:\s+الكلية)?|العام\s+الدراسي|المدرسة|رقم\s+الجلوس|معلم\s+المادة|Student'?s?\s+name|Name|Grade|Class|Subject|Time|Date|Total\s+marks|Marks|School|Teacher)\s*[:：/]""", RegexOption.IGNORE_CASE)
    private val trueFalseRe = Regex("""علامة\s*\(?\s*[✓√صX✗×]|صح\S*\s+أو\s+خط|\(\s*[✓√]\s*\)|\(\s*T\s*\)|true\s*(or|/|and)\s*false""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): Exam = parse(listOf(Part.Text(raw)))

    private val unsure = Regex("""([\p{L}\p{N}\p{M}]+)([^\p{L}\p{N}\s]*)\s*\[\s*[؟?]\s*]""")

    /** Moves the reader's "word [؟]" marks out of the text and remembers the words. */
    private fun unmark(p: Part.Text): Part.Text {
        val found = unsure.findAll(p.text).map { it.groupValues[1] }.toSet()
        return if ('[' !in p.text) p else Part.Text(unsure.replace(p.text, "$1$2").replace(Regex("""\s*\[\s*[؟?]\s*]"""), ""), p.doubts + found)
    }

    fun parse(parts: List<Part>): Exam {
        val clean = parts.map { if (it is Part.Text) unmark(it) else it }
        val doubts = clean.filterIsInstance<Part.Text>().flatMapTo(HashSet()) { p -> p.doubts + p.doubts.map(Corrector::chemistry) }
        val exam = structure(clean)
        if (doubts.isEmpty()) return exam
        return Exam(exam.blocks.map { b -> val all = b.copy(doubts = doubts); b.copy(doubts = all.doubtful().map { b.text.substring(it) }.toSet()) })
    }

    private fun structure(parts: List<Part>): Exam {
        val out = ArrayList<Block>()
        var tfMode = false
        for (part in parts) {
            if (part is Part.Figure) { out += Block(Kind.FIGURE, "", image = part.png); continue }
            val lines = (part as Part.Text).text.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            var i = 0
            while (i < lines.size) {
                val source = lines[i].trim()
                val line = Corrector.typography(source)
                i++
                if (line.isEmpty() || line.matches(Regex("""^[|\s:\-]+$""")) && '|' in line) continue
                if (line.count { it == '|' } >= 2 && !absolute(line)) { appendRow(out, line); continue }

                val question = question(line)
                if (question != null) {
                    tfMode = trueFalseRe.containsMatchIn(question.text)
                    out += if (fingerprint(source) != fingerprint(question.text + question.marks)) question.copy(original = source) else question
                    continue
                }
                val started = out.any { it.kind == Kind.QUESTION || it.kind == Kind.ITEM || it.kind == Kind.TRUE_FALSE || it.kind == Kind.OPTIONS }
                val closing = teacherTypo.replace(line, "معلم المادة")
                if (footerRe.containsMatchIn(closing) || started && footerRe.containsMatchIn(Corrector.words(closing, true))) { out += Block(Kind.FOOTER, columns(Corrector.words(closing, true)).joinToString("\n")); continue }
                if (!started) {
                    header(line, out)?.let { continue }
                }
                if (dotsOnly.matches(line)) {
                    val prev = out.lastOrNull()
                    if (prev?.kind == Kind.ANSWER) out[out.size - 1] = prev.copy(text = (prev.text.toInt() + 1).toString())
                    else out += Block(Kind.ANSWER, "1")
                    continue
                }
                // "أ- .. ب- .. ج- .." on one line, possibly after the question text
                val inline = options(line)
                if (inline != null) {
                    if (inline.first.isNotBlank()) out += item(inline.first, tfMode)
                    out += Block(Kind.OPTIONS, inline.second.joinToString("\n"))
                    continue
                }
                // the same letters, one per line
                val stacked = stackedOptions(lines, i - 1)
                if (stacked != null) { out += Block(Kind.OPTIONS, stacked.joinToString("\n")); i += stacked.size - 1; continue }
                out += item(line, tfMode)
            }
        }
        return Exam(number(plainPage(out)))
    }

    /** A page with neither a title nor a question is plain writing, so its lines do not belong in the heading. */
    private fun plainPage(out: List<Block>): List<Block> {
        if (out.any { it.kind == Kind.TITLE || it.kind == Kind.QUESTION }) return out
        return out.flatMap { b ->
            if (b.kind != Kind.INFO) return@flatMap listOf(b)
            val (fields, lines) = b.text.lines().partition { infoKey.containsMatchIn(it) }
            (if (fields.isEmpty()) emptyList() else listOf(b.copy(text = fields.joinToString("\n")))) + lines.map { Block(Kind.ITEM, it) }
        }
    }

    // ---- questions ----------------------------------------------------------------------------------------------

    private fun question(line: String): Block? {
        val words = line.split(Regex("\\s+"), limit = 3)
        var body: String? = null; var label = ""
        if (words.size >= 2 && Corrector.looksLike(words[0].trim('(', ')', ':', '.'), "السؤال", 2) && words[0].length >= 5) {
            val ord = words[1].trim(':', '.', '-', '،', '(', ')')
            val n = Corrector.ordinal(ord)
            val digit = Regex("[$D]{1,2}").matches(ord)
            if (n != null || digit) {
                label = "السؤال " + (n?.let(Corrector::ordinalWord) ?: ord)
                body = words.getOrElse(2) { "" }
            }
        }
        if (body == null) qShort.find(line)?.let {
            val latin = it.groupValues[1].first() in "Qq"
            label = (if (latin) "Q" else "س") + it.groupValues[2]; body = it.groupValues[3]
        }
        val b = body ?: return null
        val (text, marks) = takeMarks(b.trimStart(':', '-', '.', '/', ')', ' '))
        val fixed = Corrector.instruction(Corrector.words(text, fuzzy = true).trim()).trimEnd('.', ' ').let { if (it.endsWith("(") || it.endsWith(")") && '(' !in it) it.dropLast(1).trim() else it }
        return Block(Kind.QUESTION, if (fixed.isEmpty()) "$label:" else "$label: $fixed", marks)
    }

    /** Extracts "(10 درجات)", also in the scrambled forms OCR produces such as "10) درجات". */
    fun takeMarks(s: String): Pair<String, String> {
        val hit = marksRe.findAll(s).lastOrNull { marksUnit.containsMatchIn(it.value) } ?: return s to ""
        val rest = (s.removeRange(hit.range)).replace(Regex("""\(\s*\)|\s+[)(]\s*$|[:.]\s*(?=\s*$)"""), " ").replace(Regex(" {2,}"), " ").trim().trimEnd(':', '.', ' ')
        val unit = hit.groupValues[2].ifEmpty { "" }
        val n = hit.groupValues[1]
        return rest to listOf(n, when (unit) { "درجه" -> "درجة"; else -> unit }).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** "9 - -2 ◯ 9 + -2" and "1/2 + 3 =" begin with a number that is not numbering. */
    private fun sum(line: String) = line.any { it in "=◯○" } && line.none { it.isLetter() } && sumRe.containsMatchIn(line)
    private val sumRe = Regex("""^\s*[-–−]?[$D]+(?:\s+[-–−]|[/.][$D]|\s*[+×÷*=<>◯○])""")

    // ---- items --------------------------------------------------------------------------------------------------

    private fun item(line0: String, tfMode: Boolean): Block {
        var line = line0.trim()
        if (sum(line)) return Block(Kind.TEXT, line)
        // Right-to-left confusion: "النص. - 1" → "1- النص."
        if (numbered.find(line) == null) trailingNumber.find(line)?.let { m ->
            if (Bidi.isRtl(m.groupValues[1]) && !Bidi.runs(line).any { it.ltr }) line = "${m.groupValues[2]}- ${m.groupValues[1].trimStart('-', '–', ' ')}"
        }
        val lead = Regex("""^\(\s*[.…]*\s*\)\s*""").find(line)
        val hadParens = emptyParens.containsMatchIn(line)
        val m = numbered.find(if (lead != null) line.substring(lead.range.last + 1) else line)
        if (tfMode && (m != null || hadParens) || hadParens && m != null) {
            val body = emptyParens.replace(m?.groupValues?.get(2) ?: line, " ").replace(Regex(" {2,}"), " ").replace(Regex("""\s*[()]\s*$"""), "").replace(Regex("""\s\.\s*(?=[A-Za-z])"""), " ").trim()
            return Block(Kind.TRUE_FALSE, Corrector.words((m?.let { "${it.groupValues[1]}- " } ?: "") + body, false))
        }
        if (m != null) return Block(Kind.ITEM, Corrector.words("${m.groupValues[1]}- ${m.groupValues[2].trim()}", false))
        val letter = arMark.find(line)?.takeIf { it.range.first == 0 } ?: enMark.find(line)?.takeIf { it.range.first == 0 }
        if (letter != null) return Block(Kind.ITEM, "${letter.groupValues[1].let { if (it == "ا") "أ" else it }}) ${Corrector.words(line.substring(letter.range.last + 1).trim(), false)}")
        return Block(Kind.TEXT, Corrector.words(line, false))
    }

    /** Fills gaps such as "1, 2, 7, 4" → "1, 2, 3, 4" inside one question. */
    private fun number(blocks: List<Block>): List<Block> {
        val out = blocks.toMutableList()
        var expected = 1
        for ((i, b) in blocks.withIndex()) {
            if (b.kind == Kind.QUESTION) { expected = 1; continue }
            if (b.kind != Kind.ITEM && b.kind != Kind.TRUE_FALSE) continue
            val m = Regex("""^([$D]{1,2})- (.*)$""", RegexOption.DOT_MATCHES_ALL).find(b.text)
            if (m == null) { if (b.kind == Kind.TRUE_FALSE && b.text.first().isLetter()) { out[i] = b.copy(text = "$expected- ${b.text}"); expected++ }; continue }
            val n = m.groupValues[1].map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("").toInt()
            val next = blocks.drop(i + 1).takeWhile { it.kind != Kind.QUESTION }.firstNotNullOfOrNull { Regex("^([0-9]{1,2})- ").find(it.text)?.groupValues?.get(1)?.toInt() }
            if (n != expected && next == expected + 1) out[i] = b.copy(text = "$expected- ${m.groupValues[2]}", original = b.text) else expected = n
            expected++
        }
        return out
    }

    // ---- multiple choice ----------------------------------------------------------------------------------------

    private fun letterIndex(s: String): Int = when (s) {
        "أ", "ا", "إ" -> 0; "ب" -> 1; "ج", "ح", "خ" -> 2; "د", "ر", "ذ" -> 3; "ه", "هـ" -> 4; "و" -> 5
        else -> enLetters.indexOf(s.lowercase())
    }

    /** Separators before an option's text; the minus of "ب- -9" is not one of them. */
    private val optionLead = Regex("""^(?:[|،,\s]|[-–](?![$D]))+""")

    /** Finds a run أ ب ج (د) in order. Returns (text before the options, options). */
    private fun options(line: String): Pair<String, List<String>>? {
        for ((re, letters) in listOf(arMark to arLetters, enMark to enLetters)) {
            val hits = ArrayList<MatchResult>()
            for (m in re.findAll(line)) if (letterIndex(m.groupValues[1]) == hits.size) hits += m
            if (hits.size < 2) continue
            val before = line.substring(0, hits[0].range.first).trim()
            // "س: أ- عرف  ب- علل" keeps long sub-questions as they are
            val texts = hits.mapIndexed { i, m ->
                line.substring(m.range.last + 1, if (i + 1 < hits.size) hits[i + 1].range.first else line.length).trimEnd('-', '–', '|', '،', ',', ' ').replace(optionLead, "")
            }
            if (texts.any { it.isEmpty() } || texts.any { it.length > 60 }) continue
            return before to texts.map { Corrector.words(it, false) }.also { _ -> letters }
        }
        return null
    }

    private fun stackedOptions(lines: List<String>, start: Int): List<String>? {
        for (re in listOf(arMark, enMark)) {
            val found = ArrayList<String>()
            var k = start
            while (k < lines.size) {
                val l = Corrector.typography(lines[k]).trimStart('-', ' ')
                val m = re.find(l)?.takeIf { it.range.first == 0 && letterIndex(it.groupValues[1]) == found.size } ?: break
                val t = l.substring(m.range.last + 1).trim()
                if (t.length > 40 || '=' in t || "...." in t || t.endsWith("؟") || t.isEmpty()) break
                found += t; k++
            }
            if (found.size >= 3) return found
        }
        return null
    }

    // ---- header and tables --------------------------------------------------------------------------------------

    private val bareKey = Regex("""^(الاسم|الإسم|اسم\s+الطالبة?|الصف|الشعبة|الزمن|التاريخ|اليوم|الدرجة|المدرسة)\s+(?=[^\s:])""")
    private val teacherTypo = Regex("""^مع[لا]م\s+الما[ردذ][ةه](?=\s|$)""")
    private val subjectTypo = Regex("""^(اختبار|امتحان)\s+(?:ماده|مارة|ماره|مارد)(?=\s)""")

    private fun header(raw: String, out: MutableList<Block>): Block? {
        // "الزمن ساعة ونصف" without a colon is still a field
        val line = subjectTypo.replace(bareKey.replace(raw, "$1: "), "$1 مادة")
        val keys = infoKey.findAll(line).toList()
        val title = titleRe.containsMatchIn(line)
        val hasTitle = out.any { it.kind == Kind.TITLE }
        if (numbered.containsMatchIn(line) && keys.isEmpty() && !title) return null
        if (keys.isNotEmpty() || !hasTitle) {
            val cols = columns(line)
            val fields = ArrayList<String>()
            for (c in cols) {
                val inner = infoKey.findAll(c).toList()
                val head = if (inner.isEmpty()) c else c.substring(0, inner[0].range.first).trim()
                if (head.isNotEmpty() && titleRe.containsMatchIn(head) && !hasTitle && out.none { it.kind == Kind.TITLE }) out += Block(Kind.TITLE, Corrector.words(head, true))
                else if (head.isNotEmpty()) fields += Corrector.words(head, true)
                inner.forEachIndexed { i, m -> fields += Corrector.words(c.substring(m.range.first, if (i + 1 < inner.size) inner[i + 1].range.first else c.length).trim(' ', '-', '،'), true) }
            }
            if (fields.isNotEmpty()) {
                val at = out.indexOfFirst { it.kind == Kind.INFO }
                if (at >= 0) out[at] = out[at].copy(text = out[at].text + "\n" + fields.joinToString("\n"))
                else out += Block(Kind.INFO, fields.joinToString("\n"))
            }
            return out.last()
        }
        return null
    }

    private fun columns(line: String) = line.split(Regex("""\s{3,}|\t+""")).map { it.trim() }.filter { it.isNotEmpty() }

    /** "|-5| + |4| =" is a sum with absolute values, not a table row. */
    private fun absolute(line: String): Boolean {
        val rest = absoluteRe.replace(line, " "); return '|' !in rest && rest.any { it in "+-−×÷=<>◯○" }
    }
    private val absoluteRe = Regex("""\|[-−+×\s0-9٠-٩A-Za-zسصع]{1,12}\|""")

    private fun appendRow(out: MutableList<Block>, line: String) {
        val row = line.trim().trim('|').split('|').joinToString(" | ") { it.trim() }
        val prev = out.lastOrNull()
        if (prev?.kind == Kind.TABLE) out[out.size - 1] = prev.copy(text = prev.text + "\n" + row) else out += Block(Kind.TABLE, row)
    }

    private fun fingerprint(s: String) = s.filter { it.isLetter() }.toList().sorted()

    fun optionLetter(i: Int, rtl: Boolean) = (if (rtl) arLetters else enLetters).getOrElse(i) { "${i + 1}" }
}
