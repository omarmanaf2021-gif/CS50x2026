package com.waraqati.app

import com.waraqati.app.offline.Lexicon
import com.waraqati.app.offline.LineCutter
import com.waraqati.app.offline.VisualText
import org.junit.Assert.*
import org.junit.Test

class FastReaderTest {
    private fun logical(v: String): String { val w = v.split(' '); return VisualText.order(w, true).joinToString(" ") { VisualText.word(w[it.index], !it.ltr) } }

    @Test fun paperOrderBecomesReadingOrder() {
        for ((v, l) in listOf("(تاجرد 6) :يلي ام جتان دجوأ :1س" to "س1: أوجد ناتج ما يلي: (6 درجات)", "3x + 5 = 20 (أ" to "أ) 3x + 5 = 20", "H2O هزمر ءاملا -2" to "2- الماء رمزه H2O",
            "… × لوطلا = ليطتسملا ةحاسم (1" to "1) مساحة المستطيل = الطول × …", "125 - 48 = … (ب" to "ب) 125 - 48 = …", "2024/5/12 :خيراتلا" to "التاريخ: 2024/5/12")) assertEquals(l, logical(v))
    }

    /** 600 lines whose paper order was made by an independent implementation of the Unicode rules. */
    @Test fun agreesWithUnicode() {
        val rows = javaClass.getResource("/visual.tsv")!!.readText().lines().map { it.split('\t') }
        val bad = rows.filter { logical(it[0]) != it[1] }
        bad.take(25).forEach { println("${it[1]}\n   -> ${logical(it[0])}") }
        assertTrue("${bad.size} of ${rows.size} differ", bad.size <= rows.size / 50)
    }

    @Test fun lexiconRepairsOnlyClearCases() {
        val lex = Lexicon(listOf("الماء", "الذرة", "العلوم", "القوة", "النواة"))
        assertEquals("الذرة", lex.fix("الدرة", .4f)); assertEquals("(العلوم)", lex.fix("(العلوج)", .4f) ?: lex.fix("(ألعلوم)", .4f))
        val en = Lexicon(listOf("english", "goes", "تعرضها", "للهواء"))
        assertEquals("English", en.fix("Englisk", .5f)); assertNull(en.fix("NaCl", .4f)); assertNull(en.fix("goes", .4f)); assertEquals("تعرضها للهواء.", en.fix("تعرضهاللهواء.", .9f))
        assertNull(lex.fix("الدرة", .95f)); assertNull(lex.fix("والماء", .3f)); assertNull(lex.fix("زرافة", .3f))
    }

    @Test fun examMarksArePutRight() {
        assertEquals("1- تدور حولها، (    )", com.waraqati.app.offline.Habits.fix("1- تدور حولها، ) )"))
        assertEquals("أ- الفولت ب- الأمبير ج- الأوم", com.waraqati.app.offline.Habits.fix("أ- الفولت بد الأمبير ج- الأوم"))
        assertEquals("أ- الزهرة ب- الأرض ج- عطارد", com.waraqati.app.offline.Habits.fix("أ- الزهرة ب الأرض ج- عطارد"))
        assertEquals("تدور حولها", com.waraqati.app.offline.Habits.fix("| تدور | حولها")); assertEquals("|-٥| ◯ ٧", com.waraqati.app.offline.Habits.fix("|-٥| ◯ ٧ |"))
        for (same in listOf("|-٥| + |٤| =", "|٢ - ٧|", "f(x) = (2)", "ضع علامة (✓) أو (✗)", "أ- الفولت    ب- الأمبير    ج- الأوم")) assertEquals(same, com.waraqati.app.offline.Habits.fix(same))
    }

    @Test fun findsLines() {
        val p = DoubleArray(400) { if (it in 60..340 && it % 30 < 14) 60.0 else 0.0 }
        assertEquals(30, LineCutter.pitch(p)); assertEquals(10, LineCutter.peaks(p, 30).size)
    }
}
