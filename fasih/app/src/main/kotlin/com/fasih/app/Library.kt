package com.fasih.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.fasih.core.Arabic
import com.fasih.core.Docx
import com.fasih.core.TashkeelEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class DocMeta(val id: String, val title: String, val kind: String, val words: Int, val pos: Int, val total: Int, val time: Long)

/** خطأ برسالة تُعرض للمستخدم كما هي. */
class UserError(m: String) : Exception(m)

/** مستندات المستخدم محفوظة داخل التطبيق مع موضع القراءة. */
class Library(private val ctx: Context) {
    private val root = File(ctx.filesDir, "docs").apply { mkdirs() }
    private fun dir(id: String) = File(root, id)

    fun list(): List<DocMeta> = root.listFiles().orEmpty().mapNotNull { runCatching { meta(it.name) }.getOrNull() }.sortedByDescending { it.time }

    fun meta(id: String) = JSONObject(File(dir(id), "meta.json").readText()).run {
        DocMeta(id, getString("title"), getString("kind"), getInt("words"), optInt("pos"), optInt("total"), getLong("time")) }

    fun save(m: DocMeta) = write(File(dir(m.id), "meta.json"), JSONObject().put("title", m.title).put("kind", m.kind).put("words", m.words).put("pos", m.pos).put("total", m.total).put("time", m.time).toString())

    fun texts(id: String): List<String> = JSONArray(File(dir(id), "text.json").readText()).let { a -> List(a.length()) { a.getString(it) } }
    fun saveTexts(id: String, t: List<String>) = write(File(dir(id), "text.json"), JSONArray(t).toString())
    fun source(id: String) = File(dir(id), "source.docx")
    fun delete(id: String) = dir(id).deleteRecursively()

    /** كتابة آمنة: ملف مؤقت ثم إعادة تسمية، فلا يتلف المستند إن أُغلق التطبيق فجأة. */
    @Synchronized private fun write(f: File, s: String) { f.parentFile?.mkdirs(); val t = File(f.path + ".tmp"); t.writeText(s); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) } }

    fun add(title: String, kind: String, texts: List<String>, docx: ByteArray?): DocMeta {
        val m = DocMeta(java.util.UUID.randomUUID().toString(), title, kind, texts.sumOf { t -> t.split(' ', '\n').count { it.isNotBlank() } }, 0, 0, System.currentTimeMillis())
        saveTexts(m.id, texts); if (docx != null) source(m.id).writeBytes(docx); save(m); return m
    }

    class Imported(val title: String, val kind: String, val paragraphs: List<String>, val docx: ByteArray?)

    fun read(uri: Uri): Imported {
        var name = "مستند"
        if (uri.scheme == "content") ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0)?.let { n -> name = n } }
        else uri.lastPathSegment?.let { name = it }
        val s = ctx.contentResolver.openInputStream(uri) ?: throw UserError("تعذر فتح الملف")
        return s.use { parse(name, it) }
    }

    fun parse(name: String, input: InputStream): Imported {
        val title = name.substringBeforeLast('.'); val data = input.readBytes()
        fun sig(vararg b: Int) = data.size > b.size && b.indices.all { data[it] == b[it].toByte() }
        val r = when {
            sig(0x25, 0x50, 0x44, 0x46) -> Imported(title, "PDF", pdf(data), null)
            sig(0x50, 0x4B, 0x03, 0x04) -> Imported(title, "Word", try { Docx.open(data.inputStream()).paragraphs } catch (e: IllegalArgumentException) { throw UserError("هذا الملف ليس مستند Word (docx)") }, data)
            sig(0xD0, 0xCF, 0x11, 0xE0) -> throw UserError("صيغة Word القديمة (doc) غير مدعومة. افتح الملف واحفظه بصيغة docx ثم أعد المحاولة.")
            else -> Imported(title, "نص", decode(data).replace("\r", "").split('\n'), null)
        }
        if (r.paragraphs.none(Arabic::hasArabic)) throw UserError(if (r.kind == "PDF") "لم أجد نصا عربيا في هذا الـ PDF. غالبا هو صفحات مصورة (سكانر)، والتطبيق يقرأ الملفات النصية فقط." else "لم أجد نصا عربيا في هذا الملف.")
        return r
    }

    /** UTF-8 وإلا فترميز ويندوز العربي. */
    private fun decode(b: ByteArray): String = when {
        b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16LE)
        else -> try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() } catch (e: java.nio.charset.CharacterCodingException) { String(b, charset("windows-1256")) }
    }.removePrefix("\uFEFF")

    private fun pdf(b: ByteArray): List<String> {
        PDFBoxResourceLoader.init(ctx)
        val doc = try { PDDocument.load(b, "", null, null, MemoryUsageSetting.setupMixed(64L shl 20).setTempDir(ctx.cacheDir)) }
        catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { throw UserError("هذا الـ PDF محمي بكلمة مرور.") }
        return doc.use { d -> Arabic.mergeLines(Arabic.cleanExtracted(ArabicStripper().apply { sortByPosition = true }.getText(d))) }
    }
}

/**
 * محرف مركّب مثل «لإ» يعطي حرفين مرتبين منطقيا، ثم تعكس المكتبة السطر كله فيخرج «إل» («اإلنسان»).
 * نعكس حروف المحرف مسبقا ليعيدها عكسُ السطر إلى ترتيبها الصحيح.
 */
private class ArabicStripper : PDFTextStripper() {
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
