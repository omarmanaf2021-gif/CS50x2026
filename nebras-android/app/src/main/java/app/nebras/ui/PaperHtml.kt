package app.nebras.ui

import app.nebras.data.Flag
import app.nebras.data.Issue
import app.nebras.data.Look
import org.json.JSONArray
import org.json.JSONObject

/** Printed looks. New exams take turns through them, and the teacher can switch with one tap. */
enum class PaperStyle(val label: String) { Official("رسمي"), Ornate("مزخرف"), Modern("حديث"), Kids("ابتدائي") }

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
private val MATH = Regex("\\$([^$\\n]+)\\$")

/** Plain text to HTML. Everything is escaped; `$…$` becomes a span that KaTeX fills in on the page. */
fun rich(s: String): String = buildString {
    fun plain(t: String) = append(esc(isolateFormulas(t)).replace("\n", "<br>"))
    var at = 0
    for (m in MATH.findAll(s)) {
        plain(s.substring(at, m.range.first))
        append("<span class=m>").append(esc(m.groupValues[1])).append("</span>")
        at = m.range.last + 1
    }
    plain(s.substring(at))
}

private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)

/**
 * The exam as one self-contained page. With [editing] every text carries its path, so a tap can open it,
 * and [issues] are highlighted; neither reaches the printed copy.
 */
fun paperHtml(doc: JSONObject, look: Look, issues: List<Issue>, editing: Boolean, figure: (JSONObject) -> String?): String {
    val flags = if (editing) issues.filter { it.path.isNotEmpty() }.associate { it.path to it.flag } else emptyMap()
    fun mark(path: String): String = if (!editing) "" else {
        val f = when (flags[path]) { null, Flag.Missing -> ""; Flag.Slip -> " class=\"e slip\""; else -> " class=\"e flag\"" }
        " data-p=\"$path\"" + f.ifEmpty { " class=e" }
    }
    fun t(path: String, v: String, tag: String = "span") = if (v.isBlank()) "" else "<$tag${mark(path)}>${rich(v)}</$tag>"
    fun marks(path: String, v: String) = if (v.isBlank()) "" else "<b class=marks>${t(path, v)}</b>"

    val body = StringBuilder()
    val meta = doc.getJSONArray("meta").objects()
    val cells = meta.mapIndexed { i, m ->
        val l = m.getString("label"); val v = m.getString("value")
        "<div>" + t("meta/$i/label", l) + (if (l.isNotBlank() && !l.trimEnd().endsWith(":")) ": " else " ") + t("meta/$i/value", v, "b") + "</div>"
    }
    val half = (cells.size + 1) / 2
    body.append("<header><div class=side>${cells.take(half).joinToString("")}</div>")
    body.append("<h1>${t("title", doc.getString("title"))}</h1>")
    body.append("<div class=side>${cells.drop(half).joinToString("")}</div></header>")
    val ins = doc.getJSONArray("instructions")
    if (ins.length() > 0) body.append((0 until ins.length()).joinToString("", "<div class=ins>", "</div>") { t("instructions/$it", ins.getString(it), "p") })

    body.append("<main>")
    doc.getJSONArray("sections").objects().forEachIndexed { s, sec ->
        val sp = "sections/$s"
        body.append("<section>")
        val h = t("$sp/heading", sec.getString("heading")); val mk = marks("$sp/marks", sec.getString("marks"))
        if (h.isNotEmpty() || mk.isNotEmpty()) body.append("<h2><span>$h</span>$mk</h2>")
        body.append(t("$sp/note", sec.getString("note"), "p"))
        sec.getJSONArray("items").objects().forEachIndexed { i, q ->
            val p = "$sp/items/$i"
            body.append("<div class=\"q d${q.getInt("depth")}\"><div class=n>${t("$p/number", q.getString("number"))}</div><div class=c>")
            body.append("<div class=row><div>${t("$p/text", q.getString("text"))}</div>${marks("$p/marks", q.getString("marks"))}</div>")
            q.getJSONArray("figures").objects().forEachIndexed { f, o ->
                figure(o)?.let { body.append("<img${mark("$p/figures/$f")} style=\"width:${o.getInt("x1") - o.getInt("x0")}px\" src=\"$it\">") }
            }
            val opts = q.getJSONArray("options").objects()
            if (opts.isNotEmpty()) {
                val long = opts.maxOf { it.getString("text").replace(Regex("\\\\[a-z]+"), "x").length }
                val cols = when { long <= 14 -> opts.size.coerceIn(2, 4); long <= 34 -> 2; else -> 1 }.coerceAtMost(if (look.columns == 2) 2 else 4)
                body.append("<div class=opts style=\"grid-template-columns:repeat($cols,1fr)\">")
                opts.forEachIndexed { k, o ->
                    val m = o.getString("mark")
                    body.append("<div>${if (m.isBlank()) "<i class=o></i>" else t("$p/options/$k/mark", m, "b") + (if (m.last().isLetterOrDigit()) "<b>)</b>" else "")}<span>${t("$p/options/$k/text", o.getString("text"))}</span></div>")
                }
                body.append("</div>")
            }
            val rows = q.getJSONArray("table")
            if (rows.length() > 0) body.append((0 until rows.length()).joinToString("", "<table>", "</table>") { r ->
                val row = rows.getJSONArray(r)
                (0 until row.length()).joinToString("", "<tr>", "</tr>") { c -> "<td${mark("$p/table/$r/$c")}>${rich(row.getString(c))}</td>" }
            })
            if (look.lines) repeat(q.getInt("lines")) { body.append("<div class=line></div>") }
            body.append("</div></div>")
        }
        body.append("</section>")
    }
    body.append("</main>").append(t("closing", doc.getString("closing"), "footer"))

    val style = PaperStyle.entries[look.style.coerceIn(PaperStyle.entries.indices)]
    return """<!DOCTYPE html><html dir=rtl lang=ar><head><meta charset=utf-8><meta name=viewport content="width=794">
<link rel=stylesheet href=katex.min.css><style>$BASE
html{font-size:${look.size}pt}main{column-count:${look.columns}}
${css(style)}${if (editing) SCREEN else ""}${if (editing && style == PaperStyle.Ornate) "body{padding:9mm}.frame{position:absolute;inset:9mm}" else ""}</style></head><body class="${style.name}"><div class=frame></div><table class=sheet><thead><tr><td></td></tr></thead><tfoot><tr><td></td></tr></tfoot><tbody><tr><td>$body</td></tr></tbody></table>
<script src=katex.min.js></script><script src=mhchem.min.js></script><script>
document.querySelectorAll('.m').forEach(function(e){try{katex.render(e.textContent,e,{throwOnError:false,strict:false})}catch(x){}e.classList.add('k')});
${if (editing) "document.addEventListener('click',function(ev){var e=ev.target.closest('[data-p]');if(e)location.href='nebras://edit/'+e.dataset.p});" else ""}
document.fonts.ready.then(function(){document.title='ready'});
</script></body></html>"""
}

private const val BASE = """
@font-face{font-family:Naskh;src:url(fonts/NotoNaskh.ttf);font-weight:400 700}
@font-face{font-family:Amiri;src:url(fonts/Amiri-Regular.ttf)}
@font-face{font-family:Amiri;src:url(fonts/Amiri-Bold.ttf);font-weight:700}
@font-face{font-family:Ruqaa;src:url(fonts/ArefRuqaa-Regular.ttf)}
@font-face{font-family:Alexandria;src:url(fonts/Alexandria.ttf);font-weight:100 900}
@font-face{font-family:Marhey;src:url(fonts/Marhey.ttf);font-weight:300 700}
@page{size:A4;margin:15mm 14mm;@bottom-center{content:"صفحة " counter(page) " من " counter(pages);font:9pt Naskh,serif}}
*{box-sizing:border-box}
html{-webkit-text-size-adjust:none;text-size-adjust:none}
body{margin:0;color:#000;background:#fff;line-height:1.75;overflow-wrap:break-word}
h1,h2,p{margin:0}
header{display:grid;grid-template-columns:1fr auto 1fr;gap:6mm;align-items:center}
header h1{font-size:1.45em;text-align:center;max-width:75mm;line-height:1.5}
.ins{margin:3mm 0;font-size:.95em}
main{column-gap:9mm;column-rule:.3mm solid #999;margin-top:4mm}
h2{display:flex;justify-content:space-between;align-items:center;gap:4mm;font-size:1.12em;margin:5mm 0 2mm;break-after:avoid;break-inside:avoid}
section:first-child h2{margin-top:0}
.q{display:flex;gap:2.5mm;margin:2.4mm 0;break-inside:avoid}
.q.d1{margin-right:8mm}.q.d2{margin-right:16mm}
.n{min-width:1.6em;font-weight:700;flex:none}.n:empty{display:none}
.c{flex:1;min-width:0}
.row{display:flex;justify-content:space-between;gap:4mm}.row>div{flex:1;min-width:0}
.marks{flex:none;font-size:.88em;border:.3mm solid #000;border-radius:1mm;padding:0 2mm;align-self:flex-start}
.opts{display:grid;gap:1mm 5mm;margin-top:1.2mm}
.opts>div{display:flex;align-items:baseline}.opts>div>span:last-child{min-width:0;margin-right:2mm}
.o{flex:none;width:.72em;height:.72em;border:.3mm solid #000;border-radius:50%}
table{border-collapse:collapse;margin:2mm 0;width:100%}td{border:.3mm solid #000;padding:1mm 2.5mm;text-align:center;height:2.1em}
img{display:block;max-width:100%;max-height:60mm;object-fit:contain;margin:2mm auto;mix-blend-mode:multiply}
.line{border-bottom:.3mm dotted #444;height:8.5mm}
footer{display:block;text-align:center;font-weight:700;margin-top:7mm}
.m:not(.k){visibility:hidden}
.katex{direction:ltr;unicode-bidi:isolate;font-size:1.08em}
.frame{display:none}
.sheet,.sheet>*>tr>td{display:block;border:0;padding:0;margin:0;height:auto;text-align:start}.sheet>*,.sheet>*>tr{display:block}
"""

private const val SCREEN = """
body{padding:15mm 14mm;min-height:1123px;position:relative}
.e{cursor:pointer;border-radius:1mm}.e:active{background:#d7ecee}
.flag{background:#ffd76a;box-shadow:0 0 0 1mm #ffd76a}.slip{background:#ffc9b5;box-shadow:0 0 0 1mm #ffc9b5}
"""

private fun css(s: PaperStyle) = when (s) {
    PaperStyle.Official -> """
body{font-family:Naskh,serif}
header{border:.5mm solid #000;padding:3mm 4mm}
main{border-top:.3mm solid #000;padding-top:4mm}
h2{border-bottom:.3mm solid #000;padding-bottom:1mm}"""
    PaperStyle.Ornate -> """
body{font-family:Amiri,serif;line-height:1.65}
@page{margin:9mm 9mm 14mm}
.frame{display:block;position:fixed;inset:.5mm;border:1.6mm double #000;pointer-events:none}
.sheet{display:table;width:100%;table-layout:fixed}.sheet>thead{display:table-header-group}.sheet>tfoot{display:table-footer-group}.sheet>tbody{display:table-row-group}
.sheet>*>tr{display:table-row}.sheet>*>tr>td{display:table-cell;padding:0 7mm;height:7mm}
header h1{font-family:Ruqaa,serif;font-size:2em;font-weight:400}
header{padding:2mm 3mm 4mm;border-bottom:.8mm double #000}
h2{font-size:1.2em;justify-content:flex-start}h2::before{content:"۞";font-weight:400}h2 .marks{margin-right:auto}
.marks{border-radius:50%/60%;padding:0 3mm}"""
    PaperStyle.Modern -> """
body{font-family:Alexandria,sans-serif;font-size:.9em;line-height:1.85}
header{grid-template-columns:1fr 1fr;gap:1mm 8mm;border-right:2.2mm solid #000;padding-right:5mm}
header h1{grid-column:1/-1;grid-row:1;text-align:right;max-width:none;font-weight:700;font-size:1.8em}
h2{background:#ebebeb;border-radius:2.5mm;padding:1.6mm 4mm;-webkit-print-color-adjust:exact;print-color-adjust:exact}
.marks{border:0;background:#000;color:#fff;border-radius:4mm;padding:0 3mm;-webkit-print-color-adjust:exact;print-color-adjust:exact}
td{border-color:#888}"""
    PaperStyle.Kids -> """
body{font-family:Marhey,sans-serif;line-height:1.95}
header{border:.7mm dashed #000;border-radius:7mm;padding:3mm 6mm}
h2{border:.6mm solid #000;border-radius:6mm;padding:.6mm 5mm}
.n{border:.5mm solid #000;border-radius:50%;width:1.9em;height:1.9em;line-height:1.7em;text-align:center;min-width:0;overflow:hidden}
.marks{border-radius:4mm}.o{width:1em;height:1em}.line{height:11mm}"""
}
