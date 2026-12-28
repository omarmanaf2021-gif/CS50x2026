package app.nebras.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class Flag { Misread, Unclear, Slip, Missing }

/** Something for the teacher to look at. [path] points into the document; it is empty for [Flag.Missing]. */
data class Issue(val path: String, val flag: Flag, val fix: String, val note: String)

data class Look(val style: Int = 0, val size: Int = 14, val columns: Int = 1, val lines: Boolean = true)

/**
 * One printed exam. [doc] is a plain JSON tree (see PaperReader.DOC) that is never changed in place:
 * every edit below returns a copy.
 */
data class Paper(
    val id: String = newId(), val at: Long, val pages: List<String>, val doc: JSONObject,
    val issues: List<Issue> = emptyList(), val look: Look = Look(), val reviewed: Boolean = false,
) {
    val title: String get() = doc.optString("title").ifBlank {
        val m = doc.optJSONArray("meta")
        (0 until (m?.length() ?: 0)).map { m!!.getJSONObject(it).optString("value") }.firstOrNull { it.isNotBlank() } ?: "امتحان"
    }
}

object Doc {
    private fun child(n: Any?, k: String): Any? = when (n) {
        is JSONObject -> n.opt(k)
        is JSONArray -> k.toIntOrNull()?.let(n::opt)
        else -> null
    }

    fun node(d: JSONObject, path: String): Any? = path.split('/').fold(d as Any?) { n, k -> child(n, k) }
    fun text(d: JSONObject, path: String): String? = node(d, path) as? String

    private fun edit(d: JSONObject, f: (JSONObject) -> Unit) = JSONObject(d.toString()).also(f)

    fun set(d: JSONObject, path: String, v: String) = edit(d) { c ->
        val key = path.substringAfterLast('/')
        when (val p = if ('/' in path) node(c, path.substringBeforeLast('/')) else c) {
            is JSONObject -> p.put(key, v)
            is JSONArray -> p.put(key.toInt(), v)
        }
    }

    /** "sections/1/items/2/options/0/text" -> "sections/1/items/2", or null outside a question. */
    fun itemOf(path: String): String? = Regex("^sections/\\d+/items/\\d+").find(path)?.value

    private fun items(d: JSONObject, item: String) = node(d, item.substringBeforeLast('/')) as JSONArray
    private fun JSONArray.all() = (0 until length()).map(::get)
    private fun JSONArray.refill(l: List<Any>) { while (length() > 0) remove(length() - 1); l.forEach(::put) }

    fun removeItem(d: JSONObject, item: String) = edit(d) { items(it, item).remove(item.substringAfterLast('/').toInt()) }

    fun moveItem(d: JSONObject, item: String, by: Int): JSONObject = edit(d) { c ->
        val a = items(c, item); val i = item.substringAfterLast('/').toInt(); val l = a.all().toMutableList()
        if (i + by in l.indices) { l.add(i + by, l.removeAt(i)); a.refill(l) }
    }

    fun addAfter(d: JSONObject, item: String) = edit(d) { c ->
        val a = items(c, item); val i = item.substringAfterLast('/').toInt(); val l = a.all().toMutableList()
        l.add(i + 1, blankItem((l[i] as JSONObject).optInt("depth"))); a.refill(l)
    }

    private fun blankItem(depth: Int) = JSONObject().put("number", "").put("text", "سؤال جديد").put("depth", depth).put("marks", "")
        .put("options", JSONArray()).put("table", JSONArray()).put("lines", 0).put("figures", JSONArray())

    /** Grows ([by] > 0) or shrinks a figure's frame on the photo by that share of its size. */
    fun growFigure(d: JSONObject, path: String, by: Double) = edit(d) { c ->
        val f = node(c, path) as JSONObject
        val dx = ((f.getInt("x1") - f.getInt("x0")) * by).roundToInt(); val dy = ((f.getInt("y1") - f.getInt("y0")) * by).roundToInt()
        val x0 = (f.getInt("x0") - dx).coerceAtLeast(0); val y0 = (f.getInt("y0") - dy).coerceAtLeast(0)
        f.put("x0", x0).put("y0", y0).put("x1", (f.getInt("x1") + dx).coerceAtLeast(x0 + 20)).put("y1", (f.getInt("y1") + dy).coerceAtLeast(y0 + 20))
    }
    fun removeFigure(d: JSONObject, path: String) = edit(d) { (node(it, path.substringBeforeLast('/')) as JSONArray).remove(path.substringAfterLast('/').toInt()) }

    /** Every piece of text with its path, in reading order. */
    fun texts(d: JSONObject): List<Pair<String, String>> = buildList {
        fun walk(n: Any?, p: String) {
            when (n) {
                is String -> if (n.isNotBlank()) add(p to n)
                is JSONArray -> n.all().forEachIndexed { i, x -> walk(x, "$p/$i") }
                is JSONObject -> ORDER.forEach { k -> if (n.has(k)) walk(n.get(k), if (p.isEmpty()) k else "$p/$k") }
            }
        }
        walk(d, "")
    }
    private val ORDER = listOf("title", "label", "value", "meta", "instructions", "heading", "marks", "note", "number", "mark", "text", "options", "table", "items", "sections", "closing")

    /** Makes model output safe to lay out: figures must lie on a real page, numbers stay in range. */
    fun tidy(d: JSONObject, sizes: List<Pair<Int, Int>>): JSONObject = edit(d) { c ->
        val ss = c.getJSONArray("sections")
        for (s in 0 until ss.length()) {
            val its = ss.getJSONObject(s).getJSONArray("items")
            for (i in 0 until its.length()) {
                val q = its.getJSONObject(i)
                q.put("depth", q.getInt("depth").coerceIn(0, 2)).put("lines", q.getInt("lines").coerceIn(0, 15))
                val fs = q.getJSONArray("figures")
                val good = fs.all().map { it as JSONObject }.mapNotNull { f ->
                    val (w, h) = sizes.getOrNull(f.getInt("page") - 1) ?: return@mapNotNull null
                    f.put("x0", f.getInt("x0").coerceIn(0, w)).put("x1", f.getInt("x1").coerceIn(0, w))
                    f.put("y0", f.getInt("y0").coerceIn(0, h)).put("y1", f.getInt("y1").coerceIn(0, h))
                    f.takeIf { it.getInt("x1") - it.getInt("x0") >= 16 && it.getInt("y1") - it.getInt("y0") >= 16 }
                }
                fs.refill(good)
            }
        }
    }

    fun encode(p: Paper): JSONObject = JSONObject().put("id", p.id).put("at", p.at).put("pages", JSONArray(p.pages)).put("doc", p.doc)
        .put("reviewed", p.reviewed)
        .put("issues", JSONArray(p.issues.map { JSONObject().put("p", it.path).put("f", it.flag.name).put("x", it.fix).put("n", it.note) }))
        .put("look", JSONObject().put("style", p.look.style).put("size", p.look.size).put("columns", p.look.columns).put("lines", p.look.lines))

    fun decode(o: JSONObject): Paper {
        val l = o.getJSONObject("look")
        return Paper(o.getString("id"), o.getLong("at"), o.getJSONArray("pages").all().map { it as String }, o.getJSONObject("doc"),
            o.getJSONArray("issues").all().map { (it as JSONObject).run { Issue(getString("p"), Flag.valueOf(getString("f")), getString("x"), getString("n")) } },
            Look(l.getInt("style"), l.getInt("size"), l.getInt("columns"), l.getBoolean("lines")), o.getBoolean("reviewed"))
    }
}

/**
 * The size Claude (4.7 and later) works at. Sending photos at exactly this size keeps its pixel coordinates true.
 * Ported from Anthropic's vision guide.
 */
fun visionSize(w: Int, h: Int): Pair<Int, Int> {
    fun cells(x: Int) = ceil(x / 28.0).toInt()
    fun fits(a: Int, b: Int) = cells(a) * 28 <= 2576 && cells(b) * 28 <= 2576 && cells(a) * cells(b) <= 4784
    if (fits(w, h)) return w to h
    if (h > w) return visionSize(h, w).let { it.second to it.first }
    val aspect = w.toDouble() / h
    fun other(x: Int) = Math.rint(x / aspect).toInt().coerceAtLeast(1)
    var lo = 1; var hi = w
    while (lo + 1 < hi) { val mid = (lo + hi) / 2; if (fits(mid, other(mid))) lo = mid else hi = mid }
    return lo to other(lo)
}

/** Carries remarks over to a rearranged document by finding the same text again; remarks whose text is gone are dropped. */
fun follow(issues: List<Issue>, old: JSONObject, new: JSONObject): List<Issue> {
    val where = Doc.texts(new).groupBy({ it.second to it.first.substringAfterLast('/') }, { it.first })
    return issues.mapNotNull { i ->
        if (i.path.isEmpty()) return@mapNotNull i
        val t = Doc.text(old, i.path) ?: return@mapNotNull null
        if (Doc.text(new, i.path) == t) return@mapNotNull i
        where[t to i.path.substringAfterLast('/')]?.firstOrNull()?.let { i.copy(path = it) }
    }
}
