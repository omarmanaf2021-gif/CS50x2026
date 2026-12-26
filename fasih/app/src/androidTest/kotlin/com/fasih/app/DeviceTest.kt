package com.fasih.app

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fasih.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/** على جهاز أو محاكٍ: النماذج الحقيقية بمكتبات أندرويد نفسها. الملفات الناتجة في files/test */
@RunWith(AndroidJUnit4::class) @FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val out = File(ctx.filesDir, "test").apply { mkdirs() }
    /** ‎-e quick 1 : نص قصير جدا لمحاكٍ بلا تسريع عتادي */
    private val quick = InstrumentationRegistry.getArguments().getString("quick") != null
    private val line = if (quick) "نَعَمْ." else "ذَهَبَ الطَّالِبُ إِلَى الْمَكْتَبَةِ لِيَقْرَأَ كِتَابًا جَدِيدًا."
    private fun log(s: String) = android.util.Log.i("FasihTest", s)

    @Test fun a_tashkeel() { val t0 = System.nanoTime(); val r = Tashkeel.get(ctx).diacritize("ذهب الطالب إلى المكتبة ليقرأ كتابا جديدا."); log("tashkeel ${(System.nanoTime() - t0) / 1000000}ms $r"); assertTrue(Arabic.markRatio(r) > .6f) }

    @Test fun b_voices() { for (v in if (quick) VOICES.take(2) else VOICES) { val t0 = System.nanoTime()
        val p = Synth.speak(ctx, SpeechText.prepare(line, v.sid < 0), v, 1f)
        val sec = p.samples.size.toFloat() / p.rate; log("voice ${v.id} audio=${sec}s gen=${(System.nanoTime() - t0) / 1000000}ms"); assertTrue("${v.id}: $sec", sec in (if (quick) .2f else 1.5f)..9f)
        File(out, "${v.id}.f32").writeBytes(java.nio.ByteBuffer.allocate(p.samples.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).also { b -> p.samples.forEach(b::putFloat) }.array()); File(out, "${v.id}.rate").writeText("${p.rate}") } }

    @Test fun c_exports() {
        val t = listOf("ذَهَبَ الطَّالِبُ إِلَى الْمَكْتَبَةِ.", "وَجَلَسَ يَقْرَأُ."); File(out, "o.pdf").outputStream().use { Export.pdf(ctx, "تجربة", List(40) { t[it % 2].repeat(6) }, it) }
        android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(File(out, "o.pdf"), android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { assertTrue(it.pageCount > 1) }
        val f = File(out, "o.m4a"); Export.audio(ctx, listOf(line, line), VOICES[0], 1f, f, { false }) {}
        MediaExtractor().apply { setDataSource(f.path) }.let { val m = it.getTrackFormat(0); log("m4a ${m.getLong(MediaFormat.KEY_DURATION) / 1000}ms"); assertTrue(m.getLong(MediaFormat.KEY_DURATION) > 1_000_000) }
    }

    @Test fun d_player() { val lib = (ctx.applicationContext as FasihApp).library; val t = listOf("$line $line"); val d = lib.add("t", "نص", t, null); Reader.open(d, t); Reader.voice(VOICES[0]); Reader.play()
        val t0 = System.currentTimeMillis(); while (Reader.state.value.playing && System.currentTimeMillis() - t0 < 1_800_000) Thread.sleep(200)
        val s = Reader.state.value; log("player $s"); assertNull(s.error); assertFalse(s.playing); assertEquals(1, s.index); lib.delete(d.id) }
}
