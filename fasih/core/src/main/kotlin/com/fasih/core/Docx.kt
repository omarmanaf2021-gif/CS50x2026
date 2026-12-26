package com.fasih.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * يقرأ ملف Word ويكتب التشكيل داخل النصوص نفسها دون المساس بأي وسم آخر،
 * فيبقى التنسيق والجداول والصور والهوامش كما هي بايتا ببايت.
 */
class Docx private constructor(private val entries: List<Pair<String, ByteArray>>) {
    private class Seg(val start: Int, val end: Int, val text: String)      // نص داخل <w:t>، أو فاصل افتراضي start==end
    private class Para(val part: Int, val segs: MutableList<Seg> = ArrayList()) { val text get() = segs.joinToString("") { it.text } }

    private val parts = entries.indices.filter { NAMES.matches(entries[it].first) }.sortedBy { if (entries[it].first == "word/document.xml") 0 else 1 }
    private val xml = parts.associateWith { String(entries[it].second, Charsets.UTF_8) }
    private val paras = parts.flatMap { scan(it, xml.getValue(it)) }

    val paragraphs: List<String> get() = paras.map { it.text }

    private fun scan(part: Int, x: String): List<Para> {
        val out = ArrayList<Para>(); val stack = ArrayDeque<Para>(); var pos = 0
        while (true) {
            val m = TAG.find(x, pos) ?: break
            pos = m.range.last + 1
            val close = m.groupValues[1] == "/"; val self = m.groupValues[3] == "/"
            when (m.groupValues[2]) {
                "p" -> if (close) stack.removeLastOrNull() else if (!self) Para(part).also { stack.addLast(it); out.add(it) }
                "t" -> if (!close && !self) {
                    val e = x.indexOf("</w:t>", pos); if (e < 0) return out
                    stack.lastOrNull()?.segs?.add(Seg(pos, e, unesc(x.substring(pos, e)))); pos = e
                }
                else -> if (!close) stack.lastOrNull()?.segs?.add(Seg(pos, pos, if (m.groupValues[2] == "br") "\n" else " "))
            }
        }
        return out
    }

    /** يكتب نسخة جديدة؛ [texts] بنفس ترتيب [paragraphs]. */
    fun write(texts: List<String>, out: OutputStream) {
        require(texts.size == paras.size)
        val edits = HashMap<Int, ArrayList<Pair<Seg, String>>>()
        paras.forEachIndexed { i, p -> if (texts[i] != p.text) edits.getOrPut(p.part) { ArrayList() }.addAll(p.segs.zip(distribute(p.segs.map { it.text }, texts[i])).filter { it.first.end > it.first.start }) }
        ZipOutputStream(out).use { z ->
            entries.forEachIndexed { i, (name, data) ->
                val e = edits[i]
                val bytes = if (e == null) data else {
                    val src = xml.getValue(i); val sb = StringBuilder(src.length * 2); var p = 0
                    for ((s, t) in e.sortedBy { it.first.start }) { sb.append(src, p, s.start).append(esc(t)); p = s.end }
                    sb.append(src, p, src.length).toString().toByteArray(Charsets.UTF_8)
                }
                z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry()
            }
        }
    }

    companion object {
        private val NAMES = Regex("word/(document|footnotes|endnotes|header\\d*|footer\\d*)\\.xml")
        private val TAG = Regex("<(/?)w:(p|t|tab|br)(?:\\s[^>]*?)?(/?)>")

        fun open(i: InputStream): Docx {
            val e = ArrayList<Pair<String, ByteArray>>()
            ZipInputStream(i).use { z -> while (true) { val n = z.nextEntry ?: break; if (!n.isDirectory) e.add(n.name to z.readBytes()) } }
            require(e.any { it.first == "word/document.xml" }) { "ليس ملف Word صالحا" }
            return Docx(e)
        }

        /** يعيد توزيع النص المشكول على المقاطع الأصلية حرفا بحرف (الكلمة قد تتوزع على عدة مقاطع). */
        internal fun distribute(segs: List<String>, text: String): List<String> {
            if (Arabic.strip(segs.joinToString("")) != Arabic.strip(text)) {        // عُدّلت الحروف نفسها: نضع الفقرة في أول مقطع
                val k = segs.indexOfFirst { it.isNotBlank() }.coerceAtLeast(0)
                return segs.indices.map { if (it == k) text else "" }
            }
            var p = 0
            return segs.mapIndexed { n, s ->
                val sb = StringBuilder(); if (n == 0) while (p < text.length && Arabic.isMark(text[p])) sb.append(text[p++])
                for (c in s) if (!Arabic.isMark(c)) { sb.append(text[p++]); while (p < text.length && Arabic.isMark(text[p])) sb.append(text[p++]) }
                sb.toString()
            }
        }

        private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        private val ENT = Regex("&(#x?[0-9a-fA-F]+|amp|lt|gt|quot|apos);")
        private fun unesc(s: String) = if ('&' !in s) s else ENT.replace(s) { m ->
            when (val v = m.groupValues[1]) {
                "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"
                else -> String(Character.toChars(if (v[1] == 'x') v.substring(2).toInt(16) else v.substring(1).toInt()))
            }
        }

        /** ينشئ ملف Word جديدا من اليمين إلى اليسار (لما أصله PDF أو نص). */
        fun create(paragraphs: List<String>, out: OutputStream, font: String = "Traditional Arabic") {
            val h = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
            val rpr = "<w:rPr><w:rFonts w:ascii=\"$font\" w:hAnsi=\"$font\" w:cs=\"$font\"/><w:sz w:val=\"32\"/><w:szCs w:val=\"32\"/><w:rtl/></w:rPr>"
            val body = paragraphs.joinToString("") { p ->
                "<w:p><w:pPr><w:bidi/><w:spacing w:after=\"160\" w:line=\"400\" w:lineRule=\"auto\"/></w:pPr>" +
                    p.split('\n').joinToString("<w:r><w:br/></w:r>") { "<w:r>$rpr<w:t xml:space=\"preserve\">${esc(clean(it))}</w:t></w:r>" } + "</w:p>"
            }
            val files = linkedMapOf(
                "[Content_Types].xml" to "$h<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>",
                "_rels/.rels" to "$h<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
                "word/document.xml" to "$h<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/><w:bidi/></w:sectPr></w:body></w:document>")
            ZipOutputStream(out).use { z -> files.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d.toByteArray()); z.closeEntry() } }
        }
        private fun clean(s: String) = s.filter { it >= ' ' || it == '\t' }
    }
}
