package com.waraqati.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.waraqati.app.core.*
import com.waraqati.app.export.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** Typesets sample exams with the real Android text engine and saves them for inspection in build/out. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class RenderTest {
    private val out = File("build/out").apply { mkdirs() }

    private fun triangle(): ByteArray {
        val b = Bitmap.createBitmap(420, 300, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.WHITE)
        val p = Paint().apply { strokeWidth = 5f; color = Color.BLACK }
        c.drawLine(40f, 260f, 380f, 260f, p); c.drawLine(40f, 260f, 200f, 30f, p); c.drawLine(200f, 30f, 380f, 260f, p)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun save(name: String, exam: Exam, style: Style): PageRenderer {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val r = PageRenderer(exam, style, ResourcesCompat.getFont(ctx, R.font.amiri_regular)!!, ResourcesCompat.getFont(ctx, R.font.amiri_bold)!!)
        repeat(r.pageCount) { i -> File(out, "$name-$i.png").outputStream().use { r.bitmap(i, 1190).compress(Bitmap.CompressFormat.PNG, 100, it) } }
        File(out, "$name.docx").outputStream().use { DocxWriter(exam, style) { s -> Shapes.png(s, 1100, ResourcesCompat.getFont(ctx, R.font.amiri_bold)!!) }.write(it) }
        return r
    }

    @Test fun science() {
        val parts = listOf(ExamParser.Part.Text(Samples.science), ExamParser.Part.Figure(triangle()), ExamParser.Part.Text(Samples.scienceEnd))
        val r = save("science", ExamParser.parse(parts), Style(school = "الجمهورية اليمنية\nوزارة التربية والتعليم\nمدرسة النور الأساسية"))
        assertEquals(2, r.pageCount)
    }
    @Test fun math() { save("math", ExamParser.parse(Samples.math), Style(easternDigits = true)) }
    @Test fun integers() { save("integers", ExamParser.parse(Samples.integers), Style()) }
    /** The smallest type fits on one page what takes two at the usual size, and stays real text. */
    @Test fun smallestType() {
        val parts = listOf(ExamParser.Part.Text(Samples.science), ExamParser.Part.Figure(triangle()), ExamParser.Part.Text(Samples.scienceEnd)); val exam = ExamParser.parse(parts)
        assertEquals(1, save("small", exam, Style(fontSize = Style.SIZES.first, school = "وزارة التربية والتعليم\nمدرسة النور الأساسية")).pageCount)
        save("small-integers", ExamParser.parse(Samples.integers), Style(fontSize = 5))
        val xml = java.util.zip.ZipFile(File(out, "small.docx")).use { z -> z.getInputStream(z.getEntry("word/document.xml")).reader().readText() }
        assertTrue("<w:szCs w:val=\"10\"/>" in xml)
    }
    /** Every look and every shape, for a person to look at; no look may lose text or need more than one extra page. */
    @Test fun looks() {
        val parts = listOf(ExamParser.Part.Text(Samples.science), ExamParser.Part.Text(Samples.scienceEnd)); val e = ExamParser.parse(parts); val at = e.blocks.indexOfFirst { it.kind == Kind.TABLE }
        val exam = Exam(e.blocks.take(at + 1) + Block(Kind.FIGURE, "RIGHT_TRIANGLE\nأ,ب,ج\n3 سم,4 سم,5 سم", "70") + e.blocks.drop(at + 1))
        val n = Look.entries.map { look -> save("look-${look.name.lowercase()}", exam, Style(look = look, color = Style.COLORS[look.ordinal], school = "وزارة التربية والتعليم\nمدرسة النور الأساسية")).pageCount }
        assertTrue("$n", n.max() - n.min() <= 1)
    }
    @Test fun shapes() {
        val font = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext<android.app.Application>(), R.font.amiri_bold)!!
        val b = Bitmap.createBitmap(1500, 1500, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.WHITE)
        ShapeSpec.Type.entries.forEachIndexed { i, t -> val names = listOf("أ", "ب", "ج", "د", "هـ", "و").take(t.corners); val sides = when (t) { ShapeSpec.Type.ANGLE -> listOf("120°"); ShapeSpec.Type.NUMBER_LINE -> listOf("-5", "5", "-2 3"); ShapeSpec.Type.AXES -> listOf("-4", "4"); else -> List(t.measures.size) { "${it + 3} سم" } }
            val s = ShapeSpec(t, if (t == ShapeSpec.Type.AXES) emptyList() else names, sides); val a = Shapes.aspect(s); val w = minOf(290f, 290 * a); val x = i % 5 * 300f + 5; val y = i / 5 * 360f + 20
            Shapes.draw(c, s, android.graphics.RectF(x, y, x + w, y + w / a), if (t == ShapeSpec.Type.NUMBER_LINE) 12f else 20f, font, eastern = i % 2 == 0) }
        File(out, "shapes.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun english() { save("english", ExamParser.parse(Samples.english), Style()) }
}

object Samples {
    val integers = """
        اختبار شهر أكتوبر لمادة الرياضيات (سابع)
        الاسم: ........
        السؤال الأول: اختر الإجابة الصحيحة:
        1- |-٥| + |٤| =
        أ- ٩ ب- -٩ ج- -١ د- ١
        2- ٣ × ٤ = ٤ × ٣ الخاصية المستخدمة هي
        أ- التجميع ب- التبديل ج- التوزيع د- العنصر المحايد
        السؤال الثاني: أكمل الفراغ
        1- معكوس العدد -٧ هو ........
        السؤال الثالث: ضع إشارة > أو < أو = :
        -٢٠ ◯ -١٠٠
        |-٣| ◯ -|٣|
        ٩ - -٢ ◯ ٩ + -٢
        السؤال الرابع: أجد ناتج كل من:
        -٢ + ٥ = ........
        -١ × -٩ = ........
        -١٢ ÷ ٤ = ........
        السؤال الخامس: رتب الأعداد الآتية تنازليًا: -١ ، -٨ ، ٩ ، ٠ ، ٢٠
    """.trimIndent()

    val science = """
        بسم الله الرحمن الرحيم
        اختبار مادة العلوم    الصف: الثامن
        الزمن: ساعة ونصف    الدرجة: 30
        الاسم: ........................
        السؤال الأول: ضع علامة (✓) أو (✗) أمام العبارات التالية: (10 درجات)
        1- تتكون الذرة من نواة وإلكترونات تدور حولها. (    )
        2- الماء مركب كيميائي رمزه H2O. (    )
        3- تقاس القوة بوحدة الجول. (    )
        السؤال الثاني: اختر الإجابة الصحيحة: (10 درجات)
        1- وحدة قياس شدة التيار الكهربائي هي:
        أ- الفولت    ب- الأمبير    ج- الأوم    د- الواط
        2- عند انتقال الضوء من الهواء إلى الماء فإنه:
        أ- ينكسر مقتربًا من العمود المقام    ب- ينكسر مبتعدًا عن العمود    ج- ينعكس كليًا    د- لا يتأثر
        السؤال الثالث: قارن بين العناصر في الجدول التالي: (4 درجات)
        | وجه المقارنة | الفلزات | اللافلزات |
        |---|---|---|
        | التوصيل الكهربائي |  |  |
        | اللمعان |  |  |
        السؤال الرابع: اكتب البيانات على الرسم التالي: (3 درجات)
    """.trimIndent()
    val scienceEnd = """
        السؤال الخامس: علل لما يأتي: (3 درجات)
        1- يطفو الخشب على سطح الماء.
        ....................................
        ....................................
        2- تصدأ المسامير الحديدية عند تعرضها للهواء الرطب لفترة طويلة خصوصًا في المناطق الساحلية القريبة من البحر.
        ....................................
        مع تمنياتي لكم بالنجاح      معلم المادة: أحمد سالم
    """.trimIndent()
    val math = """
        اختبار الرياضيات للصف التاسع
        س1: أوجد ناتج ما يلي: (6 درجات)
        أ) 3x + 5 = 20
        ب) 125 - 48 = ........
        ج) 2/3 + 1/4 = ........
        س2: أكمل الفراغات التالية: (8 درجات)
        1) مساحة المستطيل = الطول × ........
        2) مجموع زوايا المثلث يساوي ........ درجة
        س3: حل المعادلة: x² - 5x + 6 = 0 (6 درجات)
        س4: مستطيل طوله 12 سم وعرضه 7 سم، احسب محيطه ومساحته. (10 درجات)
        انتهت الأسئلة
    """.trimIndent()
    val english = """
        English Exam - Grade 7
        Time: 1 hour      Marks: 20
        Name: ...............
        Q1: Choose the correct answer: (8 marks)
        1- She ....... to school every day.
        a) go    b) goes    c) going    d) gone
        Q2: Put (T) or (F): (6 marks)
        1- The sun rises in the west. (    )
        Q3: Write a short paragraph about your family. (6 marks)
        ..............................
        ..............................
        Good luck
    """.trimIndent()
}
