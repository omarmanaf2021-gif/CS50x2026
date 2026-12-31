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
        val d = app.library.add(f.title, f.kind, out, null); app.library.add("قواعد النحو الميسرة", "Word", out, null).let { app.library.save(it.copy(pos = 3, total = 8, voice = "layla", ready = 64)) }
        val vm = MainModel(app)
        rule.setContent { FasihTheme(false) { Root(vm) } }
        await { vm.docs.size == 2 }; frames(2500); shot("1-home")
        vm.open(d, 0); await { vm.doc != null }; shot("2-tashkeel")
        rule.onNodeWithText(out[0]).performTouchInput { click(center) }; shot("3-word")
        rule.onNodeWithContentDescription("فتحة").performClick(); rule.onNodeWithText("حفظ التعديل").assertExists()
        rule.onNodeWithContentDescription("ضمة").performClick(); rule.waitForIdle()
    }
    @Test fun readerScreen() {
        val f = pdf(); val out = Tashkeel.get(app).diacritize(f.paragraphs); val d = app.library.add(f.title, f.kind, out, null); val vm = MainModel(app)
        rule.setContent { FasihTheme(true) { Root(vm) } }; vm.open(d, 1); await { rule.waitForIdle(); vm.doc != null && Reader.state.value.items.isNotEmpty() }
        assertEquals(Step.PICK, vm.stage); frames(900); shot("4-pick"); val hold = java.util.concurrent.atomic.AtomicInteger(2)
        Synth.fake = { while (hold.get() <= 0) Thread.sleep(5); hold.decrementAndGet(); Pcm(FloatArray(4000) { i -> kotlin.math.sin(i * .1f) * .5f }, 22050) }
        try {
            rule.onNodeWithText("جهّز الملف بصوت كريم").performClick(); await { Maker.state.value.ready >= 2 }; assertEquals(Step.MAKE, vm.stage); frames(1500); shot("5-make")
            val n = Reader.state.value.items.size; assertTrue(n > 2); assertFalse(Maker.state.value.done); vm.stage = Step.READ; Reader.seek(1); frames(900); shot("6-part")
            vm.back(); frames(1200); shot("7-home"); vm.stage = Step.MAKE; vm.open(d, 1); await { vm.doc != null }; vm.stage = Step.MAKE; frames(900)
            hold.set(1000); await { Maker.state.value.done }; frames(900); shot("8-done"); frames(2500); assertEquals(Step.READ, vm.stage); shot("9-read")
            await { app.library.meta(d.id).ready == 100 }; assertEquals("kareem", app.library.meta(d.id).voice)
        } finally { hold.set(1000); Synth.fake = null; Maker.stop() }
    }
    private fun frames(ms: Int) { rule.mainClock.autoAdvance = false; repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; rule.mainClock.autoAdvance = true }
    private fun norm(s: String) = PdfLines.tidy(s).replace(Regex("\\s+"), " ").trim()
    @Test fun markedPdfKeepsEveryMark() { val want = norm(javaClass.getResource("/marked.txt")!!.readText())
        for (n in listOf("marked-web", "marked-office")) assertEquals(n, want, norm(app.library.parse("$n.pdf", javaClass.getResourceAsStream("/$n.pdf")!!).paragraphs.joinToString(" "))) }
    @Test fun readsMarkedFileAsIs() {
        val said = java.util.Collections.synchronizedList(ArrayList<String>()); Synth.fake = { said.add(it); Pcm(FloatArray(300) { .1f }, 22050) }
        try { val vm = MainModel(app); rule.setContent { FasihTheme(false) { Root(vm) } }; frames(2500); rule.onNodeWithText("قراءة بلا تشكيل").assertExists(); shot("10-home-raw")
            // تشكيل مقصود يخالف المعتاد، وكلمة تُركت بلا حركات: لا يُزاد ولا يُنقص
            val own = "ضُرِبَ زَيْدًا عَمْرٌو، وَهٰذَا مثال مَتْروك.\nقَالَتْ: ذٰلِكَ الرَّجُلُ."
            vm.paste(own, 1, true); await { vm.doc != null && vm.busy == null }; assertTrue(vm.doc!!.raw); assertNull(vm.pending); assertEquals(own.split("\n"), vm.texts); assertNull(vm.message)
            vm.prepare(VOICES[0]); await { Maker.state.value.done }; assertEquals("ضُرِبَ زَيْدًا عَمْرٌو، وَهَاذَا مثال مَتْروك.", said[0]); assertTrue(said.any { PdfLines.tidy("ذَالِكَ الرَّجُل") in it })
            vm.tab = 0; frames(900); shot("11-raw-text"); assertEquals(own.split("\n"), app.library.load(vm.doc!!.id).texts); assertTrue(app.library.meta(vm.doc!!.id).raw)
            // PDF طويل: تُستخرج بقية صفحاته دون أن يمر عليها النموذج
            val data = javaClass.getResourceAsStream("/long.pdf")!!.readBytes(); val full = app.library.parse("long.pdf", data.inputStream()).paragraphs; val d = app.library.import("long.pdf", data, true)
            kotlinx.coroutines.runBlocking { Book.open(d.id); Book.finish {} }; assertEquals(full, Book.state.value.texts)
        } finally { Synth.fake = null; Maker.stop() }
    }
    @Test fun audioCodecIsFaithful() {
        val r = java.util.Random(1); val x = FloatArray(22050) { i -> (.4 * Math.sin(i * .05) + .2 * Math.sin(i * .31) + .02 * r.nextGaussian()).toFloat() }; val y = Adpcm.decode(Adpcm.encode(x), x.size)
        var s = 0.0; var e = 0.0; for (i in x.indices) { s += x[i] * x[i]; e += (x[i] - y[i]) * (x[i] - y[i]) }; val db = 10 * Math.log10(s / e); println("ADPCM: $db dB"); assertTrue(db > 25)
        fun tone(hz: Double) = Adpcm.half(FloatArray(44100) { i -> Math.sin(2 * Math.PI * hz * i / 44100).toFloat() }).let { h -> Math.sqrt(h.drop(100).dropLast(100).map { it * it.toDouble() }.average()) }
        assertEquals(.707, tone(1000.0), .02); assertTrue(tone(15000.0) < .01)
        for (v in VOICES) assertTrue(app.assets.open("previews/${v.id}.bin").use { it.readBytes() }.size > 20000)
    }
    @Test fun storeSurvivesSuddenStop() {
        val dir = File(app.cacheDir, "st"); val a = AudioStore(dir, "v"); a.put(0, FloatArray(101) { .1f }); a.put(1, FloatArray(50), true, false); a.put(1, FloatArray(60), false, true); a.put(2, FloatArray(10), true, false)
        File(dir, "v.idx").appendBytes(ByteArray(9)); val b = AudioStore(dir, "v")                                       // انقطع أثناء كتابة سجل
        assertTrue(b.has(0) && b.has(1)); assertFalse(b.has(2)); assertEquals(101, b.read(0, 0)!!.size); assertEquals(60, b.read(1, 1)!!.size); assertNull(b.read(1, 2)); assertNull(b.read(2, 0))
        b.put(2, FloatArray(12)); b.drop(0); val c = AudioStore(dir, "v"); assertEquals(12, c.read(2, 0)?.size); assertFalse(c.has(0)); assertEquals(1, c.missing(1).let { if (it == 3) 1 else it })
    }
    @Test fun preparedAudioNeedsNoEngineAndEditsAreRespoken() {
        val said = java.util.Collections.synchronizedList(ArrayList<String>()); Synth.fake = { said.add(it); Pcm(FloatArray(300) { .1f }, 44100) }
        try { val d = app.library.add("ك", "نص", listOf("كَتَبَ الْوَلَدُ الدَّرْسَ.", "ذَهَبَ الرَّجُلُ.", "عَادَ الْمُسَافِرُ."), null); val vm = MainModel(app); vm.open(d, 1); await { vm.doc != null }
            vm.prepare(VOICES[1]); await { Maker.state.value.done }; assertEquals(3, said.size)
            Reader.play(); await { !Reader.state.value.playing }; assertNull(Reader.state.value.error); assertEquals(2, Reader.state.value.index); assertEquals("لا توليد عند السماع", 3, said.size)
            vm.editWord(1, 0, 6, "ذُهِبَ", false); await { said.size == 4 && Maker.state.value.done }; assertTrue(said[3].startsWith("ذ"))
            vm.prepare(VOICES[0]); await { said.size == 7 && Maker.state.value.done }; vm.prepare(VOICES[1]); assertEquals(Step.READ, vm.stage); assertEquals(7, said.size)
            // ختم الكتاب ثم أُعيد فتح التطبيق: تبدأ القراءة من أوله، ولمس الجملة الأخيرة يقرؤها هي
            app.library.edit(d.id) { it.copy(pos = 2) }; Reader.close(); kotlinx.coroutines.runBlocking { Book.close(d.id); Book.open(d.id) }; assertEquals(2, Reader.state.value.index); Reader.play(); assertEquals(0, Reader.state.value.index); await { !Reader.state.value.playing }
            Reader.seek(2); Reader.play(); assertEquals(2, Reader.state.value.index); Reader.pause()
            vm.delete(d); await { !app.library.audio(d.id).exists() }
        } finally { Synth.fake = null }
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
            kotlinx.coroutines.runBlocking { val d = app.library.import("long.pdf", data); val t0 = System.nanoTime(); Book.open(d.id); Maker.start(); Reader.play(); while (said.isEmpty()) Thread.sleep(1); println("أول جملة بعد ${(System.nanoTime() - t0) / 1000000}ms: ${said[0]}") }
            await { !Reader.state.value.playing }; assertNull(Reader.state.value.error); assertTrue(early); assertTrue(Arabic.markRatio(said[0]) > .5f)
            val letters = { x: String -> x.filter(Arabic::isLetter) }; val cut = SpeechText.split(full)
            // الأعداد تُقرأ كلمات، فنقارن الجمل التي لا أعداد فيها
            val want = cut.map { full[it.paragraph].substring(it.start, it.end) }.filter { x -> x.none(Char::isDigit) && "%" !in x && "ـ" !in x }.map(letters); val got = said.map(letters); val all = got.joinToString("")
            var at = 0; want.forEach { w -> val k = all.indexOf(w, at); assertTrue("لم تُقرأ بترتيبها: $w", k >= 0); at = k + w.length }
            assertEquals(cut.size - 1, Reader.state.value.index)
        } finally { Synth.fake = null; Reader.pause(); Maker.stop() }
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
