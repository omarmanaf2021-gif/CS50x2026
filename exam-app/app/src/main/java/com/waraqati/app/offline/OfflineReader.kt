package com.waraqati.app.offline

import android.app.ActivityManager
import android.content.Context
import com.waraqati.app.core.ExamParser
import com.waraqati.app.core.Prompts
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.min

/** Reads pages with the on-device model. Nothing leaves the phone. */
class OfflineReader(private val context: Context, private val model: File, private val vision: File, private val pixels: Double = ModelSpec.STRONG.pixels, private val load: (File) -> org.opencv.core.Mat = PagePrep::load) : AutoCloseable {
    private val prep by lazy { PagePrep(context) }
    private var handle = 0L

    /** [report] receives the step, the progress of this page (0..1) and the text read so far. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun read(photo: File, report: (String, Float, String) -> Unit): List<ExamParser.Part> = coroutineScope {
        val job = coroutineContext.job
        val watcher = launch(Dispatchers.Default) { try { awaitCancellation() } finally { val h = handle; if (h != 0L) LlmNative.cancel(h) } }
        val parts = withContext(thread) {
            report("تقويم الصفحة وتنقيتها", .02f, "")
            val page = prep.prepare(load(photo))
            job.ensureActive()
            if (handle == 0L) {
                report("تجهيز النموذج", .05f, "")
                if (!started) { LlmNative.init(context.applicationInfo.nativeLibraryDir.orEmpty()); started = true }
                handle = LlmNative.load(model.path, vision.path, threads(), 6144, 2800, roomy())
            }
            LlmNative.resetCancel(handle)
            val n = page.texts.size; val all = StringBuilder(); val doubts = HashSet<String>()
            for ((i, lines) in page.texts.withIndex()) {
                job.ensureActive()
                val base = .08f + .92f * i / n; val part = if (n == 1) "" else " (${i + 1} من $n)"
                report("تحليل صورة الصفحة$part، وهي أطول خطوة", base, all.toString())
                val show = { t: String -> report("قراءة الخط$part", base + .92f / n * min(.95f, .5f + t.length / 2000f), all.toString() + t) }
                var text = generate(page.strip(lines, pixels), show)
                job.ensureActive()
                // A model that got stuck usually reads the same page at another size.
                if (stuck) { val again = generate(page.strip(lines, pixels * .6), show); if (!stuck || again.text.length > text.text.length) text = again }
                job.ensureActive()
                all.append(text.text.trim()).append('\n'); doubts += text.doubts
            }
            page.interleave(ExamParser.Part.Text(all.toString(), doubts))
        }
        watcher.cancel()
        parts
    }

    private var stuck = false

    /** Enough free memory for the faster weight layout without pushing other apps out. */
    private fun roomy(): Boolean {
        val m = ActivityManager.MemoryInfo(); (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(m)
        return m.availMem > (model.length() + vision.length()) * 1.7
    }

    private fun generate(s: PagePrep.Strip, live: (String) -> Unit): ExamParser.Part.Text {
        val bytes = java.io.ByteArrayOutputStream(); val sure = Certainty(); var guard = 0; stuck = false
        LlmNative.generate(handle, prompt().toByteArray(), s.rgb, s.width, s.height, 2000, object : LlmNative.Sink {
            override fun onPiece(utf8: ByteArray, probability: Float): Boolean {
                bytes.write(utf8); sure.add(utf8, probability)
                if (++guard % 4 == 0 || utf8.contains('\n'.code.toByte())) {
                    val t = bytes.toString("UTF-8"); live(t.trimEnd('\uFFFD'))
                    if (utf8.contains('\n'.code.toByte()) && Loops.looping(t)) { stuck = true; return false }
                }
                return true
            }
        })
        return ExamParser.Part.Text(Loops.trim(bytes.toString("UTF-8")), sure.doubts())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun close() {
        thread.executor.execute { if (handle != 0L) { LlmNative.free(handle); handle = 0 } }
    }

    companion object {
        private var started = false

        /** Shared by all readers, so a model is always released before the next one is loaded. */
        @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
        private val thread = newSingleThreadContext("reader")

        fun prompt() = "<|im_start|>user\n<__media__>${Prompts.TRANSCRIBE}<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n"

        /** Performance cores only: slow cores make the fast ones wait. */
        private fun threads(): Int {
            val n = Runtime.getRuntime().availableProcessors()
            val freq = (0 until n).map { i -> runCatching { File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrDefault(0L) }
            val slow = freq.min()
            return (if (slow > 0 && freq.max() > slow) freq.count { it > slow } else n / 2).coerceIn(2, 6)
        }
    }
}

/** Finds the words the model was unsure of: a word is as certain as its least certain token. */
class Certainty(private val limit: Float = .6f) {
    private val word = java.io.ByteArrayOutputStream(); private var low = 1f; private val out = LinkedHashSet<String>()

    fun add(utf8: ByteArray, probability: Float) {
        for (b in utf8) if (b in SPACES) flush() else { word.write(b.toInt()); low = min(low, probability) }
    }
    private fun flush() {
        if (low < limit) word.toString("UTF-8").split(EDGE).filterTo(out) { it.isNotEmpty() }
        word.reset(); low = 1f
    }
    fun doubts(): Set<String> { flush(); return out }

    private companion object { val SPACES = " \n\t\r".toByteArray().toSet(); val EDGE = Regex("""[^\p{L}\p{N}\p{M}]+""") }
}

/** Small models sometimes repeat themselves forever; this notices and removes the repetition. */
object Loops {
    private fun key(l: String) = l.filter { it.isLetter() }

    private fun period(lines: List<String>): Int {
        val k = lines.map(::key)
        for (p in 1..4) if (k.size >= p * 3 && k.takeLast(p).all { it.isNotEmpty() } && (0 until 2 * p).all { k[k.size - 1 - it] == k[k.size - 1 - it - p] }) return p
        return 0
    }

    fun looping(t: String) = period(t.lines().filter { it.isNotBlank() }) > 0
    fun trim(t: String): String {
        var lines = t.lines().filter { it.isNotBlank() }
        var p = period(lines)
        while (p > 0) { lines = lines.dropLast(p); p = period(lines) }
        for (q in 1..4) if (lines.size >= 2 * q && lines.takeLast(q).map(::key) == lines.dropLast(q).takeLast(q).map(::key) && lines.takeLast(q).all { key(it).length > 3 } && looping(t)) return lines.dropLast(q).joinToString("\n")
        return lines.joinToString("\n")
    }
}
