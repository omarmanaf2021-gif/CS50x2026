package com.waraqati.app.core

/**
 * A geometric figure described in words, kept as the text of a FIGURE block:
 * the type, then the letters of its corners, then its measures, e.g. "TRIANGLE\nأ,ب,ج\n5 سم,,3 سم".
 */
data class ShapeSpec(val type: Type, val points: List<String> = emptyList(), val sides: List<String> = emptyList()) {
    /** [corners] and [measures] name the fields that may be filled in. */
    enum class Type(val label: String, val corners: Int, val measures: List<String>) {
        TRIANGLE("مثلث", 3, listOf("الضلع الأيسر", "القاعدة", "الضلع الأيمن")), RIGHT_TRIANGLE("مثلث قائم", 3, listOf("الضلع القائم", "القاعدة", "الوتر")), EQUILATERAL("متساوي الأضلاع", 3, listOf("الأيسر", "القاعدة", "الأيمن")),
        SQUARE("مربع", 4, listOf("الأيسر", "الأسفل", "الأيمن", "الأعلى")), RECTANGLE("مستطيل", 4, listOf("الأيسر", "الأسفل", "الأيمن", "الأعلى")), PARALLELOGRAM("متوازي أضلاع", 4, listOf("الأيسر", "الأسفل", "الأيمن", "الأعلى")),
        TRAPEZOID("شبه منحرف", 4, listOf("الأيسر", "الأسفل", "الأيمن", "الأعلى")), RHOMBUS("معيّن", 4, listOf("أعلى اليسار", "أسفل اليسار", "أسفل اليمين", "أعلى اليمين")),
        PENTAGON("خماسي", 5, emptyList()), HEXAGON("سداسي", 6, emptyList()), CIRCLE("دائرة", 2, listOf("نصف القطر")), ANGLE("زاوية", 3, listOf("القياس، مثل 60°")),
        NUMBER_LINE("خط الأعداد", 0, listOf("من", "إلى", "نقاط مميزة، مثل -2 3")), AXES("مستوى إحداثي", 2, listOf("من", "إلى")),
        CUBE("مكعب", 0, listOf("الحرف")), CUBOID("متوازي مستطيلات", 0, listOf("الطول", "العرض", "الارتفاع")), CYLINDER("أسطوانة", 0, listOf("نصف القطر", "الارتفاع")), CONE("مخروط", 0, listOf("نصف القطر", "الارتفاع")),
        SPHERE("كرة", 0, listOf("نصف القطر")), PYRAMID("هرم رباعي", 1, listOf("ضلع القاعدة", "الارتفاع"))
    }

    val text: String get() = listOf(type.name, points.joinToString(",").trimEnd(','), sides.joinToString(",").trimEnd(',')).joinToString("\n").trimEnd('\n')

    /** Ends of a number line or of the axes, always a range that can be drawn. */
    val range: Pair<Int, Int> get() {
        val a = number(sides.getOrNull(0)) ?: -5; val b = number(sides.getOrNull(1)) ?: 5; val lo = minOf(a, b).coerceIn(-1000, 1000); val hi = maxOf(a, b).coerceIn(-1000, 1000)
        return lo to hi.coerceIn(lo + 2, lo + if (type == Type.AXES) 20 else 40)
    }
    val marks: List<Int> get() = Regex("""[-−–]?[0-9٠-٩]+""").findAll(sides.drop(2).joinToString(" ")).mapNotNull { number(it.value) }.toList()

    companion object {
        fun parse(text: String): ShapeSpec? {
            val l = text.trim().split('\n'); val t = Type.entries.firstOrNull { it.name == l[0].trim() } ?: return null
            fun cells(i: Int) = l.getOrNull(i)?.split(',', '،')?.map { it.trim().take(24) }.orEmpty()
            return ShapeSpec(t, cells(1).take(maxOf(t.corners, 0)), if (t == Type.NUMBER_LINE) cells(2).take(12) else cells(2).take(t.measures.size))
        }
        private fun number(s: String?): Int? = s?.replace('−', '-')?.replace('–', '-')?.trim()?.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }?.joinToString("")?.toIntOrNull()
    }
}
