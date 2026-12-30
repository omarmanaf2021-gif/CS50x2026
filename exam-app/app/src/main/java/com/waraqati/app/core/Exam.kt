package com.waraqati.app.core

import java.util.concurrent.atomic.AtomicLong

enum class Kind(val label: String) {
    TITLE("عنوان"), INFO("بيانات الترويسة"), QUESTION("سؤال رئيسي"), ITEM("فقرة"), OPTIONS("خيارات"),
    TRUE_FALSE("صح / خطأ"), TEXT("نص"), ANSWER("سطور إجابة"), TABLE("جدول"), FIGURE("صورة أو رسم"), FOOTER("خاتمة")
}

/**
 * One printable piece of an exam. [text] holds the content; OPTIONS, INFO and TABLE use one entry per line
 * (table cells are separated by '|'). [original] is what was read from the paper when a correction was applied.
 */
class Block(
    val kind: Kind,
    val text: String,
    val marks: String = "",
    val image: ByteArray? = null,
    val original: String? = null,
    /** Words in [text] the reader was unsure of, until the teacher confirms them. */
    val doubts: Set<String> = emptySet(),
    val id: Long = ids.incrementAndGet(),
) {
    fun copy(kind: Kind = this.kind, text: String = this.text, marks: String = this.marks, image: ByteArray? = this.image, original: String? = this.original, doubts: Set<String> = this.doubts) =
        Block(kind, text, marks, image, original, doubts, id)

    /** Where the doubtful words are in [text]. */
    fun doubtful(text: String = this.text): List<IntRange> = if (doubts.isEmpty()) emptyList() else word.findAll(text).filter { it.value in doubts }.map { it.range }.toList()

    /** The geometric figure this block describes, if it is one; other figures are pictures. */
    val shape: ShapeSpec? get() = if (kind == Kind.FIGURE && image == null) ShapeSpec.parse(text) else null
    /** Printed size of a figure in percent; kept in [marks]. */
    val size: Int get() = marks.toIntOrNull()?.coerceIn(SIZE) ?: 100

    val lines get() = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    companion object { val SIZE = 30..160; private val ids = AtomicLong(); private val word = Regex("""[\p{L}\p{N}\p{M}]+""") }
}

data class Exam(val blocks: List<Block>) {
    /** The teacher wrote ١٢٣, so numbering and marks follow. */
    val eastern: Boolean by lazy { val t = blocks.joinToString(" ") { it.text }; t.count { it in '٠'..'٩' } > t.count { it in '0'..'9' } }
    val rtl: Boolean by lazy { Bidi.isRtl(blocks.joinToString(" ") { it.text }) }
    val title: String get() = blocks.firstOrNull { it.kind == Kind.TITLE }?.text ?: if (rtl) "امتحان" else "Exam"
}

data class Style(
    val easternDigits: Boolean = false,
    val fontSize: Int = 14,
    val frame: Boolean = true,
    /** Optional lines printed at the top corner, e.g. ministry / directorate / school. */
    val school: String = "",
    val look: Look = Look.CLASSIC,
    /** Main colour of the page, as 0xRRGGBB. */
    val color: Int = PALETTE[0],
) {
    companion object { val SIZES = 5..20; val COLORS get() = PALETTE }
}

private val PALETTE = listOf(0x1F3A6E, 0x0F6B5C, 0x8A1F3D, 0x5B3A8E, 0xA85408, 0x222222)

/** How the exam sheet is dressed. */
enum class Look(val label: String) {
    CLASSIC("كلاسيكي"), OFFICIAL("رسمي"), MODERN("عصري"), ELEGANT("أنيق"), BOXES("صناديق"), FRIENDLY("مرح")
}

object Bidi {
    const val LRM = '\u200E'
    private val arabic = '\u0600'..'\u06FF'
    fun isRtl(s: String): Boolean = s.count { it in arabic && it.isLetter() } >= s.count { it in 'a'..'z' || it in 'A'..'Z' } * 0.6

    data class Run(val text: String, val ltr: Boolean)

    private val candidate = Regex("""[(√\-−+]?[A-Za-z0-9][A-Za-z0-9²³¹⁰⁴-⁹₀-₉√πθ°^_()\[\]{}+\-−×÷*/=<>≤≥≠.…,:'% ]*""")
    private val hasOp = Regex("""[A-Za-z0-9)²³…]\s*[+\-−×÷*/=<>≤≥≠^]\s*[A-Za-z0-9(√.…]""")

    /**
     * Splits Arabic text so formulas and Latin phrases ("3x + 5 = 20", "H2O") are laid out left-to-right as units.
     * Without this a formula inside an Arabic line is printed mirrored.
     */
    fun runs(s: String): List<Run> {
        val out = ArrayList<Run>()
        var last = 0
        for (m in candidate.findAll(s)) {
            var v = m.value
            // "1- text" / "(10" : a number followed by Arabic is not a formula
            v = v.trimEnd(' ', ':', ',', '-', '−', '[', '{')
            if (!v.contains('=')) v = v.trimEnd('.', '…', ' ')
            while (v.count { it == ')' } > v.count { it == '(' } && v.endsWith(')')) v = v.dropLast(1).trimEnd()
            while (v.count { it == '(' } > v.count { it == ')' } && v.endsWith('(')) v = v.dropLast(1).trimEnd()
            var start = m.range.first
            if (v.startsWith("(") && v.count { it == '(' } > v.count { it == ')' }) { v = v.drop(1); start++ }
            val latin = v.any { it in 'a'..'z' || it in 'A'..'Z' }
            if (v.length < 2 || !(latin || hasOp.containsMatchIn(v))) continue
            if (start > last) out += Run(s.substring(last, start), false)
            out += Run(v, true)
            last = start + v.length
        }
        if (last < s.length) out += Run(s.substring(last), false)
        return out
    }

    /** Plain-string form of [runs] for engines that follow the Unicode bidi algorithm (Android text layout). */
    fun mark(s: String): String = runs(s).joinToString("") { if (it.ltr) "$LRM${it.text}$LRM" else it.text }

    fun digits(s: String, eastern: Boolean): String = if (!eastern) s else
        // Sums written with ١٢٣ run from right to left, minus sign first: "-٢ + ٥ =". Latin formulas stay as they are.
        runs(s).joinToString("") { r -> if (r.ltr && r.text.any { it in 'a'..'z' || it in 'A'..'Z' }) r.text else r.text.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("") }
}
