package com.waraqati.app

import com.waraqati.app.core.*
import com.waraqati.app.offline.VisualText
import org.junit.Assert.*
import org.junit.Test

/** Negative numbers and sums in Arabic exams. */
class NegativeTest {
    private fun read(paper: String): String { val w = paper.split(" "); return VisualText.order(w, true).joinToString(" ") { VisualText.word(w[it.index], !it.ltr) } }

    @Test fun readsSumsFromRightToLeft() {
        assertEquals("احسب -٢ + ٥ = …", read("… = ٥ + ٢- بسحا"))
        assertEquals("العدد -٧ هو", read("وه ٧- ددعلا"))
        assertEquals("٣×٤", read("٤×٣"))
    }

    @Test fun readsLatinDigits() {
        assertEquals("العدد -7 هو", read("وه -7 ددعلا"))
        assertEquals("1- احسب", read("بسحا -1"))
        assertEquals("احسب 5 + 2 = …", read("5 + 2 = … بسحا"))
    }

    @Test fun readsComparisonsAndAbsoluteValues() {
        assertEquals("|-٥| ◯ -٧", read("٧- ◯ |٥-|"))
        assertEquals("-٣ + |-٤| = …", read("… = |٤-| + ٣-"))
        assertEquals("قارن |-9| ◯ -7", read("|-9| ◯ -7 نراق"))
        assertEquals("العدد (-5) هو", read("وه (-5) ددعلا"))
        assertEquals("أ- -٩ ب- ٩", read("٩ -ب ٩- -أ"))
        assertEquals("رتب -٥ ، ٩ ، -٨", read("٨- ، ٩ ، ٥- بتر"))
    }

    @Test fun easternDigitsReachTheWholeSum() {
        assertEquals("-٢ + ٥ = ........", Bidi.digits("-2 + 5 = ........", true))
        assertEquals("حل 3x + 5 = 20", Bidi.digits("حل 3x + 5 = 20", true))
        assertTrue(Bidi.runs("-٢ + ٥ = ........").none { it.ltr })
    }

    @Test fun absoluteValuesAreNotTables() {
        val e = ExamParser.parse("السؤال الأول: أجد ناتج\n|-٥| + |٤| =\n|-٧| ◯ |٧|\n| الاسم | العدد |\n| علي | 5 |")
        assertEquals(listOf(Kind.QUESTION, Kind.TEXT, Kind.TEXT, Kind.TABLE), e.blocks.map { it.kind })
        assertTrue(e.blocks[1].text.contains("|-٥| + |٤| ="))
    }

    @Test fun minusIsNeverLost() {
        val e = ExamParser.parse("السؤال الأول: اختر\n1- الناتج هو\nأ- ٩ ب- -٩ ج- −١ د- ١\nالسؤال الثاني: قارن\n٩ - -٢ ◯ ٩ + -٢\n-١ - ٤ = ........\n1/2 + 3 = ........\nمعكوس العدد -٧\nالسؤال الثالث: رتب: -١ ، ٩ ، -٨")
        assertEquals("٩\n-٩\n-١\n١", e.blocks[2].text.replace('−', '-'))
        assertEquals(listOf("٩ - -٢ ◯ ٩ + -٢", "-١ - ٤ = ........", "1/2 + 3 = ........", "معكوس العدد -٧"), e.blocks.subList(4, 8).map { it.text })
        assertTrue(e.blocks[8].text.endsWith("-٨"))
    }

    @Test fun prefixedWordsStay() = assertEquals("اختبار لمادة الرياضيات", Corrector.words("اختبار لمادة الرياضيات", true))
}
