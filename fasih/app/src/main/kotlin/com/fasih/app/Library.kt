package com.fasih.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.fasih.core.Arabic
import com.fasih.core.Docx
import com.fasih.core.Glyph
import com.fasih.core.PdfLines
import com.fasih.core.TashkeelEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.contentstream.operator.markedcontent.*
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.BitSet

data class DocMeta(val id: String, val title: String, val kind: String, val words: Int, val pos: Int, val total: Int, val time: Long, val voice: String? = null, val ready: Int = 0, /** نص صاحبه مشكول: يُعرض ويُقرأ كما هو، ولا يمسه نموذج التشكيل. */ val raw: Boolean = false)

/** نص الكتاب وما شُكّل منه. next: أول صفحة PDF لم تُستخرج بعد، أو -1. */
class Stored(val texts: List<String>, val done: BitSet, val next: Int = -1, val carry: String = "")

/** خطأ برسالة تُعرض للمستخدم كما هي. */
class UserError(m: String) : Exception(m)

/** مستندات المستخدم محفوظة داخل التطبيق مع موضع القراءة. */
class Library(private val ctx: Context) {
    private val root = File(ctx.filesDir, "docs").apply { mkdirs() }
    private fun dir(id: String) = File(root, id)

    fun list(): List<DocMeta> = root.listFiles().orEmpty().mapNotNull { runCatching { meta(it.name) }.getOrNull() }.sortedByDescending { it.time }

    fun meta(id: String) = JSONObject(File(dir(id), "meta.json").readText()).run {
        DocMeta(id, getString("title"), getString("kind"), getInt("words"), optInt("pos"), optInt("total"), getLong("time"), optString("voice").ifEmpty { null }, optInt("ready"), optBoolean("raw")) }

    fun save(m: DocMeta) = write(File(dir(m.id), "meta.json"), JSONObject().put("title", m.title).put("kind", m.kind).put("words", m.words).put("pos", m.pos).put("total", m.total).put("time", m.time).put("voice", m.voice ?: "").put("ready", m.ready).put("raw", m.raw).toString())

    @Synchronized fun edit(id: String, f: (DocMeta) -> DocMeta) { runCatching { save(f(meta(id))) } }

    private fun list(a: JSONArray) = List(a.length()) { a.getString(it) }
    fun load(id: String): Stored { val s = File(dir(id), "text.json").readText()
        if (s.startsWith("[")) return list(JSONArray(s)).let { Stored(it, all(it.size)) }           // صيغة 1.0
        val o = JSONObject(s); val t = list(o.getJSONArray("t")); val d = o.getString("d")
        return Stored(t, BitSet().apply { d.forEachIndexed { i, c -> if (c == '1') set(i) } }, o.getInt("next"), o.getString("carry")) }
    fun store(id: String, s: Stored) { if (dir(id).exists()) write(File(dir(id), "text.json"), JSONObject().put("t", JSONArray(s.texts)).put("d", String(CharArray(s.texts.size) { if (s.done[it]) '1' else '0' })).put("next", s.next).put("carry", s.carry).toString()) }
    private fun all(n: Int) = BitSet().apply { set(0, n) }
    fun audio(id: String) = File(dir(id), "audio")
    fun pdf(id: String) = File(dir(id), "source.pdf")
    fun source(id: String) = File(dir(id), "source.docx")
    fun delete(id: String): Boolean { AudioStore.forget(id); return dir(id).deleteRecursively() }

    /** كتابة آمنة: ملف مؤقت ثم إعادة تسمية، فلا يتلف المستند إن أُغلق التطبيق فجأة. */
    @Synchronized private fun write(f: File, s: String) { f.parentFile?.mkdirs(); val t = File(f.path + ".tmp"); t.writeText(s); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) } }

    /** نص مشكول جاهز. */
    fun add(title: String, kind: String, texts: List<String>, docx: ByteArray?) = add(title, kind, Stored(texts, all(texts.size)), docx)
    fun add(title: String, kind: String, s: Stored, docx: ByteArray?, raw: Boolean = false): DocMeta {
        val m = DocMeta(java.util.UUID.randomUUID().toString(), title, kind, Book.count(s.texts), 0, 0, System.currentTimeMillis(), raw = raw)
        dir(m.id).mkdirs(); store(m.id, s); if (docx != null) source(m.id).writeBytes(docx); save(m); return m
    }

    class Imported(val title: String, val kind: String, val paragraphs: List<String>, val docx: ByteArray?)

    /** يضيف الملف إلى المكتبة فورا دون انتظار تشكيله؛ ومن PDF يكتفي بأول صفحات فيها نص. */
    fun import(uri: Uri, raw: Boolean = false): DocMeta { val (name, data) = read(uri); return import(name, data, raw) }
    fun import(name: String, data: ByteArray, raw: Boolean = false): DocMeta {
        if (!isPdf(data)) return parse(name, data.inputStream()).let { add(it.title, it.kind, Stored(it.paragraphs, BitSet().plus(0, it.paragraphs, raw)), it.docx, raw) }
        PdfText(ctx, data).use { p -> var n = 0; val t = ArrayList<String>()
            while (n < p.pages && t.none(Arabic::hasArabic)) { t += p.read(n, n + 2); n += 2 }
            if (t.none(Arabic::hasArabic)) throw UserError(SCANNED)
            val more = n < p.pages; val m = add(name.substringBeforeLast('.'), "PDF", Stored(t, BitSet().plus(0, t, raw), if (more) n else -1, p.carry), null, raw)
            if (more) pdf(m.id).writeBytes(data); return m }
    }
    private fun isPdf(d: ByteArray) = d.size > 4 && String(d, 0, 4, Charsets.ISO_8859_1) == "%PDF"

    private fun read(uri: Uri): Pair<String, ByteArray> {
        var name = "مستند"
        if (uri.scheme == "content") ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0)?.let { n -> name = n } }
        else uri.lastPathSegment?.let { name = it }
        val s = ctx.contentResolver.openInputStream(uri) ?: throw UserError("تعذر فتح الملف")
        return name to s.use { it.readBytes() }
    }

    fun parse(name: String, input: InputStream): Imported {
        val title = name.substringBeforeLast('.'); val data = input.readBytes()
        fun sig(vararg b: Int) = data.size > b.size && b.indices.all { data[it] == b[it].toByte() }
        val r = when {
            isPdf(data) -> Imported(title, "PDF", PdfText(ctx, data).use { p -> (0 until p.pages step 2).flatMap { p.read(it, it + 2) } }, null)
            sig(0x50, 0x4B, 0x03, 0x04) -> Imported(title, "Word", try { Docx.open(data.inputStream()).paragraphs } catch (e: IllegalArgumentException) { throw UserError("هذا الملف ليس مستند Word (docx)") }, data)
            sig(0xD0, 0xCF, 0x11, 0xE0) -> throw UserError("صيغة Word القديمة (doc) غير مدعومة. افتح الملف واحفظه بصيغة docx ثم أعد المحاولة.")
            else -> Imported(title, "نص", decode(data).replace("\r", "").split('\n'), null)
        }
        if (r.paragraphs.none(Arabic::hasArabic)) throw UserError(if (r.kind == "PDF") SCANNED else "لم أجد نصا عربيا في هذا الملف.")
        return r
    }

    /** UTF-8 وإلا فترميز ويندوز العربي. */
    private fun decode(b: ByteArray): String = when {
        b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16LE)
        else -> try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() } catch (e: java.nio.charset.CharacterCodingException) { String(b, charset("windows-1256")) }
    }.removePrefix("\uFEFF")

    private companion object { const val SCANNED = "لم أجد نصا عربيا في هذا الـ PDF. غالبا هو صفحات مصورة (سكانر)، والتطبيق يقرأ الملفات النصية فقط." }
}

/** يستخرج فقرات PDF على دفعات من الصفحات. [carry] فقرة لم تنته بعدُ في آخر دفعة، تُوصل بأول التالية. */
class PdfText(ctx: Context, b: ByteArray, var carry: String = "") : java.io.Closeable {
    private val doc: PDDocument; private var reversed = false
    init { PDFBoxResourceLoader.init(ctx)
        doc = try { PDDocument.load(b, "", null, null, MemoryUsageSetting.setupMixed(64L shl 20).setTempDir(ctx.cacheDir)) }
        catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { throw UserError("هذا الـ PDF محمي بكلمة مرور.") } }
    val pages get() = doc.numberOfPages
    fun read(from: Int, until: Int): List<String> {
        val st = ArabicStripper().apply { sortByPosition = true; startPage = from + 1; endPage = minOf(until, pages) }; val raw = st.getText(doc)
        val marked = PdfLines.ratio(st.glyphs.flatten()) > .1f
        if (!marked && !reversed) reversed = Arabic.looksReversed(Arabic.cleanExtracted(raw).let { if (Arabic.looksReversed(raw)) raw else it })
        val t = Arabic.mergeLines(if (marked) st.glyphs.joinToString("\n") { PdfLines.lines(it) } else Arabic.cleanExtracted(raw, reversed)).toMutableList()
        if (carry.isNotEmpty()) { if (t.isEmpty()) t.add(carry) else t[0] = carry + " " + t[0]; carry = "" }
        if (until < pages && t.isNotEmpty() && t.last().length > 40 && t.last().last() !in ".؟?!:") carry = t.removeAt(t.lastIndex)
        return t
    }
    override fun close() = doc.close()
}

/**
 * محرف مركّب مثل «لإ» يعطي حرفين مرتبين منطقيا، ثم تعكس المكتبة السطر كله فيخرج «إل» («اإلنسان»).
 * نعكس حروف المحرف مسبقا ليعيدها عكسُ السطر إلى ترتيبها الصحيح.
 */
private class ArabicStripper : PDFTextStripper() {
    /** محارف كل صفحة كما رُسمت، ومعها النص الأصلي الذي تحفظه البرامج للمحارف المركبة (ActualText). */
    val glyphs = ArrayList<ArrayList<Glyph>>(); private var span: Span? = null; private var depth = 0
    private class Span(val text: String, val depth: Int) { val gs = ArrayList<Glyph>() }
    init { addOperator(BeginMarkedContentSequence()); addOperator(BeginMarkedContentSequenceWithProperties()); addOperator(EndMarkedContentSequence()) }
    override fun startPage(p: com.tom_roush.pdfbox.pdmodel.PDPage) { glyphs.add(ArrayList()); span = null; depth = 0; super.startPage(p) }
    override fun beginMarkedContentSequence(tag: COSName?, d: COSDictionary?) { depth++; val t = d?.getString(COSName.ACTUAL_TEXT); if (t != null && span == null) span = Span(t, depth); super.beginMarkedContentSequence(tag, d) }
    override fun endMarkedContentSequence() { span?.let { s -> if (s.depth == depth) { span = null; val g = s.gs; if (g.isNotEmpty()) {
        if (g.any { kotlin.math.abs(it.y - g[0].y) > 1.5f * g[0].size }) glyphs.last().addAll(g)                       // نص يمتد على أسطر: مواضع المحارف أصدق
        else { val a = g.minOf { it.x }; val b = g.maxByOrNull { it.w }!!; glyphs.last().add(Glyph(s.text, a, g.maxOf { it.x + it.w } - a, b.y, b.size)) } } } }; depth--; super.endMarkedContentSequence() }
    override fun showGlyph(m: com.tom_roush.pdfbox.util.Matrix, f: com.tom_roush.pdfbox.pdmodel.font.PDFont, code: Int, u: String?, d: com.tom_roush.pdfbox.util.Vector) {
        val g = Glyph(u ?: "", m.translateX, d.x * m.scalingFactorX, m.translateY, m.scalingFactorY); (span?.gs ?: glyphs.last()).add(g); super.showGlyph(m, f, code, u, d) }
    override fun processTextPosition(t: TextPosition) {
        var u = t.unicode ?: return super.processTextPosition(t)
        if (u.length == 1 && u[0] in '\uFEF5'..'\uFEFC') u = java.text.Normalizer.normalize(u, java.text.Normalizer.Form.NFKC)
        if (u.length < 2 || !Arabic.hasArabic(u)) return super.processTextPosition(t)
        super.processTextPosition(TextPosition(t.rotation, t.pageWidth, t.pageHeight, t.textMatrix, t.endX, t.endY, t.height, t.individualWidths[0], t.widthOfSpace,
            u.reversed(), t.characterCodes, t.font, t.fontSize, t.fontSizeInPt.toInt()))
    }
}

object Tashkeel {
    private var engine: TashkeelEngine? = null
    @Synchronized fun get(ctx: Context): TashkeelEngine = engine ?: TashkeelEngine(
        ctx.assets.open("tashkeel.onnx").use { it.readBytes() }, ctx.assets.open("vocab.txt").bufferedReader().use { it.readLines() },
        Runtime.getRuntime().availableProcessors().coerceIn(2, 4)).also { engine = it }
}
