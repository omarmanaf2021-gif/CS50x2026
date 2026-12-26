package com.fasih.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.media.*
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.*
import androidx.core.content.res.ResourcesCompat
import com.fasih.core.*
import java.io.File
import java.io.OutputStream

object Export {
    fun docx(lib: Library, id: String, texts: List<String>, out: OutputStream) {
        val src = lib.source(id)
        if (src.exists()) Docx.open(src.inputStream()).write(texts, out) else Docx.create(texts, out)
    }

    /** PDF بخط أميري وصفحات A4 مرقّمة. */
    fun pdf(ctx: Context, title: String, texts: List<String>, out: OutputStream) {
        val W = 595; val H = 842; val M = 56; val doc = PdfDocument()
        val face = ResourcesCompat.getFont(ctx, R.font.amiri)
        val body = TextPaint(Paint_).apply { typeface = face; textSize = 16f; color = Color.BLACK }
        val head = TextPaint(body).apply { textSize = 23f; color = Color.rgb(15, 61, 62) }; val foot = TextPaint(body).apply { textSize = 10f; color = Color.GRAY }
        var n = 0; var page: PdfDocument.Page? = null; var y = 0f
        fun close() { page?.let { val s = n.toString(); it.canvas.drawText(s, (W - foot.measureText(s)) / 2, H - 28f, foot); doc.finishPage(it) }; page = null }
        fun open() { close(); page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++n).create()); y = M.toFloat() }
        fun draw(t: String, p: TextPaint, al: Layout.Alignment) {
            val l = StaticLayout.Builder.obtain(t, 0, t.length, p, W - 2 * M).setAlignment(al).setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.12f).build()
            var i = 0
            while (i < l.lineCount) {
                var j = i; while (j < l.lineCount && y + l.getLineBottom(j) - l.getLineTop(i) <= H - M) j++
                if (j == i) { open(); continue }
                val c = page!!.canvas; c.save(); c.translate(M.toFloat(), y - l.getLineTop(i)); c.clipRect(0, l.getLineTop(i), W - 2 * M, l.getLineBottom(j - 1)); l.draw(c); c.restore()
                y += l.getLineBottom(j - 1) - l.getLineTop(i); i = j; if (i < l.lineCount) open()
            }
            y += 9f
        }
        open(); draw(title, head, Layout.Alignment.ALIGN_CENTER); y += 10
        for (t in texts) if (t.isNotBlank()) draw(t.trim(), body, Layout.Alignment.ALIGN_NORMAL)
        close(); doc.writeTo(out); doc.close()
    }
    private const val Paint_ = android.graphics.Paint.ANTI_ALIAS_FLAG

    /** كتاب صوتي m4a (AAC): يولد الجمل تباعا فلا يُحمَّل الملف كله في الذاكرة. */
    fun audio(ctx: Context, texts: List<String>, v: Voice, speed: Float, f: File, cancelled: () -> Boolean, progress: (Float) -> Unit) {
        val us = SpeechText.split(texts); var enc: Aac? = null
        try {
            us.forEachIndexed { i, u ->
                if (cancelled()) throw java.util.concurrent.CancellationException()
                val p = Synth.speak(ctx, SpeechText.prepare(texts[u.paragraph].substring(u.start, u.end), v.sid < 0), v, speed)
                val e = enc ?: Aac(f, p.rate).also { enc = it }
                e.write(p.samples); e.write(FloatArray(p.rate * u.pauseMs / 1000)); progress((i + 1f) / us.size)
            }
            enc?.finish() ?: throw UserError("لا يوجد نص للقراءة")
        } catch (e: Throwable) { runCatching { enc?.abort() }; f.delete(); throw e }
    }

    private class Aac(f: File, val rate: Int) {
        private val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply { setInteger(MediaFormat.KEY_BIT_RATE, 80000); setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384) }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start() }
        private val mux = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); private var track = -1; private var n = 0L; private val info = MediaCodec.BufferInfo()
        fun write(x: FloatArray) {
            var p = 0
            while (p < x.size) {
                val i = c.dequeueInputBuffer(10000)
                if (i >= 0) { val b = c.getInputBuffer(i)!!; val k = minOf(b.remaining() / 2, x.size - p); val o = b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                    for (q in 0 until k) o.put((x[p + q].coerceIn(-1f, 1f) * 32767).toInt().toShort()); c.queueInputBuffer(i, 0, k * 2, n * 1_000_000 / rate, 0); p += k; n += k }
                drain(false)
            }
        }
        private fun drain(end: Boolean) {
            while (true) {
                val o = c.dequeueOutputBuffer(info, if (end) 10000 else 0)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return else continue }
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(c.outputFormat); mux.start(); continue }
                if (o < 0) continue
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) mux.writeSampleData(track, c.getOutputBuffer(o)!!, info)
                c.releaseOutputBuffer(o, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
        fun finish() { var i: Int; do { i = c.dequeueInputBuffer(10000); drain(false) } while (i < 0); c.queueInputBuffer(i, 0, 0, n * 1_000_000 / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM); drain(true); c.stop(); c.release(); mux.stop(); mux.release() }
        fun abort() { c.release(); mux.release() }
    }

    /** يحفظ في مجلد التنزيلات (أندرويد 10 فأحدث)، وإلا يعيد false فتُعرض المشاركة وحدها. */
    fun toDownloads(ctx: Context, f: File, mime: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val r = ctx.contentResolver
        val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, f.name); put(MediaStore.Downloads.MIME_TYPE, mime); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/فصيح") }
        val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
        return r.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) }; true } ?: false
    }
}
