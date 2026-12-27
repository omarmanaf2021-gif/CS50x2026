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
    @Test fun opensPdfAtOnceThenCompletes() {
        val data = javaClass.getResourceAsStream("/long.pdf")!!.readBytes(); val full = app.library.parse("long.pdf", data.inputStream()).paragraphs
        val t0 = System.nanoTime(); val vm = MainModel(app); val d = app.library.import("long.pdf", data); vm.open(d, 1); await { vm.doc != null }
        println("PDF: فُتح خلال ${(System.nanoTime() - t0) / 1000000}ms وفيه ${vm.texts.size} من ${full.size} فقرة"); assertTrue(vm.texts.size < full.size); assertNotNull(vm.pending)
        Reader.seek(3); val at = Reader.state.value.let { s -> s.items[3].let { Arabic.strip(s.texts[it.paragraph].substring(it.start, it.end)) } }
        vm.editWord(0, 0, 1, "#", false)
        await { vm.pending == null && Book.state.value.complete }
        assertEquals(full.map(Arabic::strip), vm.texts.map(Arabic::strip)); assertTrue(Arabic.markRatio(vm.texts.joinToString(" ")) > .6f)
        val s = Reader.state.value; assertEquals(3, s.index); assertEquals(at, s.items[3].let { Arabic.strip(s.texts[it.paragraph].substring(it.start, it.end)) }); assertEquals(SpeechText.split(vm.texts), s.items); assertEquals(vm.texts, s.texts)
        await { runCatching { app.library.load(d.id).let { it.next == -1 && it.texts == vm.texts && it.done.cardinality() == full.size } }.getOrDefault(false) }; await { !app.library.pdf(d.id).exists() }
    }
    @Test fun readsWhileStillPreparing() {
        val data = javaClass.getResourceAsStream("/long.pdf")!!.readBytes(); val full = app.library.parse("long.pdf", data.inputStream()).paragraphs
        val said = java.util.Collections.synchronizedList(ArrayList<String>()); var early = false
        Synth.fake = { if (said.isEmpty()) early = !Book.state.value.complete; said.add(it); Pcm(FloatArray(200), 22050) }
        try {
            kotlinx.coroutines.runBlocking { val d = app.library.import("long.pdf", data); val t0 = System.nanoTime(); Book.open(d.id); Reader.play(); while (said.isEmpty()) Thread.sleep(1); println("أول جملة بعد ${(System.nanoTime() - t0) / 1000000}ms: ${said[0]}") }
            await { !Reader.state.value.playing }; assertNull(Reader.state.value.error); assertTrue(early); assertTrue(Arabic.markRatio(said[0]) > .5f)
            val letters = { x: String -> x.filter(Arabic::isLetter) }; val cut = SpeechText.split(full)
            // الأعداد تُقرأ كلمات، فنقارن الجمل التي لا أعداد فيها
            val want = cut.map { full[it.paragraph].substring(it.start, it.end) }.filter { x -> x.none(Char::isDigit) && "%" !in x && "ـ" !in x }.map(letters); val got = said.map(letters); val all = got.joinToString("")
            var at = 0; want.forEach { w -> val k = all.indexOf(w, at); assertTrue("لم تُقرأ بترتيبها: $w", k >= 0); at = k + w.length }
            assertEquals(cut.size - 1, Reader.state.value.index)
        } finally { Synth.fake = null; Reader.pause() }
    }
    @Test fun resumesAfterClosing() {
        val data = javaClass.getResourceAsStream("/long.pdf")!!.readBytes(); val full = app.library.parse("long.pdf", data.inputStream()).paragraphs; val d = app.library.import("long.pdf", data)
        val other = app.library.add("آخر", "نص", listOf("نَصٌّ."), null)
        kotlinx.coroutines.runBlocking { Book.open(d.id); Thread.sleep(15); Book.open(other.id); val half = app.library.load(d.id); println("أُغلق عند ${half.done.cardinality()}/${full.size}"); assertTrue(half.done.cardinality() < full.size); Book.open(d.id); Book.finish {} }
        assertEquals(full.map(Arabic::strip), Book.state.value.texts.map(Arabic::strip))
    }
    @Test fun editsAndPdfExport() {
        val vm = MainModel(app); val d = app.library.add("ت", "نص", listOf("كَتَبَ الْوَلَدُ. كَتَبَ"), null); vm.open(d, 0); await { vm.doc != null }
        vm.editWord(0, 0, 6, "كُتِبَ", true); assertEquals("كُتِبَ الْوَلَدُ. كُتِبَ", vm.texts[0])
    }
}
