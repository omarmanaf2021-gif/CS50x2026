package com.waraqati.app.export

import com.waraqati.app.core.*
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a real, fully editable Word document (OOXML) with correct right-to-left structure. */
class DocxWriter(private val exam: Exam, private val style: Style, private val drawShape: (ShapeSpec) -> ByteArray = { ByteArray(0) }) {
    private val look = style.look
    private val accent = if (look == Look.OFFICIAL) "000000" else hex(style.color)
    private val tint = if (look == Look.OFFICIAL) "FFFFFF" else hex(mix(style.color))
    private fun hex(c: Int) = String.format(java.util.Locale.US, "%06X", c and 0xFFFFFF)
    private fun mix(c: Int): Int {
        fun m(s: Int) = 255 - (255 - (c shr s and 255)) * 9 / 100
        return (m(16) shl 16) or (m(8) shl 8) or m(0) }
    private val rtl = exam.rtl
    private val images = ArrayList<ByteArray>()
    private val body = StringBuilder()
    private val base = style.fontSize * 2 // half-points
    private fun tight(twips: Int) = if (style.fontSize >= 14) twips else twips * style.fontSize / 14

    fun write(out: OutputStream) {
        build()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, data: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(data); zip.closeEntry() }
            fun put(name: String, xml: String) = put(name, ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n$xml").toByteArray())
            put("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Default Extension="png" ContentType="image/png"/><Default Extension="jpg" ContentType="image/jpeg"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/></Types>""")
            put("_rels/.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            put("word/_rels/document.xml.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>${images.indices.joinToString("") { """<Relationship Id="img$it" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image$it.${ext(images[it])}"/>""" }}</Relationships>""")
            put("word/styles.xml", """<w:styles $W><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman"/><w:sz w:val="$base"/><w:szCs w:val="$base"/><w:lang w:val="en-US" w:bidi="ar-SA"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="60" w:line="300" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style></w:styles>""")
            put("word/footer1.xml", """<w:ftr $W>${footer()}</w:ftr>""")
            val border = if (style.frame) """<w:pgBorders w:offsetFrom="page">${listOf("top", "left", "bottom", "right").joinToString("") { """<w:$it ${when (look) { Look.CLASSIC -> "w:val=\"double\" w:sz=\"4\" w:color=\"333333\""; Look.OFFICIAL -> "w:val=\"single\" w:sz=\"8\" w:color=\"000000\""; Look.MODERN -> if (it == "top" || it == "bottom") "w:val=\"single\" w:sz=\"48\" w:color=\"$accent\"" else "w:val=\"nil\""; Look.ELEGANT -> "w:val=\"single\" w:sz=\"4\" w:color=\"$accent\""; Look.BOXES -> "w:val=\"single\" w:sz=\"10\" w:color=\"$accent\""; Look.FRIENDLY -> "w:val=\"dashed\" w:sz=\"14\" w:color=\"$accent\"" }} w:space="20"/>""" }}</w:pgBorders>""" else ""
            put("word/document.xml", """<w:document $W $DRAW><w:body>$body<w:sectPr><w:footerReference w:type="default" r:id="rId2"/><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="850" w:right="$MARGIN" w:bottom="850" w:left="$MARGIN" w:header="400" w:footer="500" w:gutter="0"/>$border${if (rtl) "<w:bidi/>" else ""}</w:sectPr></w:body></w:document>""")
            images.forEachIndexed { i, b -> put("word/media/image$i.${ext(b)}", b) }
        }
    }

    private fun build() {
        val head = HeaderModel.of(exam, style)
        head.basmala?.let { body.append(p(it, center = true, bold = true)) }
        // three columns: school | title | exam data
        val w = WIDTH / 100; val onHead = "FFFFFF".takeIf { look == Look.MODERN }
        body.append(table(listOf(w * 32, w * 36, w * 32), listOf(listOf(
            head.start.map { p(it, bold = true, after = 0, color = onHead) },
            listOf(p(head.title, center = true, bold = true, size = base + 8, after = 0, color = onHead ?: accent.takeIf { look == Look.ELEGANT || look == Look.FRIENDLY })),
            head.end.map { p(it, bold = true, after = 0, color = onHead) },
        )), borders = when (look) { Look.CLASSIC -> "bottomThick"; Look.OFFICIAL -> "all"; Look.MODERN -> "none"; Look.ELEGANT -> "bottomAccent"; Look.BOXES -> "accent"; Look.FRIENDLY -> "dashed" }, shade = when (look) { Look.MODERN -> accent; Look.FRIENDLY, Look.BOXES -> tint; else -> null }))
        body.append(gap(80))
        if (head.name != null) body.append(p(head.name, bold = true)).append(gap(40))

        for (b in exam.blocks) when (b.kind) {
            Kind.TITLE, Kind.INFO -> {}
            Kind.QUESTION -> {
                val color = when (look) { Look.MODERN -> "FFFFFF"; Look.ELEGANT, Look.FRIENDLY -> accent; else -> null }
                val shade = when (look) { Look.CLASSIC, Look.FRIENDLY, Look.BOXES -> tint; Look.MODERN -> accent; else -> null }
                val borders = when (look) { Look.OFFICIAL -> "bottom"; Look.ELEGANT -> "bottomAccent"; Look.BOXES -> "box"; Look.FRIENDLY -> "dashed"; else -> "none" }
                val text = listOf(p(b.text, bold = true, size = base + 2, after = 40, before = 40, color = color))
                body.append(gap(60)).append(if (b.marks.isEmpty()) table(listOf(WIDTH), listOf(listOf(text)), borders, shade, true)
                    else table(listOf(WIDTH - 1700, 1700), listOf(listOf(text, listOf(p("(${b.marks})", bold = true, center = true, after = 40, before = 40, color = color)))), borders, shade, true)).append(gap(40, true))
            }
            Kind.ITEM -> body.append(p(b.text, indent = 280))
            Kind.TRUE_FALSE -> body.append(table(listOf(WIDTH - 1500, 1500), listOf(listOf(listOf(p(b.text, indent = 170, after = 40)), listOf(p("(          )", center = true, after = 40)))), "none"))
            Kind.OPTIONS -> {
                val opts = b.lines.mapIndexed { i, t -> "${ExamParser.optionLetter(i, rtl)}) $t" }
                val cols = Grid.columns(b.lines)
                val cw = (WIDTH - 560) / cols
                body.append(table(List(cols) { cw }, opts.chunked(cols).map { row -> List(cols) { i -> listOf(p(row.getOrElse(i) { "" }, after = 40)) } }, "none", indent = 560))
            }
            Kind.ANSWER -> repeat((b.text.toIntOrNull() ?: 1).coerceIn(1, 30)) { body.append(answerLine()) }
            Kind.TEXT -> b.lines.forEach { body.append(p(it)) }
            Kind.TABLE -> {
                val rows = b.lines.map { l -> l.split('|').map { it.trim() } }
                val n = rows.maxOf { it.size }
                body.append(table(List(n) { WIDTH / n }, rows.map { r -> List(n) { i -> listOf(p(r.getOrElse(i) { "" }, center = true, after = 20)) } }, "all")).append(gap(80))
            }
            Kind.FIGURE -> (b.image ?: b.shape?.let(drawShape))?.takeIf { it.isNotEmpty() }?.let { body.append(picture(it, b.size / 100.0)) }
            Kind.FOOTER -> body.append(gap(60)).append(
                if (b.lines.size == 1) p(b.text, center = true, bold = true)
                else table(List(b.lines.size) { WIDTH / b.lines.size }, listOf(b.lines.map { listOf(p(it, center = true, bold = true)) }), "none"))
        }
        body.append("<w:p/>".takeIf { body.endsWith("</w:tbl>") } ?: "")
    }

    // ---- XML helpers --------------------------------------------------------------------------------------------

    private fun esc(s: String) = s.filter { it >= ' ' || it == '\t' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun runs(text: String, bold: Boolean, size: Int, color: String?): String {
        val t = Bidi.digits(text, style.easternDigits || exam.eastern)
        fun r(s: String, ltr: Boolean): String {
            val props = (if (bold) "<w:b/><w:bCs/>" else "") + (if (color != null) "<w:color w:val=\"$color\"/>" else "") + "<w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/>" + if (ltr) "" else "<w:rtl/>"
            return "<w:r><w:rPr>$props</w:rPr><w:t xml:space=\"preserve\">${esc(s)}</w:t></w:r>"
        }
        if (!rtl) return r(t, true)
        // LRM keeps the formula together in every word processor
        return Bidi.runs(t).joinToString("") { if (it.ltr) r("${Bidi.LRM}${it.text}${Bidi.LRM}", true) else r(it.text, false) }
    }

    private fun p(text: String, bold: Boolean = false, center: Boolean = false, size: Int = base, indent: Int = 0, after: Int = 80, before: Int = 0, color: String? = null) =
        "<w:p><w:pPr>${if (rtl) "<w:bidi/>" else ""}<w:spacing w:before=\"${tight(before)}\" w:after=\"${tight(after)}\"/>${if (indent > 0) "<w:ind w:start=\"$indent\"/>" else ""}${if (center) "<w:jc w:val=\"center\"/>" else ""}</w:pPr>${if (text.isEmpty()) "" else runs(text, bold, size, color)}</w:p>"

    private fun gap(twips: Int, keep: Boolean = false) = "<w:p><w:pPr>${if (keep) "<w:keepNext/>" else ""}<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"${tight(twips)}\" w:lineRule=\"exact\"/></w:pPr></w:p>"

    private fun answerLine() = "<w:p><w:pPr>${if (rtl) "<w:bidi/>" else ""}<w:tabs><w:tab w:val=\"end\" w:leader=\"dot\" w:pos=\"$WIDTH\"/></w:tabs><w:spacing w:before=\"120\" w:after=\"60\"/></w:pPr><w:r><w:tab/></w:r></w:p>"

    private fun table(widths: List<Int>, rows: List<List<List<String>>>, borders: String, shade: String? = null, keep: Boolean = false, indent: Int = 0): String {
        fun b(names: List<String>, v: String) = names.joinToString("") { "<w:$it $v/>" }
        val all = listOf("top", "left", "bottom", "right", "insideH", "insideV")
        val bx = when (borders) {
            "all" -> b(all, "w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"333333\"")
            "bottomThick" -> b(all.take(2), "w:val=\"nil\"") + b(listOf("bottom"), "w:val=\"thinThickSmallGap\" w:sz=\"18\" w:space=\"0\" w:color=\"333333\"") + b(all.drop(3), "w:val=\"nil\"")
            "accent" -> b(all, "w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"$accent\"")
            "box", "dashed" -> b(all.take(4), "w:val=\"${if (borders == "box") "single" else "dashed"}\" w:sz=\"8\" w:space=\"0\" w:color=\"$accent\"") + b(all.drop(4), "w:val=\"nil\"")
            "bottom", "bottomAccent" -> b(all.take(2), "w:val=\"nil\"") + b(listOf("bottom"), "w:val=\"single\" w:sz=\"10\" w:space=\"0\" w:color=\"$accent\"") + b(all.drop(3), "w:val=\"nil\"")
            else -> b(all, "w:val=\"nil\"")
        }
        return "<w:tbl><w:tblPr>${if (rtl) "<w:bidiVisual/>" else ""}<w:tblW w:w=\"${widths.sum()}\" w:type=\"dxa\"/>${if (indent > 0) "<w:tblInd w:w=\"$indent\" w:type=\"dxa\"/>" else ""}<w:tblBorders>$bx</w:tblBorders><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid>${widths.joinToString("") { "<w:gridCol w:w=\"$it\"/>" }}</w:tblGrid>" +
            rows.joinToString("") { row ->
                "<w:tr><w:trPr><w:cantSplit/></w:trPr>" + row.mapIndexed { i, cell ->
                    val content = cell.ifEmpty { listOf("<w:p/>") }.joinToString("").let { if (keep) it.replace("<w:pPr>", "<w:pPr><w:keepNext/>") else it }
                    "<w:tc><w:tcPr><w:tcW w:w=\"${widths[i]}\" w:type=\"dxa\"/>${shade?.let { "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$it\"/>" } ?: ""}<w:vAlign w:val=\"center\"/></w:tcPr>$content</w:tc>"
                }.joinToString("") + "</w:tr>"
            } + "</w:tbl>"
    }

    private fun picture(png: ByteArray, size: Double): String {
        val id = images.size; images += png
        val (w, h) = pixels(png)
        val scale = minOf(minOf(4.2 * size, 7.0) * 914400 / w, 3.0 * size * 914400 / h)
        val cx = (w * scale).toLong(); val cy = (h * scale).toLong()
        return """<w:p><w:pPr><w:jc w:val="center"/></w:pPr><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="$cx" cy="$cy"/><wp:docPr id="${id + 1}" name="Figure ${id + 1}"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="${id + 1}" name="Figure ${id + 1}"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="img$id"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
    }

    private fun footer(): String {
        fun field(f: String) = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> $f </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>"
        fun t(s: String) = "<w:r><w:rPr>${if (rtl) "<w:rtl/>" else ""}</w:rPr><w:t xml:space=\"preserve\">$s</w:t></w:r>"
        return "<w:p><w:pPr>${if (rtl) "<w:bidi/>" else ""}<w:jc w:val=\"center\"/></w:pPr>${t(if (rtl) "صفحة " else "Page ")}${field("PAGE")}${t(if (rtl) " من " else " of ")}${field("NUMPAGES")}</w:p>"
    }

    companion object {
        private const val MARGIN = 900
        private const val WIDTH = 11906 - 2 * MARGIN
        private const val W = """xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main""""
        private const val DRAW = """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture""""
        fun ext(b: ByteArray) = if (b.size > 2 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()) "jpg" else "png"
        /** Width and height out of a PNG or JPEG header. */
        fun pixels(b: ByteArray): Pair<Int, Int> {
            fun u(o: Int) = b[o].toInt() and 255
            fun i(o: Int) = (u(o) shl 24) or (u(o + 1) shl 16) or (u(o + 2) shl 8) or u(o + 3)
            if (ext(b) == "png") return i(16) to i(20)
            var o = 2
            while (o + 9 < b.size) { val m = u(o + 1); if (m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) return ((u(o + 7) shl 8) or u(o + 8)) to ((u(o + 5) shl 8) or u(o + 6)); o += 2 + ((u(o + 2) shl 8) or u(o + 3)) }
            return 4 to 3
        }
    }
}

object Grid {
    /** Short options share a row; long ones get their own. */
    fun columns(options: List<String>): Int {
        val longest = options.maxOfOrNull { it.length } ?: 0
        val n = options.size
        return when { longest <= 16 && n <= 4 -> n; longest <= 11 -> minOf(n, 5); longest <= 38 -> 2; else -> 1 }.coerceAtLeast(1)
    }
}

/** What goes in the letterhead: only what the teacher wrote, plus the school lines set in the app. */
class HeaderModel(val basmala: String?, val title: String, val start: List<String>, val end: List<String>, val name: String?) {
    companion object {
        private val nameRe = Regex("""^(اسم\s+الطالبة?|الاسم|الإسم|Student'?s?\s+name|Name)\s*[:：/].*""", RegexOption.IGNORE_CASE)
        fun of(exam: Exam, style: Style): HeaderModel {
            val info = exam.blocks.filter { it.kind == Kind.INFO }.flatMap { it.lines }.toMutableList()
            val basmala = info.firstOrNull { it.startsWith("بسم الل") }?.also { info.remove(it) }
            val name = info.firstOrNull { nameRe.matches(it) }?.also { info.remove(it) }
            val fields = info.filter { ':' in it }
            val free = info - fields.toSet()
            val school = style.school.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val start = school + free
            val nameLine = name?.let { n ->
                val label = n.substringBefore(':').trim(); val value = n.substringAfter(':', "").trim(' ', '.', '…', '_', '-')
                "$label: " + value.ifEmpty { "................................................................" }
            }
            return if (start.isEmpty() && fields.size > 1) HeaderModel(basmala, exam.title, fields.take((fields.size + 1) / 2), fields.drop((fields.size + 1) / 2), nameLine)
            else HeaderModel(basmala, exam.title, start, fields, nameLine)
        }
    }
}
