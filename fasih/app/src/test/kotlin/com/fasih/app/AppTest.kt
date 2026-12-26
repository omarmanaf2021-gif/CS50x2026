package com.fasih.app

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.fasih.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "ar-w400dp-h860dp-xxhdpi")
class AppTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>() as FasihApp
    private fun shot(n: String) { rule.waitForIdle(); val f = File("build/shots/$n.png").apply { parentFile!!.mkdirs() }
        val roots = android.view.inspector.WindowInspector.getGlobalWindowViews()
        val b = android.graphics.Bitmap.createBitmap(1200, 2580, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        roots.forEach { v -> val l = IntArray(2).also(v::getLocationOnScreen); c.save(); c.translate(l[0].toFloat(), l[1].toFloat()); v.draw(c); c.restore() }
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } }
    private fun await(f: () -> Boolean) { val t0 = System.currentTimeMillis(); while (!f()) { assertTrue("انتهت المهلة", System.currentTimeMillis() - t0 < 15000); Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper() } }
    private fun pdf() = app.library.parse("فوائد القراءة.pdf", javaClass.getResourceAsStream("/sample.pdf")!!)

    @Test fun importsArabicPdf() {
        val r = pdf(); println("PDF: " + r.paragraphs)
        assertTrue(r.paragraphs.any { "القراءة من أهم العادات التي يكتسبها الإنسان في حياته" in it }); assertTrue(r.paragraphs.any { "وتنمي خياله" in it && "الإنسان" in it }); assertTrue(r.paragraphs.any { "لمدة 20 دقيقة" in it }); assertEquals(3, r.paragraphs.size)
    }
    @Test fun rejectsBadFiles() {
        fun err(b: ByteArray) = assertThrows(UserError::class.java) { app.library.parse("x", b.inputStream()) }.message!!
        assertTrue("docx" in err(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0, 0))); assertTrue("عربي" in err("hello".toByteArray()))
        assertEquals("مرحبا", app.library.parse("a.txt", "مرحبا".toByteArray(charset("windows-1256")).inputStream()).paragraphs[0])
    }
    @Test fun fullFlowScreens() {
        val f = pdf(); val out = Tashkeel.get(app).diacritize(f.paragraphs); println("مشكول: $out")
        val d = app.library.add(f.title, f.kind, out, null); app.library.add("قواعد النحو الميسرة", "Word", out, null).let { app.library.save(it.copy(pos = 3, total = 8)) }
        val vm = MainModel(app)
        rule.setContent { FasihTheme(false) { Root(vm) } }
        await { vm.docs.size == 2 }; shot("1-home")
        vm.open(d, 0); await { vm.doc != null }; shot("2-tashkeel")
        rule.onNodeWithText(out[0]).performTouchInput { click(center) }; shot("3-word")
        rule.onNodeWithContentDescription("فتحة").performClick(); rule.onNodeWithText("حفظ التعديل").assertExists()
        rule.onNodeWithContentDescription("ضمة").performClick(); rule.waitForIdle()
    }
    @Test fun readerScreen() {
        val f = pdf(); val out = Tashkeel.get(app).diacritize(f.paragraphs); val d = app.library.add(f.title, f.kind, out, null); val vm = MainModel(app)
        rule.setContent { FasihTheme(true) { Root(vm) } }; vm.open(d, 1); await { rule.waitForIdle(); vm.doc != null && Reader.state.value.items.isNotEmpty() }
        Reader.seek(2); shot("4-reader"); rule.onNodeWithText("كريم").performClick(); shot("5-voices")
    }
    @Test fun editsAndPdfExport() {
        val vm = MainModel(app); val d = app.library.add("ت", "نص", listOf("كَتَبَ الْوَلَدُ. كَتَبَ"), null); vm.open(d, 0); await { vm.doc != null }
        vm.editWord(0, 0, 6, "كُتِبَ", true); assertEquals("كُتِبَ الْوَلَدُ. كُتِبَ", vm.texts[0])
    }
}
