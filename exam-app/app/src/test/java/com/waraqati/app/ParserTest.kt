package com.waraqati.app

import com.waraqati.app.core.*
import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    private fun dump(e: Exam) = e.blocks.joinToString("\n") { "${it.kind}|${it.text.replace("\n", " ¦ ")}|${it.marks}" }

    /** Real output of the on-device model on a photographed page, mistakes included. */
    private val page = """
        بسم الله الرحمن الرحيم
        اختبار مادة العلوم
        الزمن: ساعة ونصف
        الدرجة: 30
        الاسم: ........................
        الضوال الأول: ضع علامة (√) أو (X) أمام العبارة التالية. (10 درجات)
        1- تتكون الذرة من نواة والكترونات تدور حولها. ( )
        2- الماء مركب كيميائي رمزه ( ).H2O
        3- تقاس القوة بوحدة الجول (
        الضوال الثاني. افتر الاجابة الصحيحه (10 درجات)
        1- وحدة قياس شدة التيار الكهربائي هي
        أ- الفولت ب- الأمبير ج- الأوم ر- الواط
        2- الكوكب الأقرب إلى الشمس هو
        أ- الزهرة
        ب- الأرض
        ج- عطارد
        ر- المريخ
        السؤال الثالث: علل لما يأتي: 10) درجات
        1- يطفو الخشب على سطح الماء.
        2- تصدأ المسامير الحديدية عند تعرضها للهواء الرطب.
        مع تمنياتي لكم بالنجاح      معلم المادة: أحمد سالم
    """.trimIndent()

    @Test fun structure() {
        val e = ExamParser.parse(page); val d = dump(e)
        println(d)
        assertEquals("اختبار مادة العلوم", e.title)
        val q = e.blocks.filter { it.kind == Kind.QUESTION }
        assertEquals(listOf("السؤال الأول: ضع علامة (✓) أو (✗) أمام العبارة التالية", "السؤال الثاني: اختر الإجابة الصحيحة", "السؤال الثالث: علل لما يأتي"), q.map { it.text })
        assertEquals(listOf("10 درجات", "10 درجات", "10 درجات"), q.map { it.marks })
        assertEquals(3, e.blocks.count { it.kind == Kind.TRUE_FALSE })
        assertTrue(d, "2- الماء مركب كيميائي رمزه H₂O|" in d)
        assertEquals(listOf(listOf("الفولت", "الأمبير", "الأوم", "الواط"), listOf("الزهرة", "الأرض", "عطارد", "المريخ")), e.blocks.filter { it.kind == Kind.OPTIONS }.map { it.lines })
        assertEquals(4, e.blocks.count { it.kind == Kind.ITEM })
        assertEquals(1, e.blocks.count { it.kind == Kind.FOOTER })
        assertTrue(e.rtl)
    }

    @Test fun math() {
        val e = ExamParser.parse("""
            اختبار الرياضيات للصف التاسع
            س1: أوجد ناتج ما يلي: (6 درجات)
            أ) 3x + 5 = 20
            ب) ${'$'}\frac{2}{3} + \frac{1}{4}${'$'} = ....................
            ج) 125 - 48 = ........
            س2: حل المعادلة: x^2 - 5x + 6 = 0 (6 درجات)
            س3: مستطيل طوله 12 سم وعرضه 7 سم، احسب محيطه ومساحته. (10 درجات)
            انتهت الأسئلة
        """.trimIndent())
        println(dump(e))
        assertEquals(3, e.blocks.count { it.kind == Kind.ITEM })
        assertEquals("ب) 2/3 + 1/4 = ........", e.blocks.filter { it.kind == Kind.ITEM }[1].text)
        assertTrue(e.blocks.any { it.text == "س2: حل المعادلة: x² - 5x + 6 = 0" && it.marks == "6 درجات" })
    }

    @Test fun english() {
        val e = ExamParser.parse("""
            English Exam - Grade 7
            Time: 1 hour      Marks: 20
            Q1: Choose the correct answer: (8 marks)
            1- She ....... to school every day.
            a) go    b) goes    c) going    d) gone
            Q2: Put (T) or (F): (6 marks)
            1- The sun rises in the west. (    )
            Good luck
        """.trimIndent())
        println(dump(e))
        assertFalse(e.rtl)
        assertEquals(listOf("go", "goes", "going", "gone"), e.blocks.first { it.kind == Kind.OPTIONS }.lines)
        assertEquals("Q1: Choose the correct answer", e.blocks.first { it.kind == Kind.QUESTION }.text)
        assertEquals("8 marks", e.blocks.first { it.kind == Kind.QUESTION }.marks)
        assertEquals(1, e.blocks.count { it.kind == Kind.TRUE_FALSE })
        assertEquals(listOf("Time: 1 hour", "Marks: 20"), e.blocks.first { it.kind == Kind.INFO }.lines)
    }

    @Test fun formulasStayTogether() {
        assertEquals(listOf("حل: " to false, "3x + 5 = 20" to true), Bidi.runs("حل: 3x + 5 = 20").map { it.text to it.ltr })
        assertTrue(Bidi.runs("1- عرف الذرة (10) درجات").none { it.ltr })
        assertEquals("طوله ١٢ سم و H2O", Bidi.digits("طوله 12 سم و H2O", true))
        assertTrue(Bidi.runs("س + 5 = 20").none { it.ltr && it.text.contains("س") })
    }

    @Test fun chemistry() {
        assertEquals("H₂SO₄ + Ca(OH)₂ → CaSO₄ و CO₂ و O₂", Corrector.chemistry("H2SO4 + Ca(OH)2 → CaSO4 و CO2 و O2"))
        for (s in listOf("Q2: 3x + 5 = 20", "F = 20 N", "س2", "x2 + 1", "A4", "COVID19")) assertEquals(s, Corrector.chemistry(s))
        assertEquals(listOf("رمزه " to false, "H₂O" to true), Bidi.runs("رمزه H₂O").map { it.text to it.ltr })
    }

    @Test fun loops() {
        val good = "1- نص أول\n2- نص ثان\n3- نص ثالث"
        assertEquals(good, com.waraqati.app.offline.Loops.trim(good))
        val bad = good + "\n4- الأرض\n5- عطارد\n6- الأرض\n7- عطارد\n8- الأرض\n9- عطارد"
        assertTrue(com.waraqati.app.offline.Loops.looping(bad))
        assertEquals(good + "\n4- الأرض\n5- عطارد", com.waraqati.app.offline.Loops.trim(bad))
    }

    @Test fun scienceIsNotRewritten() {
        val s = "3- عرف: الحمض، القاعدة، المؤشر، علة تسمية النبات"
        assertEquals(s, ExamParser.parse("س1: أجب\n$s").blocks[1].text)
    }

    @Test fun doubtfulWordsReachTheTeacher() {
        val c = com.waraqati.app.offline.Certainty()
        for ((t, p) in listOf("1- يت" to .9f, "بخر" to .3f, " الماء، رمزه " to .95f, "H2O" to .4f, "\n" to .9f)) c.add(t.toByteArray(), p)
        assertEquals(setOf("يتبخر", "H2O"), c.doubts())
        val b = ExamParser.parse(listOf(ExamParser.Part.Text("س1: علل\n1- يتبخر الماء رمزه H2O", c.doubts()))).blocks
        assertTrue(b[0].doubts.isEmpty()); assertEquals(setOf("يتبخر", "H₂O"), b[1].doubts)
        assertEquals(listOf("يتبخر", "H₂O"), b[1].doubtful().map { b[1].text.substring(it) })
        assertTrue(b[1].copy(text = "1- يطفو الخشب").doubtful().isEmpty())
    }

    @Test fun claudeQuestionMarksAreNotPrinted() {
        val b = ExamParser.parse("س1: علل\n1- يطفو الخشب [؟] على الماء. [؟]").blocks[1]
        assertEquals("1- يطفو الخشب على الماء.", b.text); assertEquals(setOf("الخشب", "الماء"), b.doubts)
    }

    @Test fun pagesAreCutOnlyWhenVeryTall() {
        val rows = IntArray(1000) { if (it % 40 < 25) 60 else 0 }
        assertEquals(1, com.waraqati.app.offline.Rows.cut(rows, 850.0).size)
        val c = com.waraqati.app.offline.Rows.cut(rows, 400.0)
        assertEquals(2, c.size); assertEquals(c[0].second, c[1].first); assertTrue(rows[c[0].second] == 0)
    }

    @Test fun drawingsGoBackToTheirPlace() {
        val t = ExamParser.Part.Text("اختبار الهندسة\nالسؤال الأول: احسب مساحة المثلث\nالسؤال الثاني: عرف ما يلي\n1- المستطيل: ........", setOf("عرف"))
        val fig = com.waraqati.app.offline.PagePrep.Figure(ByteArray(1), .55)
        val p = com.waraqati.app.offline.Rows.interleave(t, listOf(fig))
        assertEquals(3, p.size); assertTrue(p[1] is ExamParser.Part.Figure); assertTrue((p[0] as ExamParser.Part.Text).text.endsWith("المثلث"))
        assertEquals(listOf<Any>(t), com.waraqati.app.offline.Rows.interleave(t, emptyList()))
        assertEquals(1, com.waraqati.app.offline.Rows.interleave(ExamParser.Part.Text(""), listOf(fig)).size)
    }

    @Test fun headerWithoutColonsAndMisreadFooter() {
        val b = ExamParser.parse("اختبار مارة العلوم\nالزمن ساعة ونصف\nالاسم ............\nالسؤال الأول ضع علامة (✓) أو (×)\n1- الماء رمزه ( ). H2O\nمعام المارة أحمد سالم").blocks
        assertEquals("اختبار مادة العلوم", b[0].text)
        assertEquals("الزمن: ساعة ونصف\nالاسم: ........", b[1].text)
        assertEquals("1- الماء رمزه H₂O", b[3].text); assertEquals("معلم المادة أحمد سالم", b[4].text); assertEquals(Kind.FOOTER, b[4].kind)
    }

    @Test fun plainWritingIsNotAHeading() {
        val e = ExamParser.parse(listOf(ExamParser.Part.Text("الاسم: ........\nتتكون الورقة من سطح أخضر عريض\nيرتبط بالساق بعرق صغير")))
        assertEquals(listOf(Kind.INFO, Kind.ITEM, Kind.ITEM), e.blocks.map { it.kind })
        assertTrue(e.blocks[1].text.contains("سطح أخضر عريض"))
    }
}
