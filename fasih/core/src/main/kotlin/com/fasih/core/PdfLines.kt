package com.fasih.core

/** محرف كما رُسم في الصفحة: نصه، وموضعه الأفقي، وعرضه، وخط قاعدته (يزيد إلى أعلى)، وحجم خطه. */
class Glyph(val text: String, val x: Float, val w: Float, val y: Float, val size: Float)

/**
 * يعيد بناء أسطر صفحة PDF مشكولة من محارفها المرسومة.
 * في PDF تُرسم الحركة محرفا مستقلا بلا عرض، فترتيب المحارف بحسب موضعها يبعثر الحركات بين الحروف.
 * هنا تُلحق كل حركة بحرفها المجاور لها في ترتيب الرسم، ثم تُرتب الحروف وحدها.
 */
object PdfLines {
    private fun mark(c: Char) = c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06DC' || c in '\u06DF'..'\u06E4' || c == '\u06E7' || c == '\u06E8' || c in '\u06EA'..'\u06ED'
    private class Base(val g: Glyph, val text: String) { val marks = StringBuilder(); val mid get() = g.x + g.w / 2
        fun out() = if (marks.isEmpty()) text else (text + marks).let(::tidy) }

    /** نسبة الحركات إلى الحروف في الصفحة: تحدد هل تستحق هذا المسار. */
    fun ratio(gs: List<Glyph>): Float { var m = 0; var l = 0; for (g in gs) for (c in Arabic.cleanExtracted(g.text)) if (Arabic.isMark(c)) m++ else if (Arabic.isLetter(c)) l++; return if (l == 0) 0f else m.toFloat() / l }

    /** الشدة قبل الحركة، ولا تتكرر العلامة نفسها. */
    fun tidy(s: String): String { val o = StringBuilder(); var i = 0
        while (i < s.length) { if (!mark(s[i])) { o.append(s[i++]); continue }
            val a = i; while (i < s.length && mark(s[i])) i++
            s.substring(a, i).toList().distinct().sortedBy { if (it == Arabic.SHADDA) 0 else if (it == Arabic.DAGGER) 2 else 1 }.forEach(o::append) }
        return o.toString() }

    fun lines(gs: List<Glyph>): String {
        val items = gs.mapNotNull { g -> val t = Arabic.cleanExtracted(g.text).replace('\n', ' ').replace("\u0000", ""); if (t.isEmpty()) null else if (t.any(::mark)) t.trim().let { Base(g, it) } else Base(g, t) }
        val real = items.filter { it.text.any { c -> !mark(c) } }; if (real.isEmpty()) return ""
        // أترسم المحارف من اليسار إلى اليمين (فتسبق الحركة حرفها) أم بترتيب القراءة (فتتبعه)؟
        var up = 0; var down = 0
        for (i in 1 until real.size) { val a = real[i - 1].g; val b = real[i].g; if (kotlin.math.abs(a.y - b.y) < .1f * b.size && real[i].text.any(Arabic::isLetter)) { val d = b.x - a.x; if (d > 0 && d < 2 * b.size) up++ else if (d < 0 && d > -2 * b.size) down++ } }
        val visual = up >= down
        for (i in items.indices) { val m = items[i]; if (m.text.any { !mark(it) }) continue
            fun find(step: Int): Base? { var k = i + step; while (k in items.indices && items[k].text.all(::mark)) k += step; return items.getOrNull(k)?.takeIf { fits(m.g, it) } }
            val b = find(if (visual) 1 else -1) ?: real.filter { fits(m.g, it) }.minByOrNull { kotlin.math.abs(it.mid - m.g.x - m.g.w / 2) } ?: continue
            if (visual) b.marks.insert(0, m.text) else b.marks.append(m.text) }

        val rows = ArrayList<ArrayList<Base>>()
        for (b in real.sortedByDescending { it.g.y }) { val r = rows.lastOrNull(); if (r != null && r[0].g.y - b.g.y < .45f * maxOf(r[0].g.size, b.g.size)) r.add(b) else rows.add(arrayListOf(b)) }
        rows.removeAll { r -> r.all { it.text.isBlank() } }
        val gaps = rows.zipWithNext { a, b -> a[0].g.y - b[0].g.y }.sorted(); val usual = if (gaps.isEmpty()) 0f else gaps[gaps.size / 4]
        val o = StringBuilder()
        rows.forEachIndexed { i, r -> if (i > 0) o.append(if (rows[i - 1][0].g.y - r[0].g.y > usual * 1.6f) "\n\n" else "\n"); o.append(row(r)) }
        return o.toString()
    }
    private fun fits(m: Glyph, b: Base) = b.text.any(Arabic::isLetter) && kotlin.math.abs(m.y - b.g.y) < 1.3f * b.g.size && m.x > b.g.x - 1.1f * b.g.size && m.x < b.g.x + b.g.w + 1.1f * b.g.size

    private fun row(r: List<Base>): String {
        val rtl = r.any { it.text.any(Arabic::isLetter) }; val s = if (rtl) r.sortedByDescending { it.mid } else r.sortedBy { it.mid }
        val gap = if (s.count { it.text.isBlank() } * 12 >= s.size) .9f else .16f
        val t = ArrayList<String>()
        s.forEachIndexed { i, b -> if (i > 0) { val a = s[i - 1].g; val d = if (rtl) a.x - (b.g.x + b.g.w) else b.g.x - (a.x + a.w); if (d > gap * b.g.size) t.add(" ") }; t.add(b.out()) }
        if (rtl) flip(t)
        return tidy(t.joinToString("")).replace(Regex(" +([\u064B-\u0652\u0670])"), "$1")
    }
    /** الأعداد واللاتينية تُقرأ من اليسار داخل السطر العربي. */
    private fun flip(t: MutableList<String>) {
        fun lat(s: String) = s.any { it in 'A'..'Z' || it in 'a'..'z' }
        fun dig(s: String) = s.any(Char::isDigit)
        var i = 0
        while (i < t.size) { if (!lat(t[i]) && !dig(t[i])) { i++; continue }
            var end = i; var k = i + 1; var latin = lat(t[i])
            while (k < t.size && t[k].none(Arabic::isLetter)) { if (lat(t[k])) { latin = true; end = k } else if (dig(t[k]) && (latin || (end + 1 until k).none { t[it].isBlank() })) end = k; k++ }
            t.subList(i, end + 1).reverse(); i = end + 1 }
    }
}
