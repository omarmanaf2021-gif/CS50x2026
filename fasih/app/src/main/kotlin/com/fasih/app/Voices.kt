package com.fasih.app

import android.content.Context
import android.os.Process
import com.k2fsa.sherpa.onnx.*
import java.io.File

data class Voice(val id: String, val name: String, val desc: String, val female: Boolean, val sid: Int)   // sid = -1: محرك كريم

val VOICES = listOf(
    Voice("kareem", "كريم", "الأسرع: يبدأ فورا، ونطقه دقيق", false, -1),
    Voice("salma", "سلمى", "هادئة، للكتب", true, 4),
    Voice("noor", "نور", "مشرقة وواضحة", true, 3),
    Voice("layla", "ليلى", "دافئة، للقصص", true, 1),
    Voice("yusuf", "يوسف", "عميق، للوثائقيات", false, 7),
    Voice("omar", "عمر", "متزن، للأخبار", false, 8),
    Voice("saleem", "سليم", "شبابي وخفيف", false, 5),
)

class Pcm(val samples: FloatArray, val rate: Int)

/** محركا النطق يعملان على الجهاز؛ لا يبقى في الذاكرة إلا المحرك المستعمل. */
object Synth {
    private var tts: OfflineTts? = null
    private var kareem = false
    private val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    /** بديل للاختبار على سطح المكتب حيث لا توجد مكتبة النطق. */
    internal var fake: ((String) -> Pcm)? = null

    /** يولّد صوتا الآن؛ يتوقف التشكيل الخلفي أثناء ذلك. */
    @Volatile var active = false; private set
    /** زمن التوليد ÷ زمن الصوت للأصوات الستة على هذا الهاتف (0: لم يُقس). فوق 1 لا يلحق الهاتف بالقراءة. */
    @Volatile var load = 0f; private set
    val slow get() = load > .95f

    /** يحمّل المحرك مبكرا كي تبدأ أول قراءة دون انتظار. */
    fun warm(ctx: Context, v: Voice) { runCatching { engine(ctx, v.sid < 0) }.onFailure { android.util.Log.w("Fasih", "warm", it) } }

    @Synchronized private fun engine(ctx: Context, k: Boolean) = tts?.takeIf { kareem == k } ?: run {
        tts?.release(); tts = null
        // خيوط المحرك ترث أولوية الخيط الذي أنشأها، فنرفعها أثناء التحميل
        val old = runCatching { Process.getThreadPriority(0) }.getOrDefault(0); runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY) }
        try { load(ctx, k).also { tts = it; kareem = k } } finally { runCatching { Process.setThreadPriority(old) } } }

    @Synchronized
    fun speak(ctx: Context, text: String, v: Voice, speed: Float): Pcm {
        fake?.let { return it(text) }
        val k = v.sid < 0
        active = true
        val a = try { val t = engine(ctx, k); val t0 = System.nanoTime()
            if (k) t.generate(text, 0, speed) else {
                val steps = if (load > .7f) 4 else 6                                   // أقل من 4 يفسد النطق
                t.generateWithConfig(text, GenerationConfig(speed = speed, sid = v.sid, numSteps = steps, extra = mapOf("lang" to "ar"))).also { a ->
                    val sec = a.samples.size.toFloat() / a.sampleRate
                    if (sec > .8f) { val r = (System.nanoTime() - t0) / 1e9f / sec * (if (steps == 4) 1.35f else 1f); load = if (load == 0f) r else load * .7f + r * .3f } }
            } } finally { active = false }
        return Pcm(polish(a.samples, a.sampleRate), a.sampleRate)
    }

    @Synchronized fun release() { tts?.release(); tts = null }

    private fun load(ctx: Context, k: Boolean): OfflineTts {
        val model = if (k) OfflineTtsModelConfig(
            vits = OfflineTtsVitsModelConfig(model = "kareem/kareem.onnx", tokens = "kareem/tokens.txt", dataDir = espeak(ctx).path), numThreads = threads)
        else "multi".let { d -> OfflineTtsModelConfig(supertonic = OfflineTtsSupertonicModelConfig(
            durationPredictor = "$d/duration_predictor.int8.onnx", textEncoder = "$d/text_encoder.int8.onnx", vectorEstimator = "$d/vector_estimator.int8.onnx",
            vocoder = "$d/vocoder.int8.onnx", ttsJson = "$d/tts.json", unicodeIndexer = "$d/unicode_indexer.bin", voiceStyle = "$d/voice.bin"), numThreads = threads) }
        return OfflineTts(ctx.assets, OfflineTtsConfig(model = model))
    }

    /** بيانات الصوتيات تحتاج مجلدا حقيقيا فننسخها مرة واحدة. */
    private fun espeak(ctx: Context): File {
        val dir = File(ctx.filesDir, "espeak-ng-data"); val ok = File(dir, ".ok1")
        if (ok.exists()) return dir
        dir.deleteRecursively()
        fun copy(p: String, f: File) {
            val l = ctx.assets.list(p).orEmpty()
            if (l.isEmpty()) { f.parentFile?.mkdirs(); ctx.assets.open(p).use { i -> f.outputStream().use { i.copyTo(it) } } } else l.forEach { copy("$p/$it", File(f, it)) }
        }
        copy("kareem/espeak-ng-data", dir); ok.createNewFile(); return dir
    }

    /** قص الصمت من الطرفين، توحيد مستوى الصوت، وتلاشٍ قصير يمنع الطقطقة. */
    private fun polish(x: FloatArray, sr: Int): FloatArray {
        val peak = x.maxOfOrNull { kotlin.math.abs(it) } ?: 0f; if (peak < 1e-4f) return FloatArray(0)
        val th = peak * 0.012f; val pad = sr / 25
        val a = (x.indexOfFirst { kotlin.math.abs(it) > th } - pad).coerceAtLeast(0); val b = (x.indexOfLast { kotlin.math.abs(it) > th } + pad * 2).coerceAtMost(x.size)
        val o = x.copyOfRange(a, b); val g = 0.89f / peak; val f = minOf(sr / 200, o.size / 2)
        for (i in o.indices) o[i] *= g
        for (i in 0 until f) { val q = i.toFloat() / f; o[i] *= q; o[o.size - 1 - i] *= q }
        return o
    }
}
