package com.fasih.core

import java.io.*
import java.util.zip.*
import kotlin.test.*

class CoreTest {
    companion object { val engine by lazy { File("app/src/main/assets").let { TashkeelEngine(File(it, "tashkeel.onnx").readBytes(), File(it, "vocab.txt").readLines()) } } }

    @Test fun matchesPython() {
        val rows = File("core/src/test/parity.tsv").readLines().map { it.split("\t") }
        val out = engine.diacritize(rows.map { it[0] })
        // التقسيم إلى دفعات يغير تقريب int8 قليلا، فنسمح بفروق نادرة في الحركات
        var same = 0; var all = 0
        rows.zip(out).forEach { (r, o) -> val num = Regex("[0-9\u0660-\u0669]+"); val a = r[1].replace(" ", ""); val b = num.replace(o, "0").replace(" ", ""); assertEquals(Arabic.strip(a), Arabic.strip(b))
            val words = { z: String -> z.split(Regex("(?=[^\u0621-\u0652])|\\s")).filter { it.isNotBlank() } }; val x = words(r[1].replace(" ", "\u00A0")); val y = words(num.replace(o, "0").replace(" ", "\u00A0")); all += y.size; same += x.toMutableList().let { m -> y.count { m.remove(it) } } }
        println("تطابق مع بايثون: ${100.0 * same / all}%"); assertTrue(same > all * .97)
    }

    @Test fun keepsEveryCharacter() {
        val t = "قال (المدير): بلغت 12,500 ريال!  شركة ABC—الريـاض\tو«النص» ٢٠٢٤.\n\nسطرٌ ثانٍ http://a.b/c?x=1 😀 " + "كلمة ".repeat(300) + "ا".repeat(40)
        val o = engine.diacritize(t); assertEquals(Arabic.strip(t), Arabic.strip(o)); assertTrue(Arabic.markRatio(o) > .5f)
        assertEquals("", engine.diacritize("")); assertEquals("abc 1", engine.diacritize("abc 1"))
    }
    @Test fun keepsAuthorMarks() { assertTrue("انٍ" in engine.diacritize("سطر ثانٍ")); assertTrue("كُتِبَ" in engine.diacritize("هذا كُتِبَ أمس")) }

    @Test fun modes() {
        val s = "كِتَابًا الْعِلْمُ رَبُّ هُدًى قَرَأْتُ."
        assertEquals("كِتَابا الْعِلْم رَبّ هُدى قَرَأْت.", Arabic.applyMode(s, TashkeelMode.NO_ENDINGS))
        assertEquals("كتابًا العلمُ ربُّ هدًى قرأتُ.", Arabic.applyMode(s, TashkeelMode.ENDINGS_ONLY))
    }

    @Test fun docxKeepsFormatting() {
        val xml = """<w:document xmlns:w="x"><w:body><w:p w:rsid="1"><w:pPr><w:pStyle w:val="H"/></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t>ذه</w:t></w:r><w:r><w:t xml:space="preserve">ب الولد &amp; عاد</w:t><w:tab/><w:t>1 &lt; 2</w:t></w:r></w:p><w:p/><w:tbl><w:tr><w:tc><w:p><w:r><w:t>العلم نور</w:t></w:r></w:p></w:tc></w:tr></w:tbl></w:body></w:document>"""
        val b = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> z.putNextEntry(ZipEntry("word/document.xml")); z.write(xml.toByteArray()); z.putNextEntry(ZipEntry("word/media/i.png")); z.write(byteArrayOf(1, 2, 3)) } }.toByteArray()
        val d = Docx.open(b.inputStream()); assertEquals(listOf("ذهب الولد & عاد 1 < 2", "العلم نور"), d.paragraphs)
        val out = ByteArrayOutputStream(); val v = engine.diacritize(d.paragraphs); d.write(v, out)
        val names = HashMap<String, ByteArray>(); ZipInputStream(out.toByteArray().inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; names[e.name] = z.readBytes() } }
        assertEquals(xml, Arabic.strip(String(names["word/document.xml"]!!))); assertContentEquals(byteArrayOf(1, 2, 3), names["word/media/i.png"])
        assertEquals(v, Docx.open(out.toByteArray().inputStream()).paragraphs)
        val e2 = ByteArrayOutputStream(); d.write(listOf("ذهبت البنت", v[1]), e2); assertEquals("ذهبت البنت", Docx.open(e2.toByteArray().inputStream()).paragraphs[0].trim())
    }
    @Test fun createdDocxReopens() { val o = ByteArrayOutputStream(); Docx.create(listOf("أ < ب", "", "سطر\nآخر"), o); assertEquals(listOf("أ < ب", "", "سطر\nآخر"), Docx.open(o.toByteArray().inputStream()).paragraphs) }

    @Test fun pdfReversedAndForms() {
        assertEquals("المدرسة الكبيرة والمعلمة 123 النشيطة", Arabic.cleanExtracted("المدرسة الكبيرة والمعلمة 123 النشيطة".reversed().replace("321", "123")))
        assertEquals("السلام", Arabic.cleanExtracted("\uFE8D\uFEDF\uFEB4\uFEFC\uFEE1"))
        assertEquals(2, Arabic.mergeLines("هذا سطر طويل من فقرة أولى يمتد حتى نهاية السطر\nويكمل هنا.\n\n12\nفقرة ثانية").size)
    }

    /** القارئ يستبدل النص بنصه المشكول أثناء القراءة، فلا بد أن تبقى حدود الجمل نفسها. */
    @Test fun splitIgnoresMarks() {
        val raw = File("core/src/test/parity.tsv").readLines().map { it.split("\t")[0] }.let { it + it.chunked(5).map { x -> x.joinToString(" ") } }; val full = engine.diacritize(raw)
        val cut = { t: List<String> -> SpeechText.split(t).map { Triple(it.paragraph, Arabic.strip(t[it.paragraph].substring(it.start, it.end)), it.pauseMs) } }
        assertEquals(cut(raw), cut(full))
        val q = SpeechText.quickStart(raw.maxBy { it.length }); assertEquals(2, q.size); assertTrue(q[0].length < 75)
    }

    @Test fun authorSpelling() {
        assertEquals(PdfLines.tidy("هَاذَا ذَالِكَ عَلَى الرَّحْمَان."), SpeechText.prepare("هٰذَا ذٰلِكَ عَلَىٰ الرَّحْمَٰنِ", true)); assertEquals(PdfLines.tidy("مُعَلِّمٌ كِتَاب."), SpeechText.prepare("مُعَلِّمٌ كِتَـابٌ", true)); assertEquals(PdfLines.tidy("إِنَّ الَّذِي."), SpeechText.prepare("إِنَّ ٱلَّذِي", true))
    }
    @Test fun rebuildsMarkedLines() {
        // سطر «قَلَّ 12 كَمْ» بلا نصوص مساعدة: مرة تسبق الحركة حرفها (رسم من اليسار)، ومرة تتبعه (ترتيب القراءة)
        val w = 10f; val word = listOf("ق" to "َ", "ل" to "ّ|َ", " " to "", "1" to "", "2" to "", " " to "", "ك" to "َ", "م" to "ْ"); val slot = listOf(7, 6, 5, 3, 4, 2, 1, 0)          // موضع كل حرف من اليسار
        val cells = word.mapIndexed { i, (b, m) -> slot[i] to (listOf(Glyph(b, slot[i] * w, w, 100f, 12f)) to m.split("|").filter { it.isNotEmpty() }.map { Glyph(it, slot[i] * w + 3, 0f, 100f, 12f) }) }
        val visual = cells.sortedBy { it.first }.flatMap { (_, c) -> c.second.reversed() + c.first }; val logical = cells.flatMap { (_, c) -> c.first + c.second }
        assertEquals(PdfLines.tidy("قَلَّ 12 كَمْ"), PdfLines.lines(visual)); assertEquals(PdfLines.tidy("قَلَّ 12 كَمْ"), PdfLines.lines(logical)); assertTrue(PdfLines.ratio(visual) > .5f)
    }
    @Test fun speech() {
        val p = listOf("ذَهَبَ الْوَلَدُ إِلَى الْبَيْتِ. ثُمَّ نَامَ!", "", "كلمة ".repeat(120))
        val u = SpeechText.split(p); assertEquals("ذَهَبَ الْوَلَدُ إِلَى الْبَيْتِ.", p[0].substring(u[0].start, u[0].end)); assertTrue(u.filter { it.paragraph == 2 }.size >= 3); assertTrue(u.all { it.end - it.start < 400 })
        assertEquals(120, u.filter { it.paragraph == 2 }.sumOf { x -> p[2].substring(x.start, x.end).split(" ").count { it.isNotBlank() } })
        assertEquals("ذَهَبَ الْوَلَدُ إِلَى الْبَيْت.", SpeechText.prepare(p[0].substring(0, u[0].end), true)); assertTrue("إلَى" in SpeechText.prepare(p[0], false))
        assertEquals("كِتَابًا.", SpeechText.prepare("كِتَابًا", true)); assertEquals("أَلْف وَتِسْعُمِئَة وَخَمْسَة وَثَمَانُونَ", ArabicNumbers.words(1985)); assertEquals("ثَلَاثَة آلَاف وَوَاحِد", ArabicNumbers.words(3001))
        assertEquals("ثَلَاثَة فَاصِلَة خَمْسَة", ArabicNumbers.read("٣٫٥").trim()); assertEquals("أَلْفَانِ وَخَمْسُمِئَة", ArabicNumbers.read("2,500").trim())
        assertEquals(1, SpeechText.split(listOf("نسبة 3.5 من الناس")).size)
    }
}
