package com.fasih.app

import android.content.Context
import com.k2fsa.sherpa.onnx.*
import java.io.File

data class Voice(val id: String, val name: String, val desc: String, val female: Boolean, val sid: Int)   // sid = -1: محرك كريم

val VOICES = listOf(
    Voice("kareem", "كريم", "رصين، نطق دقيق", false, -1),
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

    @Synchronized
    fun speak(ctx: Context, text: String, v: Voice, speed: Float): Pcm {
        val k = v.sid < 0
        val t = tts?.takeIf { kareem == k } ?: run { tts?.release(); tts = null; load(ctx, k).also { tts = it; kareem = k } }
        val a = if (k) t.generate(text, 0, speed)
        else t.generateWithConfig(text, GenerationConfig(speed = speed, sid = v.sid, numSteps = 6, extra = mapOf("lang" to "ar")))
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
